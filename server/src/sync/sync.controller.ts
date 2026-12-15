import { Controller, Get, Query, Res, UseGuards } from '@nestjs/common';
import type { Response } from 'express';
import { z } from 'zod';
import { CurrentMember, type MemberCtx } from '../auth/request.js';
import { SessionGuard } from '../auth/session.guard.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { Can, MessMemberGuard } from '../messes/mess-member.guard.js';
import { SYNC_PAGE_MAX, SYNC_WAIT_MAX, SyncService } from './sync.service.js';

const SyncQuery = z.object({
  since: z.coerce.number().int().min(0).default(0),
  limit: z.coerce.number().int().min(1).max(SYNC_PAGE_MAX).default(SYNC_PAGE_MAX),
  /** Seconds to wait for a change when there is nothing new (0 = answer at once). */
  wait: z.coerce.number().int().min(0).max(SYNC_WAIT_MAX).default(0),
});

@Controller('v1/messes/:id/sync')
export class SyncController {
  constructor(private readonly sync: SyncService) {}

  @Get()
  @UseGuards(SessionGuard, MessMemberGuard)
  @Can('VIEW')
  pull(
    @CurrentMember() me: MemberCtx,
    @Query(new ZodPipe(SyncQuery)) q: z.infer<typeof SyncQuery>,
    @Res({ passthrough: true }) res: Response,
  ) {
    // Stop waiting when the phone hangs up (closed app, lost network).
    const gone = new AbortController();
    res.on('close', () => gone.abort());
    return this.sync.pull(me.messId, q.since, q.limit, q.wait, gone.signal);
  }
}
