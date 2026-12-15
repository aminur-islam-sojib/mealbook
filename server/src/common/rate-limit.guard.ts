import { type CanActivate, type ExecutionContext, Injectable, SetMetadata } from '@nestjs/common';
import { Reflector } from '@nestjs/core';
import { Config } from '../config.js';
import type { AppRequest } from '../auth/request.js';
import { Clock } from './clock.js';
import { AppError } from './errors.js';

export type RateBucket = 'auth' | 'ops';
const KEY = 'mealbook:rateLimit';

/**
 * `@RateLimit('auth')`: 10 requests a minute per IP address (sign-in, join).
 * `@RateLimit('ops')`: 120 requests a minute per signed-in user (put it after SessionGuard).
 * Counted in memory per one-minute window: enough for one server process.
 */
export const RateLimit = (bucket: RateBucket) => SetMetadata(KEY, bucket);

const WINDOW_MS = 60_000;

@Injectable()
export class RateLimitGuard implements CanActivate {
  private readonly windows = new Map<string, { start: number; count: number }>();

  constructor(
    private readonly reflector: Reflector,
    private readonly config: Config,
    private readonly clock: Clock,
  ) {}

  canActivate(ctx: ExecutionContext): boolean {
    const bucket = this.reflector.getAllAndOverride<RateBucket | undefined>(KEY, [ctx.getHandler(), ctx.getClass()]);
    if (!bucket) return true;
    const req = ctx.switchToHttp().getRequest<AppRequest>();
    const who = bucket === 'ops' ? (req.user?.id ?? req.ip) : req.ip;
    const key = `${bucket}:${who ?? '?'}`;
    const now = this.clock.now();
    if (this.windows.size > 50_000) this.forgetOld(now);
    let w = this.windows.get(key);
    if (!w || now - w.start >= WINDOW_MS) {
      w = { start: now, count: 0 };
      this.windows.set(key, w);
    }
    w.count++;
    if (w.count > this.config.rateLimits[bucket]) {
      throw new AppError('RATE_LIMITED', 'Too many requests. Try again in a minute.');
    }
    return true;
  }

  private forgetOld(now: number): void {
    for (const [k, w] of this.windows) if (now - w.start >= WINDOW_MS) this.windows.delete(k);
  }
}
