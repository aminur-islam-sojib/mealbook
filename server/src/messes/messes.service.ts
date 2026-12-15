import { Injectable } from '@nestjs/common';
import { and, asc, eq, gt, gte, isNull, or } from 'drizzle-orm';
import { Clock } from '../common/clock.js';
import { AppError, forbidden, invalid, notFound } from '../common/errors.js';
import { newId, newInviteCode } from '../common/ids.js';
import { type Db, NEXT_VERSION, type Tx, inMessTx, isUniqueViolation } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import { duties, invites, mealTypes, meals, members, messes, periods } from '../db/schema.js';
import { logActivity } from '../activity/activity.js';
import type { UserCtx } from '../auth/request.js';
import { periodFor } from '../rules/dates.js';
import { can } from '../rules/permissions.js';
import type { Role, SharedSplit } from '../rules/model.js';
import { DAY_MS, MAX_FUTURE_DAYS, checkDay, firstOpenDay, isCurrent, todayOf } from './days.js';
import { type MemberRow, addMember, assertRoomFor, findMember, findUserMember, loadPeriods, setRole } from './mess-data.js';
import { type Lang, PRESET_TYPES, type Preset } from './presets.js';

export interface MessOut {
  id: string;
  name: string;
  memberId: string;
  role: Role;
}

export interface CreateMessIn {
  id?: string;
  name: string;
  preset: Preset;
  lang: Lang;
  sharedSplit: SharedSplit;
  monthStartDay: number;
  memberName?: string;
}

export const INVITE_DAYS = 7;

@Injectable()
export class MessesService {
  constructor(
    @InjectDb() private readonly db: Db,
    private readonly clock: Clock,
  ) {}

  private now() {
    const now = this.clock.now();
    return { now, at: new Date(now), today: todayOf(now) };
  }

  /** My current messes, by name. */
  async myMesses(userId: string): Promise<MessOut[]> {
    const { today } = this.now();
    const rows = await this.db
      .select({ id: messes.id, name: messes.name, memberId: members.id, role: members.role })
      .from(members)
      .innerJoin(messes, eq(messes.id, members.messId))
      .where(
        and(
          eq(members.userId, userId),
          eq(members.deleted, false),
          eq(messes.deleted, false),
          or(isNull(members.leftDay), gte(members.leftDay, today)),
        ),
      )
      .orderBy(asc(messes.name), asc(messes.id));
    return rows.map((r) => ({ ...r, role: r.role as Role }));
  }

  /** Creates a mess with its meal types, the Owner and the first (open) month. */
  async create(user: UserCtx, input: CreateMessIn): Promise<MessOut> {
    const { now, at, today } = this.now();
    const messId = input.id ?? newId();
    try {
      return await inMessTx(this.db, messId, async (tx) => {
        const [existing] = await tx.select().from(messes).where(eq(messes.id, messId));
        if (existing) {
          // The same request sent again (the phone retried): give back what it made.
          const me = existing.createdByUser === user.id ? await findUserMember(tx, messId, user.id, today) : undefined;
          if (!me) throw new AppError('CONFLICT', 'A mess with this id already exists.');
          return { id: existing.id, name: existing.name, memberId: me.id, role: me.role as Role };
        }
        const ownerId = newId();
        await tx.insert(messes).values({
          id: messId,
          name: input.name.trim(),
          sharedSplit: input.sharedSplit,
          monthStartDay: input.monthStartDay,
          createdAt: at,
          createdByUser: user.id,
          updatedAt: at,
          updatedBy: ownerId,
        });
        await tx.insert(mealTypes).values(
          PRESET_TYPES[input.preset].map((p, i) => ({
            id: newId(),
            messId,
            name: p.name[input.lang],
            weight: p.weight,
            cutoffDayOffset: p.cutoffDayOffset,
            cutoffMinute: p.cutoffMinute,
            sort: i,
            lockFromDay: firstOpenDay(p.cutoffDayOffset, p.cutoffMinute, now),
            updatedAt: at,
            updatedBy: ownerId,
          })),
        );
        const name = (input.memberName ?? user.name).trim().slice(0, 40) || 'Owner';
        await addMember(tx, { id: ownerId, messId, userId: user.id, name, role: 'OWNER', joinedDay: today, by: ownerId, at });
        const range = periodFor(today, input.monthStartDay);
        await tx.insert(periods).values({
          id: newId(),
          messId,
          startDay: range.startDay,
          endDay: range.endDay,
          status: 'OPEN',
          managerMemberId: null,
          updatedAt: at,
          updatedBy: ownerId,
        });
        await logActivity(tx, {
          messId,
          actorMemberId: ownerId,
          action: 'CREATE_MESS',
          entity: 'mess',
          entityId: messId,
          after: { name: input.name.trim(), preset: input.preset },
          at,
        });
        return { id: messId, name: input.name.trim(), memberId: ownerId, role: 'OWNER' as Role };
      });
    } catch (e) {
      if (isUniqueViolation(e)) throw new AppError('CONFLICT', 'A mess with this id already exists.');
      throw e;
    }
  }

  /** A join code; with `claimMemberId`, one that lets one person take over a member without the app. */
  async createInvite(actor: { id: string; messId: string }, claimMemberId: string | null) {
    const { now, at, today } = this.now();
    if (claimMemberId) {
      const m = await findMember(this.db, actor.messId, claimMemberId);
      if (!m || !isCurrent(m, today)) throw notFound('Member');
      if (m.userId) throw new AppError('CONFLICT', 'This member already uses the app.');
    }
    const expiresAt = new Date(now + INVITE_DAYS * DAY_MS);
    const usesLeft = claimMemberId ? 1 : 50;
    for (let attempt = 0; ; attempt++) {
      const code = newInviteCode();
      try {
        await this.db.insert(invites).values({
          code,
          messId: actor.messId,
          claimMemberId,
          createdBy: actor.id,
          createdAt: at,
          expiresAt,
          usesLeft,
        });
        return { code, expiresAt: expiresAt.getTime(), claimMemberId, usesLeft };
      } catch (e) {
        if (!isUniqueViolation(e) || attempt >= 4) throw e;
      }
    }
  }

  /** Joins with a code: as a new Member, or by claiming a member without the app. */
  async join(user: UserCtx, rawCode: string): Promise<MessOut> {
    const { at, today } = this.now();
    const code = rawCode.toUpperCase().replace(/[\s-]/g, '');
    const [found] = await this.db.select().from(invites).where(eq(invites.code, code));
    const gone = () => new AppError('NOT_FOUND', 'This code is wrong or has expired.');
    if (!found) throw gone();
    return inMessTx(this.db, found.messId, async (tx) => {
      const [mess] = await tx.select().from(messes).where(and(eq(messes.id, found.messId), eq(messes.deleted, false)));
      if (!mess) throw gone();
      const mine = await findUserMember(tx, mess.id, user.id, today);
      // Already in (or the same join sent twice): no use of the code is spent.
      if (mine) return { id: mess.id, name: mess.name, memberId: mine.id, role: mine.role as Role };
      const [invite] = await tx
        .select()
        .from(invites)
        .where(and(eq(invites.code, code), gt(invites.expiresAt, at), gt(invites.usesLeft, 0)));
      if (!invite) throw gone();
      let member: MemberRow;
      if (invite.claimMemberId) {
        const target = await findMember(tx, mess.id, invite.claimMemberId);
        if (!target || !isCurrent(target, today)) throw new AppError('CONFLICT', 'This member is no longer in the mess.');
        if (target.userId) throw new AppError('CONFLICT', 'Someone already claimed this member.');
        const [row] = await tx
          .update(members)
          .set({ userId: user.id, version: NEXT_VERSION, updatedAt: at, updatedBy: target.id })
          .where(eq(members.id, target.id))
          .returning();
        member = row!;
        await logActivity(tx, { messId: mess.id, actorMemberId: target.id, action: 'CLAIM_MEMBER', entity: 'member', entityId: target.id, at });
      } else {
        await assertRoomFor(tx, mess.id, today);
        const id = newId();
        member = await addMember(tx, { id, messId: mess.id, userId: user.id, name: user.name.slice(0, 40), role: 'MEMBER', joinedDay: today, by: null, at });
        await logActivity(tx, { messId: mess.id, actorMemberId: id, action: 'JOIN', entity: 'member', entityId: id, after: { name: member.name, joinedDay: today }, at });
      }
      await tx.update(invites).set({ usesLeft: invite.usesLeft - 1 }).where(eq(invites.code, code));
      return { id: mess.id, name: mess.name, memberId: member.id, role: member.role as Role };
    });
  }

  /** Owner only: make someone the Manager (the old Manager becomes a Member) or a Member. */
  async setMemberRole(actor: { id: string; messId: string }, targetId: string, role: 'MANAGER' | 'MEMBER') {
    const { at, today } = this.now();
    return inMessTx(this.db, actor.messId, async (tx) => {
      const me = await this.reloadActor(tx, actor, today, 'SET_ROLE');
      const target = await findMember(tx, actor.messId, targetId);
      if (!target || !isCurrent(target, today)) throw notFound('Member');
      if (target.role === 'OWNER') throw invalid("The Owner's role can't be changed. Hand over ownership instead.");
      if (role === 'MANAGER' && !target.userId) throw new AppError('NEEDS_ACCOUNT', 'A Manager must use the app.');
      if (target.role !== role) {
        if (role === 'MANAGER') {
          const [old] = await tx.select().from(members).where(and(eq(members.messId, actor.messId), eq(members.role, 'MANAGER')));
          if (old) await setRole(tx, old.id, 'MEMBER', me.id, at);
        }
        await setRole(tx, target.id, role, me.id, at);
        await logActivity(tx, { messId: actor.messId, actorMemberId: me.id, action: 'SET_ROLE', entity: 'member', entityId: target.id, before: { role: target.role }, after: { role }, at });
      }
      return { memberId: target.id, role };
    });
  }

  /** Owner only: hand over ownership. The old Owner becomes a Member. */
  async transferOwnership(actor: { id: string; messId: string }, targetId: string) {
    const { at, today } = this.now();
    return inMessTx(this.db, actor.messId, async (tx) => {
      const me = await this.reloadActor(tx, actor, today, 'TRANSFER_OWNERSHIP');
      const target = await findMember(tx, actor.messId, targetId);
      if (!target || !isCurrent(target, today)) throw notFound('Member');
      if (target.id === me.id) throw invalid('You are already the Owner.');
      if (!target.userId) throw new AppError('NEEDS_ACCOUNT', 'The new Owner must use the app.');
      await setRole(tx, me.id, 'MEMBER', me.id, at);
      await setRole(tx, target.id, 'OWNER', me.id, at);
      await logActivity(tx, { messId: actor.messId, actorMemberId: me.id, action: 'TRANSFER_OWNER', entity: 'member', entityId: target.id, before: { owner: me.id }, after: { owner: target.id }, at });
      return { ownerMemberId: target.id };
    });
  }

  /** Owner only: the member's last day in the mess. Their history stays; later meals go. */
  async removeMember(actor: { id: string; messId: string }, targetId: string, lastDay: number | undefined) {
    const { at, today } = this.now();
    return inMessTx(this.db, actor.messId, async (tx) => {
      const me = await this.reloadActor(tx, actor, today, 'REMOVE_MEMBER');
      const target = await findMember(tx, actor.messId, targetId);
      if (!target || !isCurrent(target, today)) throw notFound('Member');
      if (target.role === 'OWNER') throw invalid("The Owner can't be removed.");
      const day = lastDay ?? today;
      await this.endMembership(tx, target, day, me.id, at, today, 'REMOVE_MEMBER');
      return { memberId: target.id, lastDay: day };
    });
  }

  /** Manager or Member: leave the mess today. The Owner must hand over ownership first. */
  async leave(actor: { id: string; messId: string }) {
    const { at, today } = this.now();
    return inMessTx(this.db, actor.messId, async (tx) => {
      const me = await findMember(tx, actor.messId, actor.id);
      if (!me || !isCurrent(me, today)) throw notFound('Mess');
      if (me.role === 'OWNER') throw new AppError('OWNER_MUST_TRANSFER', 'Hand over ownership before leaving.');
      await this.endMembership(tx, me, today, me.id, at, today, 'LEAVE');
      return { memberId: me.id, lastDay: today };
    });
  }

  /** Sets the last day, drops the Manager role, and removes meals and duties after that day. */
  async endMembership(tx: Tx, target: MemberRow, lastDay: number, by: string, at: Date, today: number, action: string) {
    const ps = await loadPeriods(tx, target.messId);
    if (lastDay < target.joinedDay - 1) throw invalid('The last day is before the member joined.');
    if (lastDay > today + MAX_FUTURE_DAYS) throw new AppError('OUT_OF_RANGE', 'That day is too far ahead.');
    if (lastDay >= target.joinedDay) checkDay(ps, lastDay, today);
    else checkDay(ps, target.joinedDay, today);
    await tx
      .update(members)
      .set({ leftDay: lastDay, role: target.role === 'MANAGER' ? 'MEMBER' : target.role, version: NEXT_VERSION, updatedAt: at, updatedBy: by })
      .where(eq(members.id, target.id));
    await tx
      .update(meals)
      .set({ deleted: true, version: NEXT_VERSION, updatedAt: at, updatedBy: by })
      .where(and(eq(meals.memberId, target.id), gt(meals.day, lastDay), eq(meals.deleted, false)));
    await tx
      .update(duties)
      .set({ deleted: true, version: NEXT_VERSION, updatedAt: at, updatedBy: by })
      .where(and(eq(duties.memberId, target.id), gt(duties.day, lastDay), eq(duties.deleted, false)));
    await tx.update(invites).set({ usesLeft: 0 }).where(eq(invites.claimMemberId, target.id));
    await logActivity(tx, { messId: target.messId, actorMemberId: by, action, entity: 'member', entityId: target.id, before: { leftDay: target.leftDay, role: target.role }, after: { leftDay: lastDay }, at });
  }

  /** The actor read again inside the transaction, so a role changed a moment ago counts. */
  private async reloadActor(tx: Tx, actor: { id: string; messId: string }, today: number, action: Parameters<typeof can>[1]) {
    const me = await findMember(tx, actor.messId, actor.id);
    if (!me || !isCurrent(me, today)) throw notFound('Mess');
    if (!can(me.role as Role, action)) throw forbidden();
    return me;
  }
}
