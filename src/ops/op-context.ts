import { and, eq } from 'drizzle-orm';
import { AppError, forbidden, notFound } from '../common/errors.js';
import type { Tx } from '../db/db.js';
import { mealTypes } from '../db/schema.js';
import { type PeriodRow, checkDay } from '../messes/days.js';
import { type MemberRow, findMember, loadPeriods } from '../messes/mess-data.js';
import type { Role } from '../rules/model.js';
import { type Action, can } from '../rules/permissions.js';

export type MealTypeRow = typeof mealTypes.$inferSelect;

/** What every op handler gets: the transaction, who is acting, and the time. */
export class OpCtx {
  private periodsCache: PeriodRow[] | null = null;

  constructor(
    readonly tx: Tx,
    readonly messId: string,
    readonly actor: MemberRow,
    readonly now: number,
    readonly today: number,
  ) {}

  get role(): Role {
    return this.actor.role as Role;
  }
  get at(): Date {
    return new Date(this.now);
  }
  can(action: Action): boolean {
    return can(this.role, action);
  }
  require(action: Action, message?: string): void {
    if (!this.can(action)) throw forbidden(message);
  }

  async periods(): Promise<PeriodRow[]> {
    this.periodsCache ??= await loadPeriods(this.tx, this.messId);
    return this.periodsCache;
  }
  /** OUT_OF_RANGE or MONTH_CLOSED. */
  async checkDay(day: number): Promise<void> {
    checkDay(await this.periods(), day, this.today);
  }
  async isClosed(day: number): Promise<boolean> {
    return (await this.periods()).some((p) => p.status === 'CLOSED' && p.startDay <= day && day <= p.endDay);
  }

  async member(id: string): Promise<MemberRow> {
    const m = await findMember(this.tx, this.messId, id);
    if (!m) throw notFound('Member');
    return m;
  }

  async mealType(id: string): Promise<MealTypeRow> {
    const [t] = await this.tx
      .select()
      .from(mealTypes)
      .where(and(eq(mealTypes.id, id), eq(mealTypes.messId, this.messId), eq(mealTypes.deleted, false)));
    if (!t) throw notFound('Meal type');
    return t;
  }
}

export const refuse = (code: ConstructorParameters<typeof AppError>[0], message: string) => new AppError(code, message);
