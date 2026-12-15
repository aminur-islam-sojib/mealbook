import { Body, Controller, HttpCode, Post, UseGuards } from '@nestjs/common';
import { CurrentMember, CurrentUser, type MemberCtx, type UserCtx } from '../auth/request.js';
import { SessionGuard } from '../auth/session.guard.js';
import { RateLimit, RateLimitGuard } from '../common/rate-limit.guard.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { MessMemberGuard } from '../messes/mess-member.guard.js';
import { ApplyOpService } from './apply-op.service.js';
import { OpsBody } from './op-schemas.js';

@Controller('v1/messes/:id/ops')
export class OpsController {
  constructor(private readonly ops: ApplyOpService) {}

  /** Every member may send ops; each op is checked against the sender's role on its own. */
  @Post()
  @HttpCode(200)
  @RateLimit('ops')
  @UseGuards(SessionGuard, MessMemberGuard, RateLimitGuard)
  apply(@CurrentUser() user: UserCtx, @CurrentMember() me: MemberCtx, @Body(new ZodPipe(OpsBody)) body: OpsBody) {
    return this.ops.applyAll(user, me.messId, body.ops);
  }
}
