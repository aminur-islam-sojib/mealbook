// Where the e2e tests find PostgreSQL. The default matches docker-compose.dev.yml.
// Override with TEST_DATABASE_URL (the database named in it is dropped and made again).
export const TEST_DATABASE_URL = process.env.TEST_DATABASE_URL ?? 'postgres://mealbook@localhost:5433/mealbook_test';

/** The same server, but the always-present "postgres" database, to drop and create the test one. */
export function adminUrl(url: string): { admin: string; name: string } {
  const u = new URL(url);
  const name = decodeURIComponent(u.pathname.slice(1));
  if (!/^[a-z0-9_]+$/.test(name) || !name.includes('test')) {
    throw new Error(`Refusing to drop "${name}": the test database name must contain "test".`);
  }
  u.pathname = '/postgres';
  return { admin: u.toString(), name };
}
