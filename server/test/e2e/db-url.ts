import { DEV_PG_PORT, devDatabaseUrl } from '../../src/config.js';

// Where the e2e tests find PostgreSQL: docker-compose.dev.yml's (port 5434, or MEALBOOK_PG_PORT).
// Override with TEST_DATABASE_URL (the database named in it is dropped and made again).
export const TEST_DATABASE_URL =
  process.env.TEST_DATABASE_URL ?? devDatabaseUrl(Number(process.env.MEALBOOK_PG_PORT || DEV_PG_PORT), 'mealbook_test');

/**
 * The same server, but the always-present "postgres" database, to drop and create the test one.
 * Only a database named mealbook…test… is ever dropped, so a TEST_DATABASE_URL left over from
 * another project can't wipe that project's database.
 */
export function adminUrl(url: string): { admin: string; name: string } {
  const u = new URL(url);
  const name = decodeURIComponent(u.pathname.slice(1));
  if (!/^mealbook[a-z0-9_]*$/.test(name) || !name.includes('test')) {
    throw new Error(
      `Refusing to drop "${name}": the e2e tests only drop a database whose name starts with "mealbook" and contains "test".`,
    );
  }
  u.pathname = '/postgres';
  return { admin: u.toString(), name };
}
