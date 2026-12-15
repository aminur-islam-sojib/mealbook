import { cutoffMillis, dhakaDay, dhakaMinute, isLocked } from '../src/rules/cutoff.js';
import { epochDay, isoDate, parseIsoDate, periodFor, weekdayFromSaturday, ymd } from '../src/rules/dates.js';
import { mealMath } from '../src/rules/meal-math.js';
import type { MonthIn, MonthResult, Role } from '../src/rules/model.js';
import { ACTIONS, can, type Action } from '../src/rules/permissions.js';
import { split } from '../src/rules/split.js';
import { isValid, type Rule } from '../src/rules/validate.js';
import { fixture, fixtureFiles } from './fixtures.js';

interface HisabCase {
  name: string;
  input: MonthIn;
  expected: MonthResult;
}

describe('hisab fixtures', () => {
  for (const file of fixtureFiles('hisab')) {
    const c = fixture<HisabCase>(file);
    it(c.name, () => expect(mealMath(c.input)).toEqual(c.expected));
  }
});

describe('random fixtures', () => {
  const { cases } = fixture<{ cases: HisabCase[] }>('random/random-200.json');
  it('has 200 cases', () => expect(cases).toHaveLength(200));
  it.each(cases.map((c) => [c.name, c] as const))('%s', (_, c) => {
    expect(mealMath(c.input)).toEqual(c.expected);
  });
});

describe('split', () => {
  it('gives the extra paisa to the biggest remainder, ties by order', () => {
    expect(split(1_000_000, [1, 1, 1])).toEqual([333_334, 333_333, 333_333]);
    expect(split(1001, [100, 150, 250])).toEqual([200, 300, 501]);
    expect(split(2, [1, 1, 1])).toEqual([1, 1, 0]);
    expect(split(0, [0, 0])).toEqual([0, 0]);
  });
  it('refuses to split money over nothing', () => {
    expect(() => split(5, [0, 0])).toThrow();
    expect(() => split(-1, [1])).toThrow();
  });
  it('handles big numbers exactly', () => {
    const total = 9_000_000_000_000;
    const parts = split(total, [1_000_003, 999_999, 7]);
    expect(parts.reduce((a, b) => a + b, 0)).toBe(total);
  });
});

describe('meal math errors', () => {
  const base: MonthIn = {
    period: { startDay: 20788, endDay: 20818 },
    sharedSplit: 'EQUAL',
    members: [{ id: 'm1', name: 'Rahim', joinedDay: 20788, leftDay: null }],
    meals: [],
    costs: [],
    deposits: [],
    carryIn: {},
  };
  it('needs a member', () => expect(() => mealMath({ ...base, members: [] })).toThrow());
  it('rejects unknown members', () => {
    expect(() =>
      mealMath({ ...base, deposits: [{ id: 'd', memberId: 'x', day: 20788, amount: 5, status: 'APPROVED' }] }),
    ).toThrow(/unknown member/);
    expect(() => mealMath({ ...base, carryIn: { x: 5 } })).toThrow(/unknown member/);
  });
});

describe('permissions', () => {
  const table = fixture<{ roles: Role[]; actions: Record<string, Role[]> }>('permissions.json');
  it('knows exactly the actions in the table', () => {
    expect([...ACTIONS].sort()).toEqual(Object.keys(table.actions).sort());
  });
  for (const [action, allowed] of Object.entries(table.actions)) {
    for (const role of table.roles) {
      it(`${role} ${allowed.includes(role) ? 'may' : 'may not'} ${action}`, () => {
        expect(can(role, action as Action)).toBe(allowed.includes(role));
      });
    }
  }
});

describe('cutoffs', () => {
  const f = fixture<{
    cutoffs: { name: string; day: number; cutoffDayOffset: number; cutoffMinute: number; cutoffMillis: number }[];
    locked: { cutoffMillis: number; nowMillis: number; locked: boolean }[];
    dhakaDay: { nowMillis: number; day: number }[];
    dhakaMinute: { nowMillis: number; minute: number }[];
  }>('cutoffs.json');
  it.each(f.cutoffs.map((c) => [c.name, c] as const))('%s', (_, c) => {
    expect(cutoffMillis(c.day, c.cutoffDayOffset, c.cutoffMinute)).toBe(c.cutoffMillis);
  });
  it('locks at the cutoff moment', () => {
    for (const c of f.locked) expect(isLocked(c.cutoffMillis, c.nowMillis)).toBe(c.locked);
  });
  it('finds the Dhaka day and minute', () => {
    for (const c of f.dhakaDay) expect(dhakaDay(c.nowMillis)).toBe(c.day);
    for (const c of f.dhakaMinute) expect(dhakaMinute(c.nowMillis)).toBe(c.minute);
  });
});

describe('dates', () => {
  const f = fixture<{
    epochDays: { date: string; epochDay: number }[];
    periods: { day: number; monthStartDay: number; startDay: number; endDay: number }[];
  }>('dates.json');
  it('converts dates and epoch days both ways', () => {
    for (const c of f.epochDays) {
      expect(parseIsoDate(c.date)).toBe(c.epochDay);
      expect(isoDate(c.epochDay)).toBe(c.date);
    }
  });
  it('round-trips every day from 1900 to 2200', () => {
    for (let d = epochDay(1900, 1, 1); d <= epochDay(2200, 12, 31); d++) {
      const { year, month, day } = ymd(d);
      expect(epochDay(year, month, day)).toBe(d);
    }
  });
  it('finds billing months', () => {
    for (const c of f.periods) {
      expect(periodFor(c.day, c.monthStartDay)).toEqual({ startDay: c.startDay, endDay: c.endDay });
    }
    expect(() => periodFor(20801, 29)).toThrow();
  });
  it('counts weekdays from Saturday', () => {
    expect(weekdayFromSaturday(parseIsoDate('2026-12-12'))).toBe(0); // a Saturday
    expect(weekdayFromSaturday(parseIsoDate('2026-12-01'))).toBe(3); // a Tuesday
    expect(weekdayFromSaturday(-1)).toBe(4); // 1969-12-31, a Wednesday
  });
  it('rejects impossible dates', () => {
    expect(() => parseIsoDate('2027-02-29')).toThrow();
    expect(() => parseIsoDate('2026-13-01')).toThrow();
  });
});

describe('validation', () => {
  const { cases } = fixture<{ cases: { rule: Rule; value: unknown; ok: boolean }[] }>('validate.json');
  it.each(cases.map((c) => [c.rule, String(c.value).slice(0, 12), c] as const))('%s %s', (_, __, c) => {
    expect(isValid(c.rule, c.value)).toBe(c.ok);
  });
});
