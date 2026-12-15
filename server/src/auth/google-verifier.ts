import { Injectable } from '@nestjs/common';
import { OAuth2Client } from 'google-auth-library';
import { Config } from '../config.js';
import { AppError } from '../common/errors.js';

export interface GoogleIdentity {
  /** Google's stable account id. */
  sub: string;
  email: string | null;
  name: string;
  photoUrl: string | null;
}

/** Checks a Google ID token. Tests replace it with a fake. */
export abstract class GoogleVerifier {
  abstract verify(idToken: string): Promise<GoogleIdentity>;
}

@Injectable()
export class GoogleAuthVerifier extends GoogleVerifier {
  private readonly client = new OAuth2Client();

  constructor(private readonly config: Config) {
    super();
  }

  async verify(idToken: string): Promise<GoogleIdentity> {
    const audience = this.config.googleWebClientId;
    if (!audience) throw new AppError('UNAUTHORIZED', 'Google sign-in is not set up on this server.');
    try {
      // Checks the signature against Google's keys, the audience (our client ID), the issuer
      // and the expiry time.
      const ticket = await this.client.verifyIdToken({ idToken, audience });
      const p = ticket.getPayload();
      if (!p?.sub) throw new Error('no sub');
      return {
        sub: p.sub,
        email: p.email_verified === false ? null : (p.email ?? null),
        name: p.name ?? p.given_name ?? p.email?.split('@')[0] ?? 'MealBook user',
        photoUrl: p.picture ?? null,
      };
    } catch {
      throw new AppError('UNAUTHORIZED', 'The Google sign-in token is not valid.');
    }
  }
}

/**
 * Development sign-in: "dev:<sub>:<email>:<name>". Only when DEV_LOGIN is on, which the config
 * refuses in production. Lets the app and tests sign in before the OAuth clients exist.
 */
export function parseDevToken(idToken: string): GoogleIdentity | null {
  if (!idToken.startsWith('dev:')) return null;
  const [, sub, email, ...name] = idToken.split(':');
  if (!sub) return null;
  return { sub: `dev-${sub}`, email: email || null, name: name.join(':') || `Dev ${sub}`, photoUrl: null };
}
