import { Controller, Get, Query, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { CurrentMember, type MemberCtx } from '../auth/request.js';
import { SessionGuard } from '../auth/session.guard.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { Can, MessMemberGuard } from '../messes/mess-member.guard.js';
import { SYNC_PAGE_MAX, SyncService } from './sync.service.js';

const SyncQuery = z.object({
  since: z.coerce.number().int().min(0).default(0),
  limit: z.coerce.number().int().min(1).max(SYNC_PAGE_MAX).default(SYNC_PAGE_MAX),
});

@Controller('v1/messes/:id/sync')
export class SyncController {
  constructor(private readonly sync: SyncService) {}

  @Get()
  @UseGuards(SessionGuard, MessMemberGuard)
  @Can('VIEW')
  pull(@CurrentMember() me: MemberCtx, @Query(new ZodPipe(SyncQuery)) q: z.infer<typeof SyncQuery>) {
    return this.sync.pull(me.messId, q.since, q.limit);
  }
}
