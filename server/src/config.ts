import { z } from 'zod';

// Server settings, read once from environment variables (see .env.example).
// A wrong value stops the server at start-up with a clear message.

const flag = z
  .enum(['true', 'false', '1', '0', ''])
  .default('false')
  .transform((v) => v === 'true' || v === '1');

/**
 * The host port of docker-compose.dev.yml's PostgreSQL. Not 5432 or 5433, which other projects'
 * databases on the same computer often use already.
 */
export const DEV_PG_PORT = 5434;

/** A database on docker-compose.dev.yml's PostgreSQL (the e2e tests use mealbook_test). */
export function devDatabaseUrl(port: number = DEV_PG_PORT, database = 'mealbook'): string {
  return `postgres://mealbook@localhost:${port}/${database}`;
}

const EnvSchema = z.object({
  NODE_ENV: z.enum(['development', 'production', 'test']).default('development'),
  PORT: z.coerce.number().int().min(1).max(65535).default(3000),
  DATABASE_URL: z.string().min(1).optional(),
  /** Without DATABASE_URL: the port of docker-compose.dev.yml's PostgreSQL, if you moved it off 5434. */
  MEALBOOK_PG_PORT: z.coerce.number().int().min(1).max(65535).default(DEV_PG_PORT),
  /** The OAuth "Web application" client ID; Google ID tokens must be made for it. */
  GOOGLE_WEB_CLIENT_ID: z.string().optional(),
  /** Accept "dev:<sub>:<email>:<name>" as an ID token. Never in production. */
  DEV_LOGIN: flag,
  /** Run the jobs (MealLockJob every minute, CleanupJob nightly). Off in tests, which call them by hand. */
  LOCK_JOB: z
    .enum(['true', 'false', '1', '0', ''])
    .default('true')
    .transform((v) => v !== 'false' && v !== '0'),
  /** Express "trust proxy": set to 1 behind Caddy so the client's IP is used for rate limits. */
  TRUST_PROXY: z.coerce.number().int().min(0).max(5).default(0),
  RATE_LIMIT_AUTH: z.coerce.number().int().min(1).default(10),
  RATE_LIMIT_OPS: z.coerce.number().int().min(1).default(120),
});

export class Config {
  readonly nodeEnv!: 'development' | 'production' | 'test';
  readonly port!: number;
  readonly databaseUrl!: string;
  readonly googleWebClientId!: string | null;
  readonly devLogin!: boolean;
  readonly lockJob!: boolean;
  readonly trustProxy!: number;
  /** Requests per minute: sign-in and join per IP address; ops per user. */
  readonly rateLimits!: { auth: number; ops: number };

  constructor(values: Config) {
    Object.assign(this, values);
  }

  static fromEnv(env: Record<string, string | undefined>): Config {
    const parsed = EnvSchema.safeParse(env);
    if (!parsed.success) {
      const lines = parsed.error.issues.map((i) => `  ${i.path.join('.')}: ${i.message}`);
      throw new Error(`Bad server settings:\n${lines.join('\n')}`);
    }
    const e = parsed.data;
    if (e.NODE_ENV === 'production') {
      if (e.DEV_LOGIN) throw new Error('DEV_LOGIN must never be on in production.');
      if (!e.DATABASE_URL) throw new Error('DATABASE_URL is required in production.');
      if (!e.GOOGLE_WEB_CLIENT_ID) throw new Error('GOOGLE_WEB_CLIENT_ID is required in production.');
    }
    return new Config({
      nodeEnv: e.NODE_ENV,
      port: e.PORT,
      databaseUrl: e.DATABASE_URL ?? devDatabaseUrl(e.MEALBOOK_PG_PORT),
      googleWebClientId: e.GOOGLE_WEB_CLIENT_ID?.trim() || null,
      devLogin: e.DEV_LOGIN,
      lockJob: e.LOCK_JOB,
      trustProxy: e.TRUST_PROXY,
      rateLimits: { auth: e.RATE_LIMIT_AUTH, ops: e.RATE_LIMIT_OPS },
    });
  }
}
