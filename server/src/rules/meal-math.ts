import type { MemberIn, MonthIn, MonthResult, Warning } from './model.js';
import { split } from './split.js';

/**
 * The month's hisab (PRD section 6). Must give exactly what MealMath.kt gives.
 *
 * Only locked meals and APPROVED costs and deposits inside the period count.
 * balance = carryIn + credits - mealCost - sharedCost - personalCost, and the balances
 * always add up to cashInHand.
 */
export function mealMath(input: MonthIn): MonthResult {
  const { startDay: s, endDay: e } = input.period;
  if (e < s) throw new RangeError('period ends before it starts');
  if (input.members.length === 0) throw new RangeError('a month needs at least one member');

  const members = [...input.members].sort((a, b) => (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
  const index = new Map<string, number>();
  members.forEach((m, i) => {
    if (index.has(m.id)) throw new RangeError(`duplicate member ${m.id}`);
    index.set(m.id, i);
  });
  const at = (id: string): number => {
    const i = index.get(id);
    if (i === undefined) throw new RangeError(`unknown member ${id}`);
    return i;
  };
  const n = members.length;
  const inPeriod = (day: number) => day >= s && day <= e;
  const active = (m: MemberIn) => m.joinedDay <= e && (m.leftDay === null || m.leftDay >= s);
  const daysPresent = (m: MemberIn) =>
    Math.max(0, Math.min(e, m.leftDay ?? e) - Math.max(s, m.joinedDay) + 1);

  const units = new Array<number>(n).fill(0);
  for (const meal of input.meals) {
    const i = at(meal.memberId);
    if (meal.locked && inPeriod(meal.day)) units[i]! += (meal.qty + meal.guestQty) * meal.weight;
  }

  const costs = input.costs.filter((c) => c.status === 'APPROVED' && inPeriod(c.day));
  const deposits = input.deposits.filter((d) => d.status === 'APPROVED' && inPeriod(d.day));
  let bazar = 0;
  let shared = 0;
  for (const c of costs) {
    if (c.kind === 'BAZAR') bazar += c.amount;
    else if (c.kind === 'SHARED') shared += c.amount;
  }
  const totalUnits = units.reduce((a, b) => a + b, 0);
  const warnings: Warning[] = [];

  let mealCost: number[];
  if (bazar === 0) {
    mealCost = new Array<number>(n).fill(0);
  } else if (totalUnits === 0) {
    warnings.push('BAZAR_WITHOUT_MEALS');
    let w = members.map((m) => (active(m) ? 1 : 0));
    if (w.every((x) => x === 0)) w = members.map(() => 1);
    mealCost = split(bazar, w);
  } else {
    mealCost = split(bazar, units);
  }

  let sharedCost: number[];
  if (shared === 0) {
    sharedCost = new Array<number>(n).fill(0);
  } else {
    let w = members.map((m) =>
      active(m) ? (input.sharedSplit === 'EQUAL' ? 1 : daysPresent(m)) : 0,
    );
    if (w.every((x) => x === 0)) {
      warnings.push('SHARED_WITHOUT_MEMBERS');
      w = members.map(() => 1);
    }
    sharedCost = split(shared, w);
  }

  const personal = new Array<number>(n).fill(0);
  const credits = new Array<number>(n).fill(0);
  let paidFromFund = 0;
  for (const c of costs) {
    if (c.kind === 'PERSONAL') {
      if (c.chargedTo === null) throw new RangeError(`personal cost ${c.id} has no member`);
      personal[at(c.chargedTo)]! += c.amount;
    }
    if (c.paidBy === null) paidFromFund += c.amount;
    else credits[at(c.paidBy)]! += c.amount;
  }
  let depositTotal = 0;
  for (const d of deposits) {
    credits[at(d.memberId)]! += d.amount;
    depositTotal += d.amount;
  }

  let carryTotal = 0;
  for (const [id, amount] of Object.entries(input.carryIn)) {
    at(id);
    carryTotal += amount;
  }

  const lines = members.map((m, i) => {
    const carryIn = input.carryIn[m.id] ?? 0;
    return {
      memberId: m.id,
      mealUnits: units[i]!,
      mealCost: mealCost[i]!,
      sharedCost: sharedCost[i]!,
      personalCost: personal[i]!,
      credits: credits[i]!,
      carryIn,
      balance: carryIn + credits[i]! - mealCost[i]! - sharedCost[i]! - personal[i]!,
    };
  });

  return {
    totalBazar: bazar,
    totalUnits,
    totalShared: shared,
    cashInHand: carryTotal + depositTotal - paidFromFund,
    mealRatePaisa: totalUnits === 0 ? null : mealRate(bazar, totalUnits),
    warnings: warnings.sort(),
    lines,
  };
}

/** Paisa per full meal: bazar * 100 / units, rounded half up. */
export function mealRate(bazar: number, units: number): number {
  const u = BigInt(units);
  return Number((BigInt(bazar) * 200n + u) / (2n * u));
}
