import { defineConfig } from 'drizzle-kit';

// Without DATABASE_URL: docker-compose.dev.yml's database (port 5434, or MEALBOOK_PG_PORT).
const devUrl = `postgres://mealbook@localhost:${process.env.MEALBOOK_PG_PORT || 5434}/mealbook`;

// `npm run db:generate` writes a new SQL migration into drizzle/ after a schema change.
export default defineConfig({
  dialect: 'postgresql',
  schema: './src/db/schema.ts',
  out: './drizzle',
  casing: 'snake_case',
  dbCredentials: { url: process.env.DATABASE_URL ?? devUrl },
  // The same record of applied migrations as src/db/migrate.ts.
  migrations: { schema: 'drizzle', table: 'mealbook_migrations' },
});
