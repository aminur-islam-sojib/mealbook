import { DHAKA_OFFSET_MS, dhakaDay } from '../rules/cutoff.js';
import { AppError } from '../common/errors.js';

export const DAY_MS = 86_400_000;
/** Ops may not name a day more than this far ahead. */
export const MAX_FUTURE_DAYS = 400;
/** A mess has at most this many members at a time (PLAN section 8). */
export const MESS_LIMIT = 50;
export const MAX_ACTIVE_MEAL_TYPES = 6;

export const todayOf = (now: number): number => dhakaDay(now);

/**
 * The last day whose cutoff for this meal type has passed at `now`.
 * cutoff(d) = (d + offset) × DAY + minute × 60 000 − 6 h ≤ now
 *   ⇔ d ≤ floor((now + 6 h − minute × 60 000) / DAY) − offset.
 */
export function lastDueDay(cutoffDayOffset: number, cutoffMinute: number, now: number): number {
  return Math.floor((now + DHAKA_OFFSET_MS - cutoffMinute * 60_000) / DAY_MS) - cutoffDayOffset;
}

/**
 * The first day, today or later, whose cutoff is still ahead. A new (or switched on) meal type
 * starts locking from here, so it never makes locked meals out of defaults for the past.
 */
export function firstOpenDay(cutoffDayOffset: number, cutoffMinute: number, now: number): number {
  return Math.max(todayOf(now), lastDueDay(cutoffDayOffset, cutoffMinute, now) + 1);
}

export interface PeriodRow {
  startDay: number;
  endDay: number;
  status: string;
}

/**
 * Refuses a day before the mess's first month, too far in the future, or inside a closed month.
 * Days after the open month are fine: they belong to a month that starts later.
 */
export function checkDay(periods: readonly PeriodRow[], day: number, today: number): void {
  const first = Math.min(...periods.map((p) => p.startDay));
  if (!Number.isFinite(first) || day < first) {
    throw new AppError('OUT_OF_RANGE', 'That day is before this mess started.');
  }
  if (day > today + MAX_FUTURE_DAYS) throw new AppError('OUT_OF_RANGE', 'That day is too far ahead.');
  if (periods.some((p) => p.status === 'CLOSED' && p.startDay <= day && day <= p.endDay)) {
    throw new AppError('MONTH_CLOSED', 'That month is closed.');
  }
}

/** Is the member in the mess on `day`? */
export function isPresent(m: { joinedDay: number; leftDay: number | null }, day: number): boolean {
  return m.joinedDay <= day && (m.leftDay === null || day <= m.leftDay);
}

/** Current = has not left, or leaves today or later. */
export function isCurrent(m: { leftDay: number | null }, today: number): boolean {
  return m.leftDay === null || m.leftDay >= today;
}
