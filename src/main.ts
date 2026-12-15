import 'reflect-metadata';
import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module.js';

const app = await NestFactory.create(AppModule);
app.enableShutdownHooks();
const port = Number(process.env.PORT ?? 3000);
// 0.0.0.0 so a phone on the same Wi-Fi can reach a laptop during development.
await app.listen(port, '0.0.0.0');
console.log(`MealBook server on port ${port}`);
