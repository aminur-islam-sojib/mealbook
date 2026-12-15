import { and, between, eq, inArray, sql } from 'drizzle-orm';
import { AppError, invalid } from '../common/errors.js';
import { newId } from '../common/ids.js';
import { NEXT_VERSION } from '../db/db.js';
import { mealDefaults, mealLocks, meals } from '../db/schema.js';
import { logActivity } from '../activity/activity.js';
import { MAX_FUTURE_DAYS, isCurrent, isPresent } from '../messes/days.js';
import { cutoffMillis } from '../rules/cutoff.js';
import type { OpCtx, MealTypeRow } from './op-context.js';
import type { OpPayload, Skip } from './op-schemas.js';
import type { Outcome } from './outcome.js';

/** A range of "off from … to …" covers at most this many days. */
export const MAX_RANGE_DAYS = 62;

interface Cell {
  memberId: string;
  day: number;
  type: MealTypeRow;
  qty: number;
  guestQty: number;
  /** The day and meal type are locked already (meal_locks has a row). */
  locked: boolean;
}

/**
 * Writes meals. A meal that is locked stays locked and keeps the weight it was locked with;
 * an unlocked one takes the meal type's weight now (and again when it locks).
 */
async function writeMeals(ctx: OpCtx, cells: Cell[]): Promise<{ id: string }[]> {
  if (cells.length === 0) return [];
  return ctx.tx
    .insert(meals)
    .values(
      cells.map((c) => ({
        id: newId(),
        messId: ctx.messId,
        memberId: c.memberId,
        day: c.day,
        mealTypeId: c.type.id,
        qty: c.qty,
        guestQty: c.guestQty,
        weight: c.type.weight,
        locked: c.locked,
        updatedAt: ctx.at,
        updatedBy: ctx.actor.id,
      })),
    )
    .onConflictDoUpdate({
      target: [meals.memberId, meals.day, meals.mealTypeId],
      set: {
        qty: sql`excluded.qty`,
        guestQty: sql`excluded.guest_qty`,
        weight: sql`case when ${meals.locked} then ${meals.weight} else excluded.weight end`,
        locked: sql`${meals.locked} or excluded.locked`,
        deleted: false,
        version: NEXT_VERSION,
        updatedAt: ctx.at,
        updatedBy: ctx.actor.id,
      },
    })
    .returning({ id: meals.id });
}

async function lockedDays(ctx: OpCtx, typeIds: string[], from: number, to: number): Promise<Set<string>> {
  const rows = await ctx.tx
    .select({ day: mealLocks.day, mealTypeId: mealLocks.mealTypeId })
    .from(mealLocks)
    .where(and(eq(mealLocks.messId, ctx.messId), inArray(mealLocks.mealTypeId, typeIds), between(mealLocks.day, from, to)));
  return new Set(rows.map((r) => `${r.day}:${r.mealTypeId}`));
}

export async function setMeal(ctx: OpCtx, p: OpPayload<'SetMeal'>): Promise<Outcome> {
  const own = p.memberId === ctx.actor.id;
  ctx.require(own ? 'SET_OWN_MEAL' : 'SET_ANY_MEAL', "Only the Owner or Manager can change someone else's meals.");
  const member = await ctx.member(p.memberId);
  const type = await ctx.mealType(p.mealTypeId);
  await ctx.checkDay(p.day);
  if (!isPresent(member, p.day)) throw new AppError('NOT_PRESENT', 'The member is not in the mess on that day.');
  const locked = (await lockedDays(ctx, [type.id], p.day, p.day)).size > 0;
  if (!type.active && !locked) throw new AppError('MEAL_TYPE_OFF', 'That meal type is switched off.');
  const pastCutoff = locked || ctx.now >= cutoffMillis(p.day, type.cutoffDayOffset, type.cutoffMinute);
  if (pastCutoff && !ctx.can('SET_MEAL_AFTER_CUTOFF')) throw new AppError('AFTER_CUTOFF', 'The cutoff for this meal has passed.');

  const [before] = await ctx.tx
    .select()
    .from(meals)
    .where(and(eq(meals.memberId, member.id), eq(meals.day, p.day), eq(meals.mealTypeId, type.id)));
  if (before && !before.deleted && before.qty === p.qty && before.guestQty === p.guestQty) {
    return { version: before.version }; // nothing to change
  }
  const [written] = await writeMeals(ctx, [{ memberId: member.id, day: p.day, type, qty: p.qty, guestQty: p.guestQty, locked }]);
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'SET_MEAL',
      entity: 'meal',
      entityId: written!.id,
      before: before && !before.deleted ? { qty: before.qty, guestQty: before.guestQty } : null,
      after: { memberId: member.id, day: p.day, mealTypeId: type.id, qty: p.qty, guestQty: p.guestQty },
      at: ctx.at,
    }),
  };
}

/** "Off from 10 to 15 March": cells that can't change are skipped and listed, not refused. */
export async function setMealsRange(ctx: OpCtx, p: OpPayload<'SetMealsRange'>): Promise<Outcome> {
  const own = p.memberId === ctx.actor.id;
  ctx.require(own ? 'SET_OWN_MEAL' : 'SET_ANY_MEAL', "Only the Owner or Manager can change someone else's meals.");
  if (p.toDay < p.fromDay) throw invalid('toDay is before fromDay.');
  if (p.toDay - p.fromDay + 1 > MAX_RANGE_DAYS) throw invalid(`At most ${MAX_RANGE_DAYS} days at a time.`);
  const member = await ctx.member(p.memberId);
  const typeIds = [...new Set(p.mealTypeIds)];
  const types: MealTypeRow[] = [];
  for (const id of typeIds) types.push(await ctx.mealType(id));
  const first = Math.min(...(await ctx.periods()).map((x) => x.startDay));
  if (p.fromDay < first) throw new AppError('OUT_OF_RANGE', 'That day is before this mess started.');
  if (p.toDay > ctx.today + MAX_FUTURE_DAYS) throw new AppError('OUT_OF_RANGE', 'That day is too far ahead.');

  const locks = await lockedDays(ctx, typeIds, p.fromDay, p.toDay);
  const existing = await ctx.tx
    .select()
    .from(meals)
    .where(and(eq(meals.memberId, member.id), inArray(meals.mealTypeId, typeIds), between(meals.day, p.fromDay, p.toDay)));
  const byKey = new Map(existing.map((m) => [`${m.day}:${m.mealTypeId}`, m]));
  const afterCutoffOk = ctx.can('SET_MEAL_AFTER_CUTOFF');

  const cells: Cell[] = [];
  const skipped: Skip[] = [];
  for (let day = p.fromDay; day <= p.toDay; day++) {
    const closed = await ctx.isClosed(day);
    for (const type of types) {
      const key = `${day}:${type.id}`;
      const locked = locks.has(key);
      const skip = (reason: Skip['reason']) => skipped.push({ day, mealTypeId: type.id, reason });
      if (!isPresent(member, day)) skip('NOT_PRESENT');
      else if (closed) skip('MONTH_CLOSED');
      else if (!type.active && !locked) skip('MEAL_TYPE_OFF');
      else if ((locked || ctx.now >= cutoffMillis(day, type.cutoffDayOffset, type.cutoffMinute)) && !afterCutoffOk) skip('AFTER_CUTOFF');
      else {
        const old = byKey.get(key);
        // Off clears guest meals too; on keeps them.
        const guestQty = p.qty === 0 ? 0 : old && !old.deleted ? old.guestQty : 0;
        cells.push({ memberId: member.id, day, type, qty: p.qty, guestQty, locked });
      }
    }
  }
  await writeMeals(ctx, cells);
  const version = await logActivity(ctx.tx, {
    messId: ctx.messId,
    actorMemberId: ctx.actor.id,
    action: 'SET_MEALS_RANGE',
    entity: 'meal',
    after: { memberId: member.id, fromDay: p.fromDay, toDay: p.toDay, mealTypeIds: typeIds, qty: p.qty, changed: cells.length, skipped: skipped.length },
    at: ctx.at,
  });
  return skipped.length ? { version, skipped } : { version };
}

export async function setDefault(ctx: OpCtx, p: OpPayload<'SetDefault'>): Promise<Outcome> {
  const own = p.memberId === ctx.actor.id;
  ctx.require(own ? 'SET_OWN_DEFAULT' : 'SET_ANY_MEAL', "Only the Owner or Manager can change someone else's defaults.");
  const member = await ctx.member(p.memberId);
  if (!isCurrent(member, ctx.today)) throw new AppError('NOT_PRESENT', 'The member has left the mess.');
  const type = await ctx.mealType(p.mealTypeId);
  const [before] = await ctx.tx
    .select()
    .from(mealDefaults)
    .where(and(eq(mealDefaults.memberId, member.id), eq(mealDefaults.mealTypeId, type.id)));
  await ctx.tx
    .insert(mealDefaults)
    .values({ id: newId(), messId: ctx.messId, memberId: member.id, mealTypeId: type.id, qty: p.qty, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .onConflictDoUpdate({
      target: [mealDefaults.memberId, mealDefaults.mealTypeId],
      set: { qty: p.qty, deleted: false, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id },
    });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'SET_DEFAULT',
      entity: 'mealDefault',
      entityId: before?.id ?? null,
      before: before ? { qty: before.qty } : null,
      after: { memberId: member.id, mealTypeId: type.id, qty: p.qty },
      at: ctx.at,
    }),
  };
}
