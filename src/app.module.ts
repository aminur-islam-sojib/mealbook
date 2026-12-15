import { Module } from '@nestjs/common';
import { APP_FILTER } from '@nestjs/core';
import { ScheduleModule } from '@nestjs/schedule';
import { CoreModule } from './core.module.js';
import { ErrorFilter } from './common/errors.js';
import { RateLimitGuard } from './common/rate-limit.guard.js';
import { DbModule } from './db/db.module.js';
import { HealthController } from './health/health.controller.js';
import { AuthController } from './auth/auth.controller.js';
import { AuthService } from './auth/auth.service.js';
import { GoogleAuthVerifier, GoogleVerifier } from './auth/google-verifier.js';
import { SessionGuard } from './auth/session.guard.js';
import { MeController } from './me/me.controller.js';
import { MeService } from './me/me.service.js';
import { MessMemberGuard } from './messes/mess-member.guard.js';
import { MessesController } from './messes/messes.controller.js';
import { MessesService } from './messes/messes.service.js';
import { ApplyOpService } from './ops/apply-op.service.js';
import { OpsController } from './ops/ops.controller.js';
import { SyncController } from './sync/sync.controller.js';
import { SyncService } from './sync/sync.service.js';
import { MealLockJob } from './jobs/meal-lock.job.js';
import { CleanupJob } from './jobs/cleanup.job.js';

@Module({
  imports: [CoreModule, DbModule, ScheduleModule.forRoot()],
  controllers: [HealthController, AuthController, MeController, MessesController, OpsController, SyncController],
  providers: [
    { provide: GoogleVerifier, useClass: GoogleAuthVerifier },
    { provide: APP_FILTER, useClass: ErrorFilter },
    AuthService,
    SessionGuard,
    MessMemberGuard,
    RateLimitGuard,
    MessesService,
    MeService,
    ApplyOpService,
    SyncService,
    MealLockJob,
    CleanupJob,
  ],
})
export class AppModule {}
