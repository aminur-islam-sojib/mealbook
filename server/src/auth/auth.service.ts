import { Injectable } from '@nestjs/common';
import { and, eq, gt, isNull } from 'drizzle-orm';
import { Config } from '../config.js';
import { Clock } from '../common/clock.js';
import { AppError } from '../common/errors.js';
import { newId } from '../common/ids.js';
import type { Db } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import { sessions, users } from '../db/schema.js';
import { GoogleVerifier, type GoogleIdentity, parseDevToken } from './google-verifier.js';
import type { UserCtx } from './request.js';
import { hashToken, newSessionToken } from './tokens.js';

const DAY_MS = 86_400_000;
export const SESSION_DAYS = 90;

export interface UserOut {
  id: string;
  name: string;
  email: string | null;
  photoUrl: string | null;
}

@Injectable()
export class AuthService {
  constructor(
    @InjectDb() private readonly db: Db,
    private readonly google: GoogleVerifier,
    private readonly config: Config,
    private readonly clock: Clock,
  ) {}

  /** Google ID token → our own session token. Creates the user on first sign-in. */
  async signIn(idToken: string, device: string | null): Promise<{ token: string; user: UserOut }> {
    const identity = (this.config.devLogin && parseDevToken(idToken)) || (await this.google.verify(idToken));
    const user = await this.upsertUser(identity);
    const token = newSessionToken();
    const now = this.clock.now();
    await this.db.insert(sessions).values({
      tokenHash: hashToken(token),
      userId: user.id,
      device,
      createdAt: new Date(now),
      lastUsedAt: new Date(now),
      expiresAt: new Date(now + SESSION_DAYS * DAY_MS),
    });
    return { token, user };
  }

  private async upsertUser(g: GoogleIdentity): Promise<UserOut> {
    const now = new Date(this.clock.now());
    // The name is taken from Google only the first time; after that it is the user's to change.
    const [row] = await this.db
      .insert(users)
      .values({ id: newId(), googleSub: g.sub, email: g.email, name: g.name.slice(0, 40), photoUrl: g.photoUrl, createdAt: now })
      .onConflictDoUpdate({ target: users.googleSub, set: { email: g.email, photoUrl: g.photoUrl } })
      .returning();
    if (!row) throw new Error('user upsert returned nothing');
    return { id: row.id, name: row.name, email: row.email, photoUrl: row.photoUrl };
  }

  /** Session token → user, or null. Renews the session at most once a day. */
  async authenticate(token: string): Promise<{ user: UserCtx; hash: string } | null> {
    const hash = hashToken(token);
    const now = this.clock.now();
    const [row] = await this.db
      .select({ id: users.id, name: users.name, lastUsedAt: sessions.lastUsedAt })
      .from(sessions)
      .innerJoin(users, eq(users.id, sessions.userId))
      .where(and(eq(sessions.tokenHash, hash), gt(sessions.expiresAt, new Date(now)), isNull(users.deletedAt)));
    if (!row) return null;
    if (now - row.lastUsedAt.getTime() >= DAY_MS) {
      await this.db
        .update(sessions)
        .set({ lastUsedAt: new Date(now), expiresAt: new Date(now + SESSION_DAYS * DAY_MS) })
        .where(eq(sessions.tokenHash, hash));
    }
    return { user: { id: row.id, name: row.name }, hash };
  }

  async logout(hash: string): Promise<void> {
    await this.db.delete(sessions).where(eq(sessions.tokenHash, hash));
  }

  static unauthorized(): AppError {
    return new AppError('UNAUTHORIZED', 'Sign in again.');
  }
}
