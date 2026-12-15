// Seeded random months, used by the random fixtures and the 10,000-month invariant test.
// RandomMonth.kt makes its own random months; only the generated JSON is shared.
import type { CostIn, DepositIn, EntryStatus, MealIn, MemberIn, MonthIn } from '../src/rules/model.js';

/** mulberry32: a tiny seeded random number generator. Returns a function giving [0, 1). */
export function mulberry32(seed: number): () => number {
  let a = seed | 0;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export class Rng {
  private readonly next: () => number;
  constructor(seed: number) {
    this.next = mulberry32(seed);
  }
  /** Whole number from lo to hi, both included. */
  int(lo: number, hi: number): number {
    return lo + Math.floor(this.next() * (hi - lo + 1));
  }
  chance(p: number): boolean {
    return this.next() < p;
  }
  pick<T>(items: readonly T[]): T {
    return items[this.int(0, items.length - 1)]!;
  }
}

const status = (r: Rng): EntryStatus => (r.chance(0.8) ? 'APPROVED' : r.chance(0.5) ? 'PENDING' : 'REJECTED');

export function randomMonth(r: Rng): MonthIn {
  const startDay = r.int(20_000, 21_500);
  const endDay = startDay + r.int(27, 30);

  const ids = new Set<string>();
  const memberCount = r.int(1, 7);
  while (ids.size < memberCount) ids.add(`m${r.int(1, 40)}`);
  const members: MemberIn[] = [...ids].map((id) => {
    const joinedDay = r.chance(0.7)
      ? startDay - r.int(1, 200)
      : r.chance(0.9)
        ? r.int(startDay, endDay)
        : endDay + r.int(1, 20);
    const leftDay = r.chance(0.8) ? null : Math.max(joinedDay, r.int(startDay - 10, endDay + 10));
    return { id, name: `Member ${id}`, joinedDay, leftDay };
  });
  const someone = () => r.pick(members).id;

  const meals: MealIn[] = [];
  const mealCount = r.chance(0.1) ? 0 : r.int(1, 60);
  for (let i = 0; i < mealCount; i++) {
    meals.push({
      memberId: someone(),
      day: r.int(startDay - 2, endDay + 2),
      qty: r.pick([0, 1, 1, 1, 1, 2, 3]),
      guestQty: r.chance(0.85) ? 0 : r.int(1, 3),
      weight: r.pick([50, 100, 100, 100, 125, 150]),
      locked: r.chance(0.9),
    });
  }

  const costs: CostIn[] = [];
  const costCount = r.int(0, 8);
  for (let i = 0; i < costCount; i++) {
    const kind = r.chance(0.5) ? 'BAZAR' : r.chance(0.6) ? 'SHARED' : 'PERSONAL';
    costs.push({
      id: `c${i + 1}`,
      day: r.int(startDay - 3, endDay + 3),
      kind,
      amount: r.chance(0.9) ? r.int(1, 500_000) : r.int(1, 5_000_000),
      paidBy: r.chance(0.7) ? null : someone(),
      chargedTo: kind === 'PERSONAL' ? someone() : null,
      status: status(r),
    });
  }

  const deposits: DepositIn[] = [];
  const depositCount = r.int(0, 8);
  for (let i = 0; i < depositCount; i++) {
    const amount = r.int(1, 1_000_000);
    deposits.push({
      id: `d${i + 1}`,
      memberId: someone(),
      day: r.int(startDay - 3, endDay + 3),
      amount: r.chance(0.1) ? -amount : amount,
      status: status(r),
    });
  }

  const carryIn: Record<string, number> = {};
  for (const m of members) if (r.chance(0.4)) carryIn[m.id] = r.int(-200_000, 200_000);

  return {
    period: { startDay, endDay },
    sharedSplit: r.chance(0.5) ? 'EQUAL' : 'BY_DAYS',
    members,
    meals,
    costs,
    deposits,
    carryIn,
  };
}
