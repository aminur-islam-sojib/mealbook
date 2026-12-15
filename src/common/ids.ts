import { randomBytes, randomUUID } from 'node:crypto';

export const newId = (): string => randomUUID();

/** Invite codes: no 0/O, 1/I or L, so they are easy to read out and type. */
export const CODE_ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';

export function newInviteCode(length = 8): string {
  // 256 is not a multiple of the alphabet size, so throw away bytes above the largest multiple.
  const limit = 256 - (256 % CODE_ALPHABET.length);
  let code = '';
  while (code.length < length) {
    for (const b of randomBytes(length * 2)) {
      if (b < limit && code.length < length) code += CODE_ALPHABET[b % CODE_ALPHABET.length];
    }
  }
  return code;
}
