import pg from 'pg';
import { runMigrations } from '../../src/db/migrate.js';
import { TEST_DATABASE_URL, adminUrl } from './db-url.js';

/** Makes a fresh test database and runs every migration on it, once per test run. */
export default async function setup(): Promise<void> {
  const { admin, name } = adminUrl(TEST_DATABASE_URL);
  const client = new pg.Client({ connectionString: admin });
  try {
    await client.connect();
  } catch (e) {
    throw new Error(
      `Can't reach PostgreSQL for the e2e tests (${admin}).\n` +
        'Start it with: docker compose -f docker-compose.dev.yml up -d\n' +
        `(${e instanceof Error ? e.message : String(e)})`,
    );
  }
  try {
    await client.query(`drop database if exists ${name} with (force)`);
    await client.query(`create database ${name}`);
  } finally {
    await client.end();
  }
  await runMigrations(TEST_DATABASE_URL);
}
