import 'reflect-metadata';
import { NestFactory } from '@nestjs/core';
import type { NestExpressApplication } from '@nestjs/platform-express';
import { AppModule } from './app.module.js';
import { setupApp } from './app.setup.js';
import { Config } from './config.js';
import { runMigrations } from './db/migrate.js';

const config = Config.fromEnv(process.env);
await runMigrations(config.databaseUrl);

const app = await NestFactory.create<NestExpressApplication>(AppModule, { bodyParser: false });
setupApp(app);
app.enableShutdownHooks();
// 0.0.0.0 so a phone on the same Wi-Fi can reach a laptop during development.
await app.listen(config.port, '0.0.0.0');
console.log(`MealBook server on port ${config.port}${config.devLogin ? ' (DEV_LOGIN on)' : ''}`);
