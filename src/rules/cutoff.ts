// Meal cutoffs in Dhaka time. Asia/Dhaka is UTC+6 all year (no daylight saving).
// Must match Cutoff.kt (checked by shared/fixtures/cutoffs.json).

export const DHAKA_OFFSET_MS = 6 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

/**
 * The moment a meal on `day` stops being editable by members.
 * `cutoffDayOffset` is 0 (same day) or -1 (the day before); `cutoffMinute` is minutes after midnight.
 */
export function cutoffMillis(day: number, cutoffDayOffset: number, cutoffMinute: number): number {
  return (day + cutoffDayOffset) * DAY_MS + cutoffMinute * 60_000 - DHAKA_OFFSET_MS;
}

export function isLocked(cutoff: number, nowMillis: number): boolean {
  return nowMillis >= cutoff;
}

/** Today's epoch day in Dhaka. */
export function dhakaDay(nowMillis: number): number {
  return Math.floor((nowMillis + DHAKA_OFFSET_MS) / DAY_MS);
}

/** Minutes since Dhaka midnight, 0..1439. */
export function dhakaMinute(nowMillis: number): number {
  const ms = nowMillis + DHAKA_OFFSET_MS - dhakaDay(nowMillis) * DAY_MS;
  return Math.floor(ms / 60_000);
}
