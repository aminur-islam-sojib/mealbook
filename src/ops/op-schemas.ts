import { z } from 'zod';
import {
  CostAmount,
  CutoffDayOffset,
  CutoffMinute,
  Day,
  DepositAmount,
  GuestQty,
  Id,
  MealQty,
  MonthStartDay,
  Name,
  Note,
  SharedSplitSchema,
  Title,
  Weight,
} from '../common/schemas.js';

// One zod schema per op (ARCHITECTURE section 8.1). The phone's Kotlin types in
// android/core/.../api must match these; shared/api/examples has one of each.

export const OP_SCHEMAS = {
  SetMeal: z.object({ memberId: Id, day: Day, mealTypeId: Id, qty: MealQty, guestQty: GuestQty.default(0) }),
  SetMealsRange: z.object({
    memberId: Id,
    fromDay: Day,
    toDay: Day,
    mealTypeIds: z.array(Id).min(1).max(6),
    qty: MealQty,
  }),
  SetDefault: z.object({ memberId: Id, mealTypeId: Id, qty: MealQty }),

  AddCost: z.object({
    id: Id,
    day: Day,
    kind: z.enum(['BAZAR', 'SHARED', 'PERSONAL']),
    amount: CostAmount,
    title: Title,
    note: Note,
    /** null = paid from the fund. */
    paidByMemberId: Id.nullable(),
    /** PERSONAL only. */
    chargedMemberId: Id.nullable().default(null),
  }),
  EditCost: z.object({
    id: Id,
    day: Day,
    kind: z.enum(['BAZAR', 'SHARED', 'PERSONAL']),
    amount: CostAmount,
    title: Title,
    note: Note,
    paidByMemberId: Id.nullable(),
    chargedMemberId: Id.nullable().default(null),
  }),
  DeleteCost: z.object({ id: Id }),

  AddDeposit: z.object({
    id: Id,
    day: Day,
    memberId: Id,
    /** Negative = a refund. */
    amount: DepositAmount,
    method: z.enum(['CASH', 'BKASH', 'NAGAD', 'ROCKET', 'BANK', 'OTHER']),
    note: Note,
  }),
  EditDeposit: z.object({
    id: Id,
    day: Day,
    memberId: Id,
    amount: DepositAmount,
    method: z.enum(['CASH', 'BKASH', 'NAGAD', 'ROCKET', 'BANK', 'OTHER']),
    note: Note,
  }),
  DeleteDeposit: z.object({ id: Id }),

  Approve: z.object({ entity: z.enum(['COST', 'DEPOSIT']), id: Id }),
  Reject: z.object({ entity: z.enum(['COST', 'DEPOSIT']), id: Id }),

  SetDuty: z.object({ day: Day, memberId: Id }),
  ClearDuty: z.object({ day: Day, memberId: Id }),

  AddMemberWithoutApp: z.object({ id: Id, name: Name, joinedDay: Day.optional() }),
  RenameMember: z.object({ memberId: Id, name: Name }),

  AddMealType: z.object({
    id: Id,
    name: Name,
    weight: Weight,
    cutoffDayOffset: CutoffDayOffset,
    cutoffMinute: CutoffMinute,
  }),
  EditMealType: z.object({
    mealTypeId: Id,
    name: Name,
    weight: Weight,
    cutoffDayOffset: CutoffDayOffset,
    cutoffMinute: CutoffMinute,
    sort: z.int().min(0).max(100),
    active: z.boolean(),
  }),
  EditMessSettings: z.object({ name: Name, sharedSplit: SharedSplitSchema, monthStartDay: MonthStartDay }),
} as const;

export type OpType = keyof typeof OP_SCHEMAS;
export const OP_TYPES = Object.keys(OP_SCHEMAS) as OpType[];
export type OpPayload<T extends OpType> = z.infer<(typeof OP_SCHEMAS)[T]>;

export const MAX_OPS_PER_REQUEST = 200;

export const OpsBody = z.object({
  ops: z
    .array(z.object({ opId: Id, type: z.string().max(40), payload: z.unknown() }))
    .min(1)
    .max(MAX_OPS_PER_REQUEST),
});
export type OpsBody = z.infer<typeof OpsBody>;

export interface Skip {
  day: number;
  mealTypeId: string;
  reason: 'AFTER_CUTOFF' | 'MONTH_CLOSED' | 'NOT_PRESENT' | 'MEAL_TYPE_OFF';
}

export type OpResult =
  | { opId: string; status: 'ok'; version: number; skipped?: Skip[] }
  | { opId: string; status: 'refused'; error: string; message: string };
