import { CODE_ALPHABET, newInviteCode } from '../src/common/ids.js';
import { hashToken, newSessionToken } from '../src/auth/tokens.js';
import { parseDevToken } from '../src/auth/google-verifier.js';
import { firstOpenDay, lastDueDay } from '../src/messes/days.js';
import { cutoffMillis, isLocked } from '../src/rules/cutoff.js';

describe('ids and tokens', () => {
  it('invite codes are 8 characters without look-alikes', () => {
    const seen = new Set<string>();
    for (let i = 0; i < 2000; i++) {
      const c = newInviteCode();
      expect(c).toMatch(/^[2-9A-HJKMNP-Z]{8}$/);
      seen.add(c);
    }
    expect(seen.size).toBe(2000);
    expect(CODE_ALPHABET).not.toMatch(/[01OIL]/);
  });

  it('session tokens are 32 random bytes; only the hash is kept', () => {
    const t = newSessionToken();
    expect(t).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(hashToken(t)).toMatch(/^[0-9a-f]{64}$/);
    expect(hashToken(t)).toBe(hashToken(t));
    expect(newSessionToken()).not.toBe(t);
  });

  it('reads development sign-in tokens', () => {
    expect(parseDevToken('dev:rahim:rahim@example.com:Rahim Uddin')).toEqual({
      sub: 'dev-rahim',
      email: 'rahim@example.com',
      name: 'Rahim Uddin',
      photoUrl: null,
    });
    expect(parseDevToken('eyJhbGciOi...')).toBeNull();
    expect(parseDevToken('dev:')).toBeNull();
  });
});

describe('lock days', () => {
  // lastDueDay must agree with cutoffMillis/isLocked for every minute around the cutoffs.
  it('lastDueDay is the last day whose cutoff has passed', () => {
    const start = Date.UTC(2027, 0, 8, 0, 0);
    for (const [offset, minute] of [
      [0, 540],
      [0, 960],
      [-1, 1320],
      [0, 0],
      [-1, 0],
      [0, 1439],
    ] as const) {
      for (let now = start; now < start + 3 * 86_400_000; now += 7 * 60_000) {
        const due = lastDueDay(offset, minute, now);
        expect(isLocked(cutoffMillis(due, offset, minute), now)).toBe(true);
        expect(isLocked(cutoffMillis(due + 1, offset, minute), now)).toBe(false);
        const open = firstOpenDay(offset, minute, now);
        expect(isLocked(cutoffMillis(open, offset, minute), now)).toBe(false);
      }
    }
  });
});
