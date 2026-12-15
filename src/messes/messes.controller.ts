import { Body, Controller, Delete, HttpCode, Param, Post, Query, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { CurrentMember, CurrentUser, type MemberCtx, type UserCtx } from '../auth/request.js';
import { SessionGuard } from '../auth/session.guard.js';
import { RateLimit, RateLimitGuard } from '../common/rate-limit.guard.js';
import { Day, Id, MonthStartDay, Name, SharedSplitSchema } from '../common/schemas.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { Can, MessMemberGuard } from './mess-member.guard.js';
import { MessesService } from './messes.service.js';
import { PRESETS } from './presets.js';

const CreateMessBody = z.object({
  id: Id.optional(),
  name: Name,
  preset: z.enum(PRESETS).default('THREE_MEALS'),
  lang: z.enum(['en', 'bn']).default('en'),
  sharedSplit: SharedSplitSchema.default('EQUAL'),
  monthStartDay: MonthStartDay.default(1),
  memberName: Name.optional(),
});
const JoinBody = z.object({ code: z.string().min(4).max(20) });
const InviteBody = z.object({ claimMemberId: Id.nullish() }).default({});
const RoleBody = z.object({ role: z.enum(['MANAGER', 'MEMBER']) });
const OwnerBody = z.object({ memberId: Id });
const RemoveQuery = z.object({ lastDay: z.coerce.number().pipe(Day).optional() });
const MemberParam = new ZodPipe(Id);

@Controller('v1')
@UseGuards(SessionGuard)
export class MessesController {
  constructor(private readonly messes: MessesService) {}

  @Post('messes')
  create(@CurrentUser() user: UserCtx, @Body(new ZodPipe(CreateMessBody)) body: z.infer<typeof CreateMessBody>) {
    return this.messes.create(user, body);
  }

  @Post('join')
  @HttpCode(200)
  @RateLimit('auth')
  @UseGuards(RateLimitGuard)
  join(@CurrentUser() user: UserCtx, @Body(new ZodPipe(JoinBody)) body: z.infer<typeof JoinBody>) {
    return this.messes.join(user, body.code);
  }

  @Post('messes/:id/invites')
  @UseGuards(MessMemberGuard)
  @Can('INVITE')
  invite(@CurrentMember() me: MemberCtx, @Body(new ZodPipe(InviteBody)) body: z.infer<typeof InviteBody>) {
    return this.messes.createInvite(me, body.claimMemberId ?? null);
  }

  @Post('messes/:id/members/:m/role')
  @HttpCode(200)
  @UseGuards(MessMemberGuard)
  @Can('SET_ROLE')
  setRole(
    @CurrentMember() me: MemberCtx,
    @Param('m', MemberParam) memberId: string,
    @Body(new ZodPipe(RoleBody)) body: z.infer<typeof RoleBody>,
  ) {
    return this.messes.setMemberRole(me, memberId, body.role);
  }

  @Post('messes/:id/owner')
  @HttpCode(200)
  @UseGuards(MessMemberGuard)
  @Can('TRANSFER_OWNERSHIP')
  transfer(@CurrentMember() me: MemberCtx, @Body(new ZodPipe(OwnerBody)) body: z.infer<typeof OwnerBody>) {
    return this.messes.transferOwnership(me, body.memberId);
  }

  @Delete('messes/:id/members/:m')
  @UseGuards(MessMemberGuard)
  @Can('REMOVE_MEMBER')
  remove(
    @CurrentMember() me: MemberCtx,
    @Param('m', MemberParam) memberId: string,
    @Query(new ZodPipe(RemoveQuery)) query: z.infer<typeof RemoveQuery>,
  ) {
    return this.messes.removeMember(me, memberId, query.lastDay);
  }

  @Post('messes/:id/leave')
  @HttpCode(200)
  @UseGuards(MessMemberGuard)
  leave(@CurrentMember() me: MemberCtx) {
    return this.messes.leave(me);
  }
}
