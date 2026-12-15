import { type CanActivate, type ExecutionContext, Injectable } from '@nestjs/common';
import { AuthService } from './auth.service.js';
import type { AppRequest } from './request.js';

/** `Authorization: Bearer <token>` → `req.user`. Otherwise 401. */
@Injectable()
export class SessionGuard implements CanActivate {
  constructor(private readonly auth: AuthService) {}

  async canActivate(ctx: ExecutionContext): Promise<boolean> {
    const req = ctx.switchToHttp().getRequest<AppRequest>();
    const header = req.headers.authorization ?? '';
    const match = /^Bearer ([A-Za-z0-9_-]{20,100})$/.exec(header);
    if (!match?.[1]) throw AuthService.unauthorized();
    const found = await this.auth.authenticate(match[1]);
    if (!found) throw AuthService.unauthorized();
    req.user = found.user;
    req.sessionHash = found.hash;
    return true;
  }
}
