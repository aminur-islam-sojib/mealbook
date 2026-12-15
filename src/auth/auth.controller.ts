import { Body, Controller, HttpCode, Post, Req, UseGuards } from '@nestjs/common';
import { z } from 'zod';
import { RateLimit, RateLimitGuard } from '../common/rate-limit.guard.js';
import { ZodPipe } from '../common/zod.pipe.js';
import { AuthService } from './auth.service.js';
import type { AppRequest } from './request.js';
import { SessionGuard } from './session.guard.js';

const SignInBody = z.object({
  idToken: z.string().min(10).max(4096),
  device: z.string().max(80).optional(),
});

@Controller('v1/auth')
export class AuthController {
  constructor(private readonly auth: AuthService) {}

  @Post('google')
  @HttpCode(200)
  @RateLimit('auth')
  @UseGuards(RateLimitGuard)
  signIn(@Body(new ZodPipe(SignInBody)) body: z.infer<typeof SignInBody>) {
    return this.auth.signIn(body.idToken, body.device ?? null);
  }

  @Post('logout')
  @HttpCode(200)
  @UseGuards(SessionGuard)
  async logout(@Req() req: AppRequest) {
    await this.auth.logout(req.sessionHash!);
    return { ok: true };
  }
}
