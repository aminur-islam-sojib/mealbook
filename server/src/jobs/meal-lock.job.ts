import { Inject, Injectable, Logger } from '@nestjs/common';
import { Cron, CronExpression } from '@nestjs/schedule';
import { and, eq, sql } from 'drizzle-orm';
import type pg from 'pg';
import { Config } from '../config.js';
import { Clock } from '../common/clock.js';
import { newId } from '../common/ids.js';
import { type Db, NEXT_VERSION, inMessTx } from '../db/db.js';
import { InjectDb, PG_POOL } from '../db/db.module.js';
import { mealLocks, mealTypes, meals } from '../db/schema.js';
import { lastDueDay } from '../messes/days.js';
import { loadPeriods } from '../messes/mess-data.js';

/** After the server was down for a long time, catch up at most this many days per meal type. */
export const MAX_CATCH_UP_DAYS = 400;

/**
 * Locks meals at their cutoff (ARCHITECTURE section 9). For each meal type and each day whose
 * cutoff has passed and that isn't locked yet, in one transaction:
 *   1. adds a meal_locks row (if it is already there, the day is done: nothing else happens),
 *   2. writes a meal from the default for every member present that day who has no row,
 *   3. locks every meal of that day and type and copies the type's weight onto it.
 * Running it twice changes nothing; after downtime it catches up.
 */
@Injectable()
export class MealLockJob {
  private readonly log = new Logger('MealLockJob');

  constructor(
    @InjectDb() private readonly db: Db,
    @Inject(PG_POOL) private readonly pool: pg.Pool,
    private readonly clock: Clock,
    private readonly config: Config,
  ) {}

  @Cron(CronExpression.EVERY_MINUTE, { name: 'meal-lock' })
  async tick(): Promise<void> {
    if (!this.config.lockJob) return;
    try {
      const r = await this.runOnce(this.clock.now());
      if (r.locked > 0) this.log.log(`locked ${r.locked} meal type-days`);
    } catch (e) {
      this.log.error(e instanceof Error ? (e.stack ?? e.message) : String(e));
    }
  }

  /** One pass. `ran` is false if another copy of the job holds the lock. */
  async runOnce(now: number): Promise<{ ran: boolean; locked: number }> {
    const client = await this.pool.connect();
    try {
      // A session lock, so only one copy runs even with two server processes.
      const got = await client.query<{ ok: boolean }>('select pg_try_advisory_lock(2, 0) as ok');
      if (!got.rows[0]?.ok) return { ran: false, locked: 0 };
      try {
        return { ran: true, locked: await this.lockDue(now) };
      } finally {
        await client.query('select pg_advisory_unlock(2, 0)');
      }
    } finally {
      client.release();
    }
  }

  private async lockDue(now: number): Promise<number> {
    const types = await this.db.execute<{
      id: string;
      mess_id: string;
      cutoff_day_offset: number;
      cutoff_minute: number;
      lock_from_day: number;
      last_locked: number | null;
    }>(sql`
      select t.id, t.mess_id, t.cutoff_day_offset, t.cutoff_minute, t.lock_from_day,
             (select max(l.day) from meal_locks l where l.meal_type_id = t.id) as last_locked
      from meal_types t join messes m on m.id = t.mess_id
      where t.active and not t.deleted and not m.deleted`);
    let locked = 0;
    for (const t of types.rows) {
      const due = lastDueDay(t.cutoff_day_offset, t.cutoff_minute, now);
      const from = Math.max(t.lock_from_day, (t.last_locked ?? -Infinity) + 1, due - MAX_CATCH_UP_DAYS + 1);
      for (let day = from; day <= due; day++) {
        if (await this.lockOne(t.mess_id, t.id, day, now)) locked++;
      }
    }
    return locked;
  }

  /** Locks one day of one meal type. Returns false if there was nothing to do. */
  async lockOne(messId: string, mealTypeId: string, day: number, now: number): Promise<boolean> {
    const at = new Date(now);
    return inMessTx(this.db, messId, async (tx) => {
      // Read again under the lock: the type may have been switched off or changed meanwhile.
      const [type] = await tx
        .select()
        .from(mealTypes)
        .where(and(eq(mealTypes.id, mealTypeId), eq(mealTypes.active, true), eq(mealTypes.deleted, false)));
      if (!type || day < type.lockFromDay) return false;
      const ps = await loadPeriods(tx, messId);
      if (ps.some((p) => p.status === 'CLOSED' && p.startDay <= day && day <= p.endDay)) return false;
      const inserted = await tx
        .insert(mealLocks)
        .values({ id: newId(), messId, day, mealTypeId, lockedAt: at, updatedAt: at, updatedBy: null })
        .onConflictDoNothing()
        .returning({ id: mealLocks.id });
      if (inserted.length === 0) return false;
      // Members present that day with no meal row get one from their default (none = 0).
      await tx.execute(sql`
        insert into meals (id, mess_id, member_id, day, meal_type_id, qty, guest_qty, weight, locked, updated_at, updated_by)
        select gen_random_uuid(), m.mess_id, m.id, ${day}::int, ${mealTypeId}::uuid, coalesce(d.qty, 0), 0, ${type.weight}::int, true, ${at.toISOString()}::timestamptz, null
        from members m
        left join meal_defaults d on d.member_id = m.id and d.meal_type_id = ${mealTypeId}::uuid and not d.deleted
        where m.mess_id = ${messId}::uuid and not m.deleted
          and m.joined_day <= ${day}::int and (m.left_day is null or m.left_day >= ${day}::int)
        on conflict (member_id, day, meal_type_id) do nothing`);
      await tx
        .update(meals)
        .set({ locked: true, weight: type.weight, version: NEXT_VERSION, updatedAt: at, updatedBy: null })
        .where(
          and(eq(meals.messId, messId), eq(meals.day, day), eq(meals.mealTypeId, mealTypeId), eq(meals.locked, false), eq(meals.deleted, false)),
        );
      return true;
    });
  }
}
