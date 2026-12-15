// Plain data shapes for the hisab rules. Money is whole paisa, days are epoch days,
// meal weights are hundredths (50 = 0.5 meal, 100 = 1 meal).

export type Role = 'OWNER' | 'MANAGER' | 'MEMBER';
export type CostKind = 'BAZAR' | 'SHARED' | 'PERSONAL';
export type EntryStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type SharedSplit = 'EQUAL' | 'BY_DAYS';
export type Warning = 'BAZAR_WITHOUT_MEALS' | 'SHARED_WITHOUT_MEMBERS';

export interface DayRange {
  startDay: number;
  endDay: number;
}

export interface MemberIn {
  id: string;
  name: string;
  joinedDay: number;
  leftDay: number | null;
}

export interface MealIn {
  memberId: string;
  day: number;
  qty: number;
  guestQty: number;
  weight: number;
  locked: boolean;
}

export interface CostIn {
  id: string;
  day: number;
  kind: CostKind;
  amount: number;
  /** null = paid from the mess fund; a member id = paid from that member's own pocket. */
  paidBy: string | null;
  /** Only for PERSONAL costs: the member who is charged. */
  chargedTo: string | null;
  status: EntryStatus;
  title?: string;
}

export interface DepositIn {
  id: string;
  memberId: string;
  day: number;
  /** Negative = money given back to the member (a refund). */
  amount: number;
  status: EntryStatus;
}

export interface MonthIn {
  period: DayRange;
  sharedSplit: SharedSplit;
  members: MemberIn[];
  meals: MealIn[];
  costs: CostIn[];
  deposits: DepositIn[];
  /** Balance brought in from the previous month, by member id. Missing = 0. */
  carryIn: Record<string, number>;
}

export interface MemberLine {
  memberId: string;
  mealUnits: number;
  mealCost: number;
  sharedCost: number;
  personalCost: number;
  credits: number;
  carryIn: number;
  balance: number;
}

export interface MonthResult {
  totalBazar: number;
  totalUnits: number;
  totalShared: number;
  cashInHand: number;
  /** Paisa per full meal, rounded half up; null when nobody ate. */
  mealRatePaisa: number | null;
  warnings: Warning[];
  lines: MemberLine[];
}
