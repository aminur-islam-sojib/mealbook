import { z } from 'zod';
import { LIMITS, validators } from '../rules/validate.js';

// zod pieces shared by request bodies and ops. Limits come from rules/validate.ts, which
// the app shares (shared/fixtures/validate.json), so phone and server refuse the same input.

/** A UUID, made lower case to match what Postgres gives back. */
export const Id = z.uuid().transform((s) => s.toLowerCase());
export const Day = z.int().min(0).max(200_000);
export const Name = z
  .string()
  .refine(validators.name, `1 to ${LIMITS.nameMax} characters`)
  .transform((s) => s.trim());
export const Title = z
  .string()
  .refine(validators.title, `1 to ${LIMITS.titleMax} characters`)
  .transform((s) => s.trim());
export const Note = z.string().refine(validators.note, `at most ${LIMITS.noteMax} characters`).default('');
export const MealQty = z.int().refine(validators.mealQty, `0 to ${LIMITS.mealQtyMax}`);
export const GuestQty = z.int().refine(validators.guestQty, `0 to ${LIMITS.guestQtyMax}`);
export const CostAmount = z.int().refine(validators.costAmount, 'paisa, 1 to 10 crore taka');
export const DepositAmount = z.int().refine(validators.depositAmount, 'paisa, not 0, up to 10 crore taka');
export const Weight = z.int().refine(validators.weight, `${LIMITS.weightMin} to ${LIMITS.weightMax} hundredths`);
export const CutoffMinute = z.int().refine(validators.cutoffMinute, '0 to 1439');
export const CutoffDayOffset = z.int().refine(validators.cutoffDayOffset, '0 or -1');
export const MonthStartDay = z.int().refine(validators.monthStartDay, '1 to 28');
export const SharedSplitSchema = z.enum(['EQUAL', 'BY_DAYS']);
