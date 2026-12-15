import { sql } from 'drizzle-orm';
import { newId } from '../../src/common/ids.js';
import { periods } from '../../src/db/schema.js';
import { HOUR, type MessSetup, type Row, type TestApp, day, dhaka, makeMess, startApp } from './harness.js';

const D = (d: number) => day(2027, 1, d);

async function count(t: TestApp, q: ReturnType<typeof sql>): Promise<number> {
  const r = await t.db.execute<{ n: number }>(q);
  return r.rows[0]!.n;
}

describe('MealLockJob', () => {
  let t: TestApp;
  let s: MessSetup;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());
  beforeEach(async () => {
    await t.db.execute(sql`truncate meal_locks, meals, applied_ops, invites, activity, duties, deposits, costs, periods, meal_defaults, meal_types, members, messes cascade`);
    t.clock.set(dhaka(2027, 1, 9, 10, 0));
    s = await makeMess(t);
  });

  const mealsOf = async (d: number, typeId: string) => {
    const rows = (await s.owner.syncAll(s.messId)).rows.meals ?? [];
    const latest = new Map<string, Row>();
    for (const r of rows) latest.set(r.id, r);
    return [...latest.values()].filter((m) => m.day === d && m.mealTypeId === typeId && !m.deleted);
  };

  it('locks nothing before the mess’s first cutoff', async () => {
    expect(await t.job.runOnce(t.clock.now())).toEqual({ ran: true, locked: 0 });
    expect(await count(t, sql`select count(*)::int as n from meal_locks`)).toBe(0);
  });

  it('at the cutoff, writes meals from defaults and locks them with the weight', async () => {
    await s.member.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(9), mealTypeId: s.types.Dinner, qty: 0 });
    await s.manager.op(s.messId, 'SetMeal', { memberId: s.managerMemberId, day: D(9), mealTypeId: s.types.Dinner, qty: 1, guestQty: 2 });
    await s.owner.op(s.messId, 'SetDefault', { memberId: s.ownerMemberId, mealTypeId: s.types.Dinner, qty: 2 });

    expect((await t.job.runOnce(dhaka(2027, 1, 9, 15, 59))).locked).toBe(0);
    expect((await t.job.runOnce(dhaka(2027, 1, 9, 16, 0))).locked).toBe(1);

    const rows = await mealsOf(D(9), s.types.Dinner);
    const by = Object.fromEntries(rows.map((m) => [m.memberId, [m.qty, m.guestQty, m.weight, m.locked]]));
    expect(by).toEqual({
      [s.ownerMemberId]: [2, 0, 100, true], // from the default
      [s.managerMemberId]: [1, 2, 100, true], // their choice
      [s.memberMemberId]: [0, 0, 100, true], // their choice: off
    });
    const locks = (await s.member.syncAll(s.messId)).rows.mealLocks!;
    expect(locks).toEqual([expect.objectContaining({ day: D(9), mealTypeId: s.types.Dinner, updatedBy: null })]);
  });

  it('is safe to run twice: the second run changes nothing', async () => {
    const at = dhaka(2027, 1, 10, 9, 0);
    const first = await t.job.runOnce(at);
    expect(first.locked).toBe(3); // 9 Jan dinner, 10 Jan breakfast, 10 Jan lunch
    const { next } = await s.owner.syncAll(s.messId);
    expect(await t.job.runOnce(at)).toEqual({ ran: true, locked: 0 });
    expect(await t.job.runOnce(at + 30_000)).toEqual({ ran: true, locked: 0 });
    expect((await s.owner.sync(s.messId, next)).changes).toEqual({});
    // Locking one day again by hand does nothing either.
    expect(await t.job.lockOne(s.messId, s.types.Lunch, D(10), at)).toBe(false);
  });

  it('two copies running at once lock each day once', async () => {
    const at = dhaka(2027, 1, 14, 12, 0);
    const [a, b] = await Promise.all([t.job.runOnce(at), t.job.runOnce(at)]);
    const expected = await count(t, sql`select count(*)::int as n from meal_locks`);
    expect(a.locked + b.locked).toBe(expected);
    expect(expected).toBe(5 + 5 + 5); // breakfast 10–14, lunch 10–14, dinner 9–13 (14's is at 16:00)
    expect(await count(t, sql`select count(*)::int as n from (select member_id, day, meal_type_id from meals group by 1, 2, 3 having count(*) > 1) x`)).toBe(0);
  });

  it('catches up after the server was down', async () => {
    t.clock.set(dhaka(2027, 1, 16, 8, 0));
    const r = await t.job.runOnce(t.clock.now());
    // Breakfast 10–16 (16's cutoff was last night), lunch 10–15, dinner 9–15.
    expect(r.locked).toBe(7 + 6 + 7);
    expect(await count(t, sql`select count(*)::int as n from meals where locked`)).toBe(20 * 3);
  });

  it('after the lock a member can no longer change the meal; the Manager can', async () => {
    await t.job.runOnce(dhaka(2027, 1, 9, 16, 0));
    t.clock.set(dhaka(2027, 1, 9, 15, 0)); // the phone's clock says it's still early: the server's lock decides
    const r = await s.member.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(9), mealTypeId: s.types.Dinner, qty: 0 });
    expect(r.error).toBe('AFTER_CUTOFF');
    expect((await s.manager.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(9), mealTypeId: s.types.Dinner, qty: 0 })).status).toBe('ok');
  });

  it('copies the weight in force at the lock; locked meals keep theirs', async () => {
    const lunch = (weight: number) => ({ mealTypeId: s.types.Lunch, name: 'Lunch', weight, cutoffDayOffset: 0, cutoffMinute: 540, sort: 1, active: true });
    await s.member.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(10), mealTypeId: s.types.Lunch, qty: 1 });
    await s.owner.op(s.messId, 'EditMealType', lunch(150));
    await t.job.runOnce(dhaka(2027, 1, 10, 9, 0));
    await s.owner.op(s.messId, 'EditMealType', lunch(100));
    await t.job.runOnce(dhaka(2027, 1, 11, 9, 0));
    expect((await mealsOf(D(10), s.types.Lunch)).map((m) => m.weight)).toEqual([150, 150, 150]);
    expect((await mealsOf(D(11), s.types.Lunch)).map((m) => m.weight)).toEqual([100, 100, 100]);
  });

  it('only members present that day get meals', async () => {
    const late = newId();
    await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: late, name: 'Late', joinedDay: D(11) });
    await s.owner.delete(`/v1/messes/${s.messId}/members/${s.memberMemberId}?lastDay=${D(10)}`).expect(200);
    await t.job.runOnce(dhaka(2027, 1, 11, 17, 0));
    const ids = async (d: number) => (await mealsOf(d, s.types.Dinner)).map((m) => m.memberId).sort();
    expect(await ids(D(10))).toEqual([s.ownerMemberId, s.managerMemberId, s.memberMemberId].sort());
    expect(await ids(D(11))).toEqual([s.ownerMemberId, s.managerMemberId, late].sort());
  });

  it('a member with no default for a meal type gets 0', async () => {
    await t.db.execute(sql`delete from meal_defaults where member_id = ${s.memberMemberId}`);
    await t.job.runOnce(dhaka(2027, 1, 9, 16, 0));
    const mine = (await mealsOf(D(9), s.types.Dinner)).find((m) => m.memberId === s.memberMemberId);
    expect(mine).toMatchObject({ qty: 0, locked: true });
  });

  it('a meal type that is off is not locked; switched back on, it starts from the next cutoff', async () => {
    const dinner = (active: boolean) => ({ mealTypeId: s.types.Dinner, name: 'Dinner', weight: 100, cutoffDayOffset: 0, cutoffMinute: 960, sort: 2, active });
    await s.owner.op(s.messId, 'EditMealType', dinner(false));
    t.clock.set(dhaka(2027, 1, 12, 18, 0));
    await t.job.runOnce(t.clock.now());
    expect(await count(t, sql`select count(*)::int as n from meal_locks where meal_type_id = ${s.types.Dinner}`)).toBe(0);
    await s.owner.op(s.messId, 'EditMealType', dinner(true));
    await t.job.runOnce(t.clock.now());
    expect(await count(t, sql`select count(*)::int as n from meal_locks where meal_type_id = ${s.types.Dinner}`)).toBe(0);
    await t.job.runOnce(dhaka(2027, 1, 13, 16, 0));
    const days = await t.db.execute<{ day: number }>(sql`select day from meal_locks where meal_type_id = ${s.types.Dinner}`);
    expect(days.rows.map((r) => r.day)).toEqual([D(13)]);
  });

  it('a new meal type does not lock days that are already past', async () => {
    t.clock.set(dhaka(2027, 1, 9, 17, 0));
    const id = newId();
    await s.owner.op(s.messId, 'AddMealType', { id, name: 'Snacks', weight: 25, cutoffDayOffset: 0, cutoffMinute: 15 * 60 });
    await t.job.runOnce(t.clock.now());
    expect(await count(t, sql`select count(*)::int as n from meal_locks where meal_type_id = ${id}`)).toBe(0);
    await t.job.runOnce(dhaka(2027, 1, 10, 15, 0));
    expect(await count(t, sql`select count(*)::int as n from meal_locks where meal_type_id = ${id}`)).toBe(1);
  });

  it('leaves closed months alone', async () => {
    await t.db.insert(periods).values({ id: newId(), messId: s.messId, startDay: day(2026, 12, 1), endDay: day(2026, 12, 31), status: 'CLOSED' });
    expect(await t.job.lockOne(s.messId, s.types.Dinner, day(2026, 12, 31), dhaka(2027, 1, 9, 16, 0))).toBe(false);
  });

  it('stops at once if another copy holds the job lock', async () => {
    const other = await t.pool.connect();
    try {
      await other.query('select pg_advisory_lock(2, 0)');
      expect(await t.job.runOnce(dhaka(2027, 1, 12, 0, 0))).toEqual({ ran: false, locked: 0 });
    } finally {
      await other.query('select pg_advisory_unlock(2, 0)');
      other.release();
    }
    expect((await t.job.runOnce(dhaka(2027, 1, 12, 0, 0))).ran).toBe(true);
  });

  it('both jobs are registered with the scheduler', async () => {
    const { SchedulerRegistry } = await import('@nestjs/schedule');
    const reg = t.app.get(SchedulerRegistry);
    expect(reg.getCronJob('meal-lock')).toBeDefined();
    expect(reg.getCronJob('cleanup')).toBeDefined();
  });

  it('the every-minute tick does nothing when LOCK_JOB is off', async () => {
    t.clock.set(dhaka(2027, 1, 12, 0, 0) + 3 * HOUR);
    await t.job.tick();
    expect(await count(t, sql`select count(*)::int as n from meal_locks`)).toBe(0);
    (t.config as { lockJob: boolean }).lockJob = true;
    try {
      await t.job.tick();
      expect(await count(t, sql`select count(*)::int as n from meal_locks`)).toBeGreaterThan(0);
    } finally {
      (t.config as { lockJob: boolean }).lockJob = false;
    }
  });
});

describe('CleanupJob', () => {
  let t: TestApp;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());

  it('removes expired sessions, old op answers and long-expired codes; keeps the rest', async () => {
    const { CleanupJob } = await import('../../src/jobs/cleanup.job.js');
    const job = t.app.get(CleanupJob);
    const s = await makeMess(t);
    await s.member.op(s.messId, 'SetDuty', { day: D(12), memberId: s.memberMemberId }); // refused, but its answer is kept
    const start = t.clock.now();
    expect(await job.runOnce(start)).toEqual({ sessions: 0, appliedOps: 0, invites: 0 });
    const later = start + 121 * 24 * HOUR;
    const r = await job.runOnce(later);
    expect(r.sessions).toBe(3);
    expect(r.appliedOps).toBeGreaterThanOrEqual(1);
    expect(r.invites).toBe(2);
    expect(await count(t, sql`select count(*)::int as n from members`)).toBe(3);
  });
});
