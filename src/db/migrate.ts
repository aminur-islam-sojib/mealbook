import { fileURLToPath } from 'node:url';
import { migrate } from 'drizzle-orm/node-postgres/migrator';
import { makeDb, makePool } from './db.js';

/** server/drizzle, from both src/db (tests, tsx) and dist/db (the built server). */
export const MIGRATIONS_FOLDER = fileURLToPath(new URL('../../drizzle', import.meta.url));

/** Brings the database up to the latest migration. Safe to run on every start. */
export async function runMigrations(url: string): Promise<void> {
  const pool = makePool(url);
  try {
    await migrate(makeDb(pool), { migrationsFolder: MIGRATIONS_FOLDER });
  } finally {
    await pool.end();
  }
}
