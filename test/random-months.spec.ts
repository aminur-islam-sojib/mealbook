import { mealMath } from '../src/rules/meal-math.js';
import { split } from '../src/rules/split.js';
import { randomMonth, Rng } from '../scripts/random-month.js';

const sum = (xs: number[]) => xs.reduce((a, b) => a + b, 0);

describe('10,000 random months', () => {
  it('always balance', () => {
    const r = new Rng(7);
    for (let i = 0; i < 10_000; i++) {
      const input = randomMonth(r);
      const out = mealMath(input);
      const lines = out.lines;

      // One line per member, sorted by id.
      expect(lines.map((l) => l.memberId)).toEqual(input.members.map((m) => m.id).sort());
      // Every paisa of bazar and shared cost lands on someone.
      expect(sum(lines.map((l) => l.mealCost))).toBe(out.totalBazar);
      expect(sum(lines.map((l) => l.sharedCost))).toBe(out.totalShared);
      // The balances add up to the cash the manager should hold.
      expect(sum(lines.map((l) => l.balance))).toBe(out.cashInHand);
      for (const l of lines) {
        expect(l.balance).toBe(l.carryIn + l.credits - l.mealCost - l.sharedCost - l.personalCost);
        // Meal cost is the exact share, rounded to a neighbouring paisa.
        if (out.totalUnits > 0) {
          const exact = (out.totalBazar * l.mealUnits) / out.totalUnits;
          expect(Math.abs(l.mealCost - exact)).toBeLessThan(1);
        }
      }
      expect(out.warnings.includes('BAZAR_WITHOUT_MEALS')).toBe(out.totalUnits === 0 && out.totalBazar > 0);
    }
  });
});

describe('random splits', () => {
  it('add up and stay within a paisa of the exact share', () => {
    const r = new Rng(11);
    for (let i = 0; i < 10_000; i++) {
      const weights = Array.from({ length: r.int(1, 12) }, () => r.int(0, 5_000));
      if (sum(weights) === 0) weights[0] = 1;
      const total = r.int(0, 50_000_000);
      const parts = split(total, weights);
      expect(sum(parts)).toBe(total);
      const W = sum(weights);
      parts.forEach((p, k) => {
        const exact = (total * weights[k]!) / W;
        expect(p >= Math.floor(exact) && p <= Math.ceil(exact)).toBe(true);
      });
    }
  });
});
