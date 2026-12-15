import { fileURLToPath } from 'node:url';
import type pg from 'pg';
import { migrate } from 'drizzle-orm/node-postgres/migrator';
import { makeDb, makePool } from './db.js';

/** server/drizzle, from both src/db (tests, tsx) and dist/db (the built server). */
export const MIGRATIONS_FOLDER = fileURLToPath(new URL('../../drizzle', import.meta.url));

/**
 * MealBook's own record of applied migrations. Not drizzle's default table, which another
 * project's database may already have (MealBook would then read that project's history).
 */
export const MIGRATIONS_SCHEMA = 'drizzle';
export const MIGRATIONS_TABLE = 'mealbook_migrations';

/** Brings the database up to the latest migration. Safe to run on every start. */
export async function runMigrations(url: string): Promise<void> {
  const pool = makePool(url);
  try {
    await assertMealBookDatabase(pool);
    await migrate(makeDb(pool), {
      migrationsFolder: MIGRATIONS_FOLDER,
      migrationsSchema: MIGRATIONS_SCHEMA,
      migrationsTable: MIGRATIONS_TABLE,
    });
  } finally {
    await pool.end();
  }
}

/**
 * Stops before touching a database that isn't MealBook's: one that already has tables but no
 * MealBook migration record. That happens when DATABASE_URL, or the port, points at another
 * project's PostgreSQL by mistake.
 */
async function assertMealBookDatabase(pool: pg.Pool): Promise<void> {
  const { rows } = await pool.query<{ db: string; ours: boolean; others: number }>(
    `select current_database() as db,
            to_regclass($1) is not null as ours,
            (select count(*)::int from pg_catalog.pg_tables
              where schemaname not in ('pg_catalog', 'information_schema', $2)) as others`,
    [`"${MIGRATIONS_SCHEMA}"."${MIGRATIONS_TABLE}"`, MIGRATIONS_SCHEMA],
  );
  const r = rows[0]!;
  if (!r.ours && r.others > 0) {
    throw new Error(
      `Refusing to set up MealBook in the database "${r.db}": it already has ${r.others} table(s) that aren't MealBook's.\n` +
        'Is DATABASE_URL (or MEALBOOK_PG_PORT) pointing at another project\'s PostgreSQL? MealBook changed nothing in it.',
    );
  }
}
