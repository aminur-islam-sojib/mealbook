// npm run db:migrate: brings DATABASE_URL up to the latest migration (the server also does this when it starts).
import { Config } from '../src/config.js';
import { runMigrations } from '../src/db/migrate.js';

const config = Config.fromEnv(process.env);
await runMigrations(config.databaseUrl);
console.log('Migrations done.');
