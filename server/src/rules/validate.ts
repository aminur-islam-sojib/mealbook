// Input limits, shared with Validate.kt (checked by shared/fixtures/validate.json).

export const LIMITS = {
  mealQtyMax: 5,
  guestQtyMax: 10,
  amountMax: 10_000_000_000, // ৳10 crore, in paisa
  weightMin: 1,
  weightMax: 500,
  nameMax: 40,
  titleMax: 60,
  noteMax: 200,
} as const;

const int = (v: unknown): v is number => typeof v === 'number' && Number.isSafeInteger(v);

export const validators = {
  mealQty: (v: unknown) => int(v) && v >= 0 && v <= LIMITS.mealQtyMax,
  guestQty: (v: unknown) => int(v) && v >= 0 && v <= LIMITS.guestQtyMax,
  costAmount: (v: unknown) => int(v) && v >= 1 && v <= LIMITS.amountMax,
  depositAmount: (v: unknown) => int(v) && v !== 0 && Math.abs(v) <= LIMITS.amountMax,
  weight: (v: unknown) => int(v) && v >= LIMITS.weightMin && v <= LIMITS.weightMax,
  cutoffMinute: (v: unknown) => int(v) && v >= 0 && v <= 1439,
  cutoffDayOffset: (v: unknown) => v === 0 || v === -1,
  monthStartDay: (v: unknown) => int(v) && v >= 1 && v <= 28,
  name: (v: unknown) => typeof v === 'string' && v.trim().length >= 1 && v.trim().length <= LIMITS.nameMax,
  title: (v: unknown) => typeof v === 'string' && v.trim().length >= 1 && v.trim().length <= LIMITS.titleMax,
  note: (v: unknown) => typeof v === 'string' && v.length <= LIMITS.noteMax,
} satisfies Record<string, (v: unknown) => boolean>;

export type Rule = keyof typeof validators;

export function isValid(rule: Rule, value: unknown): boolean {
  return validators[rule](value);
}
