import { Injectable } from '@nestjs/common';
import { and, asc, eq, isNotNull, ne } from 'drizzle-orm';
import { Clock } from '../common/clock.js';
import { type Db, NEXT_VERSION, inMessTx } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import { members, sessions, users } from '../db/schema.js';
import { logActivity } from '../activity/activity.js';
import type { UserOut } from '../auth/auth.service.js';
import { notFound } from '../common/errors.js';
import { isCurrent, todayOf } from '../messes/days.js';
import { currentMemberWhere, setRole } from '../messes/mess-data.js';
import { type MessOut, MessesService } from '../messes/messes.service.js';

@Injectable()
export class MeService {
  constructor(
    @InjectDb() private readonly db: Db,
    private readonly messes: MessesService,
    private readonly clock: Clock,
  ) {}

  async me(userId: string): Promise<{ user: UserOut; messes: MessOut[] }> {
    const [u] = await this.db.select().from(users).where(eq(users.id, userId));
    if (!u) throw notFound('User');
    return {
      user: { id: u.id, name: u.name, email: u.email, photoUrl: u.photoUrl },
      messes: await this.messes.myMesses(userId),
    };
  }

  /** My own name. Each mess keeps the name it knows me by (members.name). */
  async rename(userId: string, name: string): Promise<UserOut> {
    const [u] = await this.db.update(users).set({ name }).where(eq(users.id, userId)).returning();
    if (!u) throw notFound('User');
    return { id: u.id, name: u.name, email: u.email, photoUrl: u.photoUrl };
  }

  /**
   * Deletes the account (a Play Store rule). In every mess the person becomes a member without
   * the app under the name the mess used, so past months still add up (ARCHITECTURE section 11).
   * An Owner's mess passes to its Manager, or else to the longest-standing member with the app.
   * Safe to run again if it stops half way.
   */
  async deleteAccount(userId: string): Promise<void> {
    const now = this.clock.now();
    const at = new Date(now);
    const today = todayOf(now);
    const rows = await this.db
      .select({ messId: members.messId })
      .from(members)
      .where(and(eq(members.userId, userId), eq(members.deleted, false)));
    const messIds = [...new Set(rows.map((r) => r.messId))];
    for (const messId of messIds) {
      await inMessTx(this.db, messId, async (tx) => {
        const mine = await tx.select().from(members).where(and(eq(members.messId, messId), eq(members.userId, userId)));
        for (const m of mine) {
          let role = m.role;
          if (m.role === 'OWNER' && isCurrent(m, today)) {
            const candidates = await tx
              .select()
              .from(members)
              .where(and(currentMemberWhere(messId, today), isNotNull(members.userId), ne(members.userId, userId)))
              .orderBy(asc(members.joinedDay), asc(members.id));
            const next = candidates.find((c) => c.role === 'MANAGER') ?? candidates[0];
            if (next) {
              await setRole(tx, m.id, 'MEMBER', m.id, at);
              await setRole(tx, next.id, 'OWNER', m.id, at);
              role = 'MEMBER';
              await logActivity(tx, { messId, actorMemberId: m.id, action: 'TRANSFER_OWNER', entity: 'member', entityId: next.id, before: { owner: m.id }, after: { owner: next.id }, at });
            }
          }
          if (role === 'MANAGER') role = 'MEMBER';
          await tx
            .update(members)
            .set({ userId: null, role, version: NEXT_VERSION, updatedAt: at, updatedBy: m.id })
            .where(eq(members.id, m.id));
          await logActivity(tx, { messId, actorMemberId: m.id, action: 'ACCOUNT_DELETED', entity: 'member', entityId: m.id, at });
        }
      });
    }
    await this.db.transaction(async (tx) => {
      await tx.delete(sessions).where(eq(sessions.userId, userId));
      await tx
        .update(users)
        .set({ googleSub: null, email: null, photoUrl: null, name: 'Deleted user', deletedAt: at })
        .where(eq(users.id, userId));
    });
  }
}
