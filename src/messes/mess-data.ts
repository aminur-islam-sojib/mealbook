import { and, asc, count, eq, gte, isNull, or } from 'drizzle-orm';
import type { Conn, Tx } from '../db/db.js';
import { NEXT_VERSION } from '../db/db.js';
import { mealDefaults, mealTypes, members, messes, periods } from '../db/schema.js';
import { newId } from '../common/ids.js';
import { AppError } from '../common/errors.js';
import type { Role } from '../rules/model.js';
import { MESS_LIMIT } from './days.js';

export type MemberRow = typeof members.$inferSelect;

/** Members who have not left (or leave today or later). */
export const currentMemberWhere = (messId: string, today: number) =>
  and(eq(members.messId, messId), eq(members.deleted, false), or(isNull(members.leftDay), gte(members.leftDay, today)));

export async function countCurrentMembers(c: Conn, messId: string, today: number): Promise<number> {
  const [row] = await c.select({ n: count() }).from(members).where(currentMemberWhere(messId, today));
  return row?.n ?? 0;
}

export async function assertRoomFor(c: Conn, messId: string, today: number): Promise<void> {
  if ((await countCurrentMembers(c, messId, today)) >= MESS_LIMIT) {
    throw new AppError('MESS_FULL', `A mess can have at most ${MESS_LIMIT} members.`);
  }
}

export async function findMember(c: Conn, messId: string, memberId: string): Promise<MemberRow | undefined> {
  const [row] = await c
    .select()
    .from(members)
    .where(and(eq(members.id, memberId), eq(members.messId, messId), eq(members.deleted, false)));
  return row;
}

/** The user's current row in the mess, if any. */
export async function findUserMember(c: Conn, messId: string, userId: string, today: number): Promise<MemberRow | undefined> {
  const [row] = await c
    .select()
    .from(members)
    .innerJoin(messes, eq(messes.id, members.messId))
    .where(and(currentMemberWhere(messId, today), eq(members.userId, userId), eq(messes.deleted, false)));
  return row?.members;
}

export interface NewMember {
  id: string;
  messId: string;
  userId: string | null;
  name: string;
  role: Role;
  joinedDay: number;
  /** Who added them (a member id), or null when they joined themselves. */
  by: string | null;
  at: Date;
}

/** Adds a member with a default of 1 for every active meal type ("everything on"). */
export async function addMember(tx: Tx, m: NewMember): Promise<MemberRow> {
  const [row] = await tx
    .insert(members)
    .values({
      id: m.id,
      messId: m.messId,
      userId: m.userId,
      name: m.name,
      role: m.role,
      joinedDay: m.joinedDay,
      updatedAt: m.at,
      updatedBy: m.by ?? m.id,
    })
    .returning();
  const types = await tx
    .select({ id: mealTypes.id })
    .from(mealTypes)
    .where(and(eq(mealTypes.messId, m.messId), eq(mealTypes.active, true), eq(mealTypes.deleted, false)))
    .orderBy(asc(mealTypes.sort));
  if (types.length > 0) {
    await tx.insert(mealDefaults).values(
      types.map((t) => ({
        id: newId(),
        messId: m.messId,
        memberId: m.id,
        mealTypeId: t.id,
        qty: 1,
        updatedAt: m.at,
        updatedBy: m.by ?? m.id,
      })),
    );
  }
  return row!;
}

export async function setRole(tx: Tx, memberId: string, role: Role, by: string, at: Date): Promise<void> {
  await tx
    .update(members)
    .set({ role, version: NEXT_VERSION, updatedAt: at, updatedBy: by })
    .where(eq(members.id, memberId));
}

export async function loadPeriods(c: Conn, messId: string) {
  return c
    .select({ id: periods.id, startDay: periods.startDay, endDay: periods.endDay, status: periods.status })
    .from(periods)
    .where(and(eq(periods.messId, messId), eq(periods.deleted, false)));
}
