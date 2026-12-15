import { type CanActivate, type ExecutionContext, Injectable, SetMetadata } from '@nestjs/common';
import { Reflector } from '@nestjs/core';
import { Clock } from '../common/clock.js';
import { AppError, forbidden } from '../common/errors.js';
import type { Db } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import type { AppRequest } from '../auth/request.js';
import { type Action, can } from '../rules/permissions.js';
import type { Role } from '../rules/model.js';
import { todayOf } from './days.js';
import { findUserMember } from './mess-data.js';

const CAN_KEY = 'mealbook:can';
/** The role must allow this action (permissions.ts). Use with MessMemberGuard. */
export const Can = (action: Action) => SetMetadata(CAN_KEY, action);

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (s: unknown): s is string => typeof s === 'string' && UUID.test(s);

/**
 * `:id` in the route → the signed-in user's current row in that mess → `req.member`.
 * Someone who isn't a member gets 404, the same as for a mess that doesn't exist, so mess ids
 * can't be probed. Then `@Can(...)` is checked against the member's role.
 */
@Injectable()
export class MessMemberGuard implements CanActivate {
  constructor(
    @InjectDb() private readonly db: Db,
    private readonly reflector: Reflector,
    private readonly clock: Clock,
  ) {}

  async canActivate(ctx: ExecutionContext): Promise<boolean> {
    const req = ctx.switchToHttp().getRequest<AppRequest>();
    const messId = req.params.id;
    if (!req.user) throw new Error('MessMemberGuard needs SessionGuard first');
    if (!isUuid(messId)) throw new AppError('NOT_FOUND', 'Mess not found.');
    const m = await findUserMember(this.db, messId, req.user.id, todayOf(this.clock.now()));
    if (!m) throw new AppError('NOT_FOUND', 'Mess not found.');
    req.member = { id: m.id, messId, role: m.role as Role, name: m.name };
    const action = this.reflector.getAllAndOverride<Action | undefined>(CAN_KEY, [ctx.getHandler(), ctx.getClass()]);
    if (action && !can(req.member.role, action)) throw forbidden();
    return true;
  }
}
