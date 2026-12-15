// Calendar days as epoch days (days since 1970-01-01), in Dhaka local time.
// Must match Dates.kt (checked by shared/fixtures/dates.json).

export interface Ymd {
  year: number;
  month: number;
  day: number;
}

/** Epoch day from a calendar date (proleptic Gregorian). */
export function epochDay(year: number, month: number, day: number): number {
  const y = month <= 2 ? year - 1 : year;
  const era = Math.floor(y / 400);
  const yoe = y - era * 400;
  const mp = (month + 9) % 12;
  const doy = Math.floor((153 * mp + 2) / 5) + day - 1;
  const doe = yoe * 365 + Math.floor(yoe / 4) - Math.floor(yoe / 100) + doy;
  return era * 146097 + doe - 719468;
}

/** Calendar date from an epoch day. */
export function ymd(epoch: number): Ymd {
  const z = epoch + 719468;
  const era = Math.floor(z / 146097);
  const doe = z - era * 146097;
  const yoe = Math.floor((doe - Math.floor(doe / 1460) + Math.floor(doe / 36524) - Math.floor(doe / 146096)) / 365);
  const doy = doe - (365 * yoe + Math.floor(yoe / 4) - Math.floor(yoe / 100));
  const mp = Math.floor((5 * doy + 2) / 153);
  const day = doy - Math.floor((153 * mp + 2) / 5) + 1;
  const month = mp < 10 ? mp + 3 : mp - 9;
  return { year: yoe + era * 400 + (month <= 2 ? 1 : 0), month, day };
}

export function isoDate(epoch: number): string {
  const { year, month, day } = ymd(epoch);
  return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
}

export function parseIsoDate(text: string): number {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text);
  if (!m) throw new RangeError(`not a date: ${text}`);
  const [y, mo, d] = [Number(m[1]), Number(m[2]), Number(m[3])];
  if (mo < 1 || mo > 12 || d < 1 || d > daysInMonth(y, mo)) throw new RangeError(`not a date: ${text}`);
  return epochDay(y, mo, d);
}

export function isLeapYear(year: number): boolean {
  return (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
}

export function daysInMonth(year: number, month: number): number {
  if (month === 2) return isLeapYear(year) ? 29 : 28;
  return [4, 6, 9, 11].includes(month) ? 30 : 31;
}

/** 0 = Saturday ... 6 = Friday (Bangladesh weeks start on Saturday). */
export function weekdayFromSaturday(epoch: number): number {
  // 1970-01-01 was a Thursday, which is 5 days after Saturday.
  return (((epoch + 5) % 7) + 7) % 7;
}

/** The billing month that contains `day`, for a mess whose month starts on `monthStartDay` (1..28). */
export function periodFor(day: number, monthStartDay: number): { startDay: number; endDay: number } {
  if (!Number.isInteger(monthStartDay) || monthStartDay < 1 || monthStartDay > 28) {
    throw new RangeError(`monthStartDay must be 1..28, got ${monthStartDay}`);
  }
  const d = ymd(day);
  let year = d.year;
  let month = d.month;
  if (d.day < monthStartDay) {
    month -= 1;
    if (month === 0) {
      month = 12;
      year -= 1;
    }
  }
  const startDay = epochDay(year, month, monthStartDay);
  const nextYear = month === 12 ? year + 1 : year;
  const nextMonth = month === 12 ? 1 : month + 1;
  return { startDay, endDay: epochDay(nextYear, nextMonth, monthStartDay) - 1 };
}
