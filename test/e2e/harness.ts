import 'reflect-metadata';
import type { NestExpressApplication } from '@nestjs/platform-express';
import { Test } from '@nestjs/testing';
import { sql } from 'drizzle-orm';
import type pg from 'pg';
import request from 'supertest';
import type { App } from 'supertest/types.js';
import { AppModule } from '../../src/app.module.js';
import { setupApp } from '../../src/app.setup.js';
import { Clock } from '../../src/common/clock.js';
import { AppError } from '../../src/common/errors.js';
import { Config } from '../../src/config.js';
import type { Db } from '../../src/db/db.js';
import { DB, PG_POOL } from '../../src/db/db.module.js';
import { GoogleVerifier, type GoogleIdentity } from '../../src/auth/google-verifier.js';
import { MealLockJob } from '../../src/jobs/meal-lock.job.js';
import { epochDay } from '../../src/rules/dates.js';
import { TEST_DATABASE_URL } from './db-url.js';

/** A clock the test moves by hand. */
export class FakeClock {
  constructor(public t: number) {}
  now(): number {
    return this.t;
  }
  set(t: number): void {
    this.t = t;
  }
  advance(ms: number): void {
    this.t += ms;
  }
}

/** Accepts "google:<sub>:<email>:<name>" in place of a real Google ID token. */
export class FakeGoogle extends GoogleVerifier {
  async verify(idToken: string): Promise<GoogleIdentity> {
    const [kind, sub, email, name] = idToken.split(':');
    if (kind !== 'google' || !sub) throw new AppError('UNAUTHORIZED', 'The Google sign-in token is not valid.');
    return { sub, email: email || null, name: name || sub, photoUrl: `https://example.com/${sub}.png` };
  }
}

/** Epoch millis of a Dhaka wall-clock time (UTC+6). */
export const dhaka = (y: number, m: number, d: number, hh = 0, mm = 0): number => Date.UTC(y, m - 1, d, hh - 6, mm);
/** Epoch day of a date. */
export const day = (y: number, m: number, d: number): number => epochDay(y, m, d);

export const HOUR = 3_600_000;
export const DAY = 24 * HOUR;

export interface TestApp {
  app: NestExpressApplication;
  http: App;
  clock: FakeClock;
  db: Db;
  pool: pg.Pool;
  job: MealLockJob;
  config: Config;
  client(token?: string): Client;
  signIn(name: string): Promise<Client>;
  close(): Promise<void>;
}

const TABLES = [
  'applied_ops',
  'invites',
  'sessions',
  'activity',
  'period_results',
  'duties',
  'deposits',
  'costs',
  'periods',
  'meal_locks',
  'meals',
  'meal_defaults',
  'meal_types',
  'members',
  'messes',
  'users',
];

export interface StartOptions {
  now?: number;
  devLogin?: boolean;
  rateLimits?: { auth: number; ops: number };
}

/** Starts the whole server on the test database, emptied first. Default time: Sat 9 Jan 2027, 10:00 Dhaka. */
export async function startApp(opts: StartOptions = {}): Promise<TestApp> {
  const clock = new FakeClock(opts.now ?? dhaka(2027, 1, 9, 10, 0));
  const config = new Config({
    ...Config.fromEnv({ NODE_ENV: 'test' }),
    databaseUrl: TEST_DATABASE_URL,
    devLogin: opts.devLogin ?? false,
    lockJob: false,
    rateLimits: opts.rateLimits ?? { auth: 10_000, ops: 10_000 },
  });
  const moduleRef = await Test.createTestingModule({ imports: [AppModule] })
    .overrideProvider(Config)
    .useValue(config)
    .overrideProvider(Clock)
    .useValue(clock)
    .overrideProvider(GoogleVerifier)
    .useValue(new FakeGoogle())
    .compile();
  const app = moduleRef.createNestApplication<NestExpressApplication>({ bodyParser: false, logger: ['error'] });
  setupApp(app);
  await app.init();
  const db = app.get<Db>(DB);
  await db.execute(sql.raw(`truncate ${TABLES.join(', ')} cascade`));
  await db.execute(sql`alter sequence version_seq restart with 1`);
  const http = app.getHttpServer() as App;
  let n = 0;
  const t: TestApp = {
    app,
    http,
    clock,
    db,
    pool: app.get<pg.Pool>(PG_POOL),
    job: app.get(MealLockJob),
    config,
    client: (token?: string) => new Client(http, token),
    async signIn(name: string) {
      n++;
      const sub = `${name.toLowerCase().replace(/\W+/g, '')}${n}`;
      const res = await request(http).post('/v1/auth/google').send({ idToken: `google:${sub}:${sub}@example.com:${name}` });
      if (res.status !== 200) throw new Error(`sign-in failed: ${res.status} ${JSON.stringify(res.body)}`);
      return new Client(http, res.body.token, res.body.user.id, name);
    },
    close: () => app.close(),
  };
  return t;
}

export interface Op {
  opId?: string;
  type: string;
  payload: unknown;
}

/** One signed-in person (or nobody), talking to the server like the phone will. */
export class Client {
  constructor(
    private readonly http: App,
    readonly token?: string,
    readonly userId?: string,
    readonly name?: string,
  ) {}

  private auth(r: request.Test): request.Test {
    return this.token ? r.set('Authorization', `Bearer ${this.token}`) : r;
  }
  get(path: string) {
    return this.auth(request(this.http).get(path));
  }
  post(path: string, body?: object) {
    return this.auth(request(this.http).post(path)).send(body ?? {});
  }
  patch(path: string, body?: object) {
    return this.auth(request(this.http).patch(path)).send(body ?? {});
  }
  delete(path: string) {
    return this.auth(request(this.http).delete(path));
  }

  /** Sends ops; returns the results array (fails the test on a non-200). */
  async ops(messId: string, ops: Op[]): Promise<OpResult[]> {
    const res = await this.post(`/v1/messes/${messId}/ops`, {
      ops: ops.map((o) => ({ opId: o.opId ?? crypto.randomUUID(), type: o.type, payload: o.payload })),
    });
    if (res.status !== 200) throw new Error(`ops failed: ${res.status} ${JSON.stringify(res.body)}`);
    return res.body.results;
  }

  /** One op; returns its result. */
  async op(messId: string, type: string, payload: unknown, opId?: string): Promise<OpResult> {
    const [r] = await this.ops(messId, [{ type, payload, opId }]);
    return r!;
  }

  async sync(messId: string, since = 0, limit?: number): Promise<SyncPage> {
    const q = limit ? `?since=${since}&limit=${limit}` : `?since=${since}`;
    const res = await this.get(`/v1/messes/${messId}/sync${q}`);
    if (res.status !== 200) throw new Error(`sync failed: ${res.status} ${JSON.stringify(res.body)}`);
    return res.body;
  }

  /** Every page until hasMore is false. */
  async syncAll(messId: string, since = 0, limit?: number): Promise<{ rows: Record<string, Row[]>; next: number; pages: number }> {
    const rows: Record<string, Row[]> = {};
    let next = since;
    let pages = 0;
    for (;;) {
      const page = await this.sync(messId, next, limit);
      pages++;
      for (const [table, list] of Object.entries(page.changes)) (rows[table] ??= []).push(...list);
      next = page.next;
      if (!page.hasMore) return { rows, next, pages };
    }
  }
}

export type Row = Record<string, unknown> & { id: string; version: number };
export interface SyncPage {
  changes: Record<string, Row[]>;
  next: number;
  hasMore: boolean;
  serverTime: number;
}
export type OpResult = {
  opId: string;
  status: 'ok' | 'refused';
  version?: number;
  error?: string;
  message?: string;
  skipped?: { day: number; mealTypeId: string; reason: string }[];
};

export interface MessSetup {
  messId: string;
  owner: Client;
  ownerMemberId: string;
  manager: Client;
  managerMemberId: string;
  member: Client;
  memberMemberId: string;
  /** Meal type ids by English name. */
  types: { Breakfast: string; Lunch: string; Dinner: string };
}

/** A mess with an Owner, a Manager and a Member, all with the app. */
export async function makeMess(t: TestApp, name = 'Green Mess'): Promise<MessSetup> {
  const owner = await t.signIn('Rahim');
  const created = await owner.post('/v1/messes', { name });
  if (created.status !== 201) throw new Error(`create failed: ${created.status} ${JSON.stringify(created.body)}`);
  const messId: string = created.body.id;
  const join = async (who: string) => {
    const c = await t.signIn(who);
    const inv = await owner.post(`/v1/messes/${messId}/invites`, {});
    const res = await c.post('/v1/join', { code: inv.body.code });
    if (res.status !== 200) throw new Error(`join failed: ${res.status} ${JSON.stringify(res.body)}`);
    return { c, memberId: res.body.memberId as string };
  };
  const mgr = await join('Karim');
  const mem = await join('Sajib');
  const r = await owner.post(`/v1/messes/${messId}/members/${mgr.memberId}/role`, { role: 'MANAGER' });
  if (r.status !== 200) throw new Error(`role failed: ${r.status} ${JSON.stringify(r.body)}`);
  const page = await owner.sync(messId);
  const types = Object.fromEntries((page.changes.mealTypes ?? []).map((x) => [x.name as string, x.id])) as MessSetup['types'];
  return {
    messId,
    owner,
    ownerMemberId: created.body.memberId,
    manager: mgr.c,
    managerMemberId: mgr.memberId,
    member: mem.c,
    memberMemberId: mem.memberId,
    types,
  };
}
