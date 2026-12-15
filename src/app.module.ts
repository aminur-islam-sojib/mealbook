import { Module } from '@nestjs/common';
import { Clock } from './common/clock.js';
import { HealthController } from './health/health.controller.js';

@Module({
  controllers: [HealthController],
  providers: [Clock],
})
export class AppModule {}
