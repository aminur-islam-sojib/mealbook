import { createParamDecorator, type ExecutionContext } from '@nestjs/common';
import type { Request } from 'express';
import type { Role } from '../rules/model.js';

export interface UserCtx {
  id: string;
  name: string;
}

/** The signed-in user's row in the mess named by the `:id` route parameter. */
export interface MemberCtx {
  id: string;
  messId: string;
  role: Role;
  name: string;
}

export interface AppRequest extends Request {
  user?: UserCtx;
  sessionHash?: string;
  member?: MemberCtx;
}

export const CurrentUser = createParamDecorator((_: unknown, ctx: ExecutionContext): UserCtx => {
  const user = ctx.switchToHttp().getRequest<AppRequest>().user;
  if (!user) throw new Error('CurrentUser used without SessionGuard');
  return user;
});

export const CurrentMember = createParamDecorator((_: unknown, ctx: ExecutionContext): MemberCtx => {
  const member = ctx.switchToHttp().getRequest<AppRequest>().member;
  if (!member) throw new Error('CurrentMember used without MessMemberGuard');
  return member;
});
