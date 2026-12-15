import { createHash, randomBytes } from 'node:crypto';

/** 32 random bytes, base64url: what the phone keeps. */
export const newSessionToken = (): string => randomBytes(32).toString('base64url');

/** What the database keeps instead of the token. */
export const hashToken = (token: string): string => createHash('sha256').update(token).digest('hex');
