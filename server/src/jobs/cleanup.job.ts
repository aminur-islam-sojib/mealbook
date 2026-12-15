import { Injectable, Logger } from '@nestjs/common';
import { Cron } from '@nestjs/schedule';
import { lt } from 'drizzle-orm';
import { Config } from '../config.js';
import { Clock } from '../common/clock.js';
import type { Db } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import { appliedOps, invites, sessions } from '../db/schema.js';

const DAY_MS = 86_400_000;
/**
 * How long a sent op's answer is kept. Longer than a session lasts (90 days), so a phone can
 * never resend an op whose answer is gone: by then it has had to sign in again.
 */
export const APPLIED_OPS_DAYS = 120;
export const OLD_INVITE_DAYS = 30;

/** Every night: expired sessions, old op answers and long-expired invite codes. */
@Injectable()
export class CleanupJob {
  private readonly log = new Logger('CleanupJob');

  constructor(
    @InjectDb() private readonly db: Db,
    private readonly clock: Clock,
    private readonly config: Config,
  ) {}

  // 03:17 Dhaka time (21:17 UTC), a quiet hour.
  @Cron('17 21 * * *', { name: 'cleanup' })
  async nightly(): Promise<void> {
    if (!this.config.lockJob) return;
    try {
      const r = await this.runOnce(this.clock.now());
      this.log.log(`removed ${r.sessions} sessions, ${r.appliedOps} op answers, ${r.invites} invites`);
    } catch (e) {
      this.log.error(e instanceof Error ? (e.stack ?? e.message) : String(e));
    }
  }

  async runOnce(now: number): Promise<{ sessions: number; appliedOps: number; invites: number }> {
    const s = await this.db.delete(sessions).where(lt(sessions.expiresAt, new Date(now))).returning({ h: sessions.tokenHash });
    const a = await this.db
      .delete(appliedOps)
      .where(lt(appliedOps.at, new Date(now - APPLIED_OPS_DAYS * DAY_MS)))
      .returning({ id: appliedOps.opId });
    const i = await this.db
      .delete(invites)
      .where(lt(invites.expiresAt, new Date(now - OLD_INVITE_DAYS * DAY_MS)))
      .returning({ c: invites.code });
    return { sessions: s.length, appliedOps: a.length, invites: i.length };
  }
}
