import pg from 'pg';
import { runMigrations } from '../../src/db/migrate.js';
import { TEST_DATABASE_URL, adminUrl } from './db-url.js';

// runMigrations must never write into a database that belongs to something else.
const { admin, name } = adminUrl(TEST_DATABASE_URL);
const other = `${name}_other`;

function urlFor(database: string): string {
  const u = new URL(TEST_DATABASE_URL);
  u.pathname = `/${database}`;
  return u.toString();
}

async function onAdmin(fn: (c: pg.Client) => Promise<void>): Promise<void> {
  const c = new pg.Client({ connectionString: admin });
  await c.connect();
  try {
    await fn(c);
  } finally {
    await c.end();
  }
}

async function tablesIn(url: string): Promise<string[]> {
  const c = new pg.Client({ connectionString: url });
  await c.connect();
  try {
    const { rows } = await c.query<{ t: string }>(
      `select schemaname || '.' || tablename as t from pg_tables
        where schemaname not in ('pg_catalog', 'information_schema') order by 1`,
    );
    return rows.map((r) => r.t);
  } finally {
    await c.end();
  }
}

beforeEach(() => onAdmin(async (c) => {
  await c.query(`drop database if exists ${other} with (force)`);
  await c.query(`create database ${other}`);
}));
afterAll(() => onAdmin(async (c) => {
  await c.query(`drop database if exists ${other} with (force)`);
}));

describe('runMigrations', () => {
  it("refuses another project's database and changes nothing in it", async () => {
    const url = urlFor(other);
    const c = new pg.Client({ connectionString: url });
    await c.connect();
    await c.query('create table orders (id int primary key)');
    // The other project uses drizzle too, with drizzle's default migrations table.
    await c.query('create schema drizzle');
    await c.query('create table drizzle.__drizzle_migrations (id serial primary key, hash text not null, created_at bigint)');
    await c.end();

    await expect(runMigrations(url)).rejects.toThrow(/Refusing to set up MealBook in the database ".*_other": it already has 1 table/);
    expect(await tablesIn(url)).toEqual(['drizzle.__drizzle_migrations', 'public.orders']);
  });

  it('sets up an empty database, and is safe to run again', async () => {
    const url = urlFor(other);
    await runMigrations(url);
    const tables = await tablesIn(url);
    expect(tables).toContain('drizzle.mealbook_migrations');
    expect(tables).toContain('public.messes');
    expect(tables).not.toContain('drizzle.__drizzle_migrations');
    await runMigrations(url);
    expect(await tablesIn(url)).toEqual(tables);
  });
});
