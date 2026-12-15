import { and, count, eq, max, sql } from 'drizzle-orm';
import { AppError, invalid, notFound } from '../common/errors.js';
import { newId } from '../common/ids.js';
import { NEXT_VERSION } from '../db/db.js';
import { duties, mealDefaults, mealTypes, members, messes } from '../db/schema.js';
import { logActivity } from '../activity/activity.js';
import { MAX_ACTIVE_MEAL_TYPES, firstOpenDay, isPresent } from '../messes/days.js';
import { addMember, assertRoomFor, currentMemberWhere } from '../messes/mess-data.js';
import type { OpCtx } from './op-context.js';
import type { OpPayload } from './op-schemas.js';
import type { Outcome } from './outcome.js';

// Duty roster, members without the app, meal types and mess settings.

export async function setDuty(ctx: OpCtx, p: OpPayload<'SetDuty'>): Promise<Outcome> {
  ctx.require('SET_DUTY', 'Only the Owner or Manager sets the bazar roster.');
  const member = await ctx.member(p.memberId);
  await ctx.checkDay(p.day);
  if (!isPresent(member, p.day)) throw new AppError('NOT_PRESENT', 'The member is not in the mess on that day.');
  await ctx.tx
    .insert(duties)
    .values({ id: newId(), messId: ctx.messId, day: p.day, memberId: member.id, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .onConflictDoUpdate({
      target: [duties.messId, duties.day, duties.memberId],
      set: { deleted: false, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id },
    });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'SET_DUTY',
      entity: 'duty',
      after: { day: p.day, memberId: member.id },
      at: ctx.at,
    }),
  };
}

export async function clearDuty(ctx: OpCtx, p: OpPayload<'ClearDuty'>): Promise<Outcome> {
  ctx.require('SET_DUTY', 'Only the Owner or Manager sets the bazar roster.');
  const [row] = await ctx.tx
    .select()
    .from(duties)
    .where(and(eq(duties.messId, ctx.messId), eq(duties.day, p.day), eq(duties.memberId, p.memberId), eq(duties.deleted, false)));
  if (!row) throw notFound('Duty');
  await ctx.checkDay(p.day);
  await ctx.tx
    .update(duties)
    .set({ deleted: true, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(duties.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'CLEAR_DUTY',
      entity: 'duty',
      entityId: row.id,
      before: { day: p.day, memberId: p.memberId },
      at: ctx.at,
    }),
  };
}

export async function addMemberWithoutApp(ctx: OpCtx, p: OpPayload<'AddMemberWithoutApp'>): Promise<Outcome> {
  ctx.require('ADD_MEMBER_WITHOUT_APP', 'Only the Owner or Manager adds members.');
  const joinedDay = p.joinedDay ?? ctx.today;
  await ctx.checkDay(joinedDay);
  const [taken] = await ctx.tx.select({ id: members.id }).from(members).where(eq(members.id, p.id));
  if (taken) throw new AppError('CONFLICT', 'A member with this id already exists.');
  await assertRoomFor(ctx.tx, ctx.messId, ctx.today);
  await addMember(ctx.tx, { id: p.id, messId: ctx.messId, userId: null, name: p.name, role: 'MEMBER', joinedDay, by: ctx.actor.id, at: ctx.at });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'ADD_MEMBER',
      entity: 'member',
      entityId: p.id,
      after: { name: p.name, joinedDay },
      at: ctx.at,
    }),
  };
}

export async function renameMember(ctx: OpCtx, p: OpPayload<'RenameMember'>): Promise<Outcome> {
  ctx.require('RENAME_MEMBER', 'Only the Owner or Manager renames members.');
  const member = await ctx.member(p.memberId);
  await ctx.tx
    .update(members)
    .set({ name: p.name, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(members.id, member.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'RENAME_MEMBER',
      entity: 'member',
      entityId: member.id,
      before: { name: member.name },
      after: { name: p.name },
      at: ctx.at,
    }),
  };
}

async function activeTypeCount(ctx: OpCtx): Promise<number> {
  const [row] = await ctx.tx
    .select({ n: count() })
    .from(mealTypes)
    .where(and(eq(mealTypes.messId, ctx.messId), eq(mealTypes.active, true), eq(mealTypes.deleted, false)));
  return row?.n ?? 0;
}

/** A default of 1 for every current member who has none for this meal type. */
async function fillDefaults(ctx: OpCtx, mealTypeId: string): Promise<void> {
  const current = await ctx.tx.select({ id: members.id }).from(members).where(currentMemberWhere(ctx.messId, ctx.today));
  if (current.length === 0) return;
  await ctx.tx
    .insert(mealDefaults)
    .values(current.map((m) => ({ id: newId(), messId: ctx.messId, memberId: m.id, mealTypeId, qty: 1, updatedAt: ctx.at, updatedBy: ctx.actor.id })))
    .onConflictDoNothing();
}

export async function addMealType(ctx: OpCtx, p: OpPayload<'AddMealType'>): Promise<Outcome> {
  ctx.require('EDIT_MEAL_TYPES', 'Only the Owner or Manager changes meal types.');
  if ((await activeTypeCount(ctx)) >= MAX_ACTIVE_MEAL_TYPES) throw invalid(`At most ${MAX_ACTIVE_MEAL_TYPES} meal types can be on.`);
  const [taken] = await ctx.tx.select({ id: mealTypes.id }).from(mealTypes).where(eq(mealTypes.id, p.id));
  if (taken) throw new AppError('CONFLICT', 'A meal type with this id already exists.');
  const [last] = await ctx.tx.select({ sort: max(mealTypes.sort) }).from(mealTypes).where(eq(mealTypes.messId, ctx.messId));
  await ctx.tx.insert(mealTypes).values({
    id: p.id,
    messId: ctx.messId,
    name: p.name,
    weight: p.weight,
    cutoffDayOffset: p.cutoffDayOffset,
    cutoffMinute: p.cutoffMinute,
    sort: (last?.sort ?? -1) + 1,
    active: true,
    lockFromDay: firstOpenDay(p.cutoffDayOffset, p.cutoffMinute, ctx.now),
    updatedAt: ctx.at,
    updatedBy: ctx.actor.id,
  });
  await fillDefaults(ctx, p.id);
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'ADD_MEAL_TYPE',
      entity: 'mealType',
      entityId: p.id,
      after: { name: p.name, weight: p.weight, cutoffDayOffset: p.cutoffDayOffset, cutoffMinute: p.cutoffMinute },
      at: ctx.at,
    }),
  };
}

/**
 * Name, weight, cutoff, order, on/off. A new weight counts only for meals that lock after the
 * change (PRD 6.5). Switching a type back on starts its locks from the next open cutoff.
 */
export async function editMealType(ctx: OpCtx, p: OpPayload<'EditMealType'>): Promise<Outcome> {
  ctx.require('EDIT_MEAL_TYPES', 'Only the Owner or Manager changes meal types.');
  const type = await ctx.mealType(p.mealTypeId);
  const turningOn = p.active && !type.active;
  const turningOff = !p.active && type.active;
  if (turningOn && (await activeTypeCount(ctx)) >= MAX_ACTIVE_MEAL_TYPES) {
    throw invalid(`At most ${MAX_ACTIVE_MEAL_TYPES} meal types can be on.`);
  }
  if (turningOff && (await activeTypeCount(ctx)) <= 1) throw invalid('At least one meal type must stay on.');
  await ctx.tx
    .update(mealTypes)
    .set({
      name: p.name,
      weight: p.weight,
      cutoffDayOffset: p.cutoffDayOffset,
      cutoffMinute: p.cutoffMinute,
      sort: p.sort,
      active: p.active,
      ...(turningOn ? { lockFromDay: sql`greatest(${mealTypes.lockFromDay}, ${firstOpenDay(p.cutoffDayOffset, p.cutoffMinute, ctx.now)}::int)` } : {}),
      version: NEXT_VERSION,
      updatedAt: ctx.at,
      updatedBy: ctx.actor.id,
    })
    .where(eq(mealTypes.id, type.id));
  if (turningOn) await fillDefaults(ctx, type.id);
  const view = (t: { name: string; weight: number; cutoffDayOffset: number; cutoffMinute: number; sort: number; active: boolean }) => ({
    name: t.name,
    weight: t.weight,
    cutoffDayOffset: t.cutoffDayOffset,
    cutoffMinute: t.cutoffMinute,
    sort: t.sort,
    active: t.active,
  });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'EDIT_MEAL_TYPE',
      entity: 'mealType',
      entityId: type.id,
      before: view(type),
      after: view(p),
      at: ctx.at,
    }),
  };
}

/** Name, how shared costs split, and the day months start (used from the next month). */
export async function editMessSettings(ctx: OpCtx, p: OpPayload<'EditMessSettings'>): Promise<Outcome> {
  ctx.require('EDIT_SETTINGS', 'Only the Owner or Manager changes mess settings.');
  const [mess] = await ctx.tx.select().from(messes).where(eq(messes.id, ctx.messId));
  if (!mess) throw notFound('Mess');
  await ctx.tx
    .update(messes)
    .set({ name: p.name, sharedSplit: p.sharedSplit, monthStartDay: p.monthStartDay, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(messes.id, ctx.messId));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'EDIT_SETTINGS',
      entity: 'mess',
      entityId: ctx.messId,
      before: { name: mess.name, sharedSplit: mess.sharedSplit, monthStartDay: mess.monthStartDay },
      after: p,
      at: ctx.at,
    }),
  };
}
