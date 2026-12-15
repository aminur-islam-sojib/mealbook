import { Body, Controller, Delete, Get, Patch, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { CurrentUser, type UserCtx } from '../auth/request.js';
import { SessionGuard } from '../auth/session.guard.js';
import { Name } from '../common/schemas.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { MeService } from './me.service.js';

const RenameBody = z.object({ name: Name });

@Controller('v1/me')
@UseGuards(SessionGuard)
export class MeController {
  constructor(private readonly me: MeService) {}

  @Get()
  get(@CurrentUser() user: UserCtx) {
    return this.me.me(user.id);
  }

  @Patch()
  rename(@CurrentUser() user: UserCtx, @Body(new ZodPipe(RenameBody)) body: z.infer<typeof RenameBody>) {
    return this.me.rename(user.id, body.name);
  }

  @Delete()
  async remove(@CurrentUser() user: UserCtx) {
    await this.me.deleteAccount(user.id);
    return { ok: true };
  }
}
