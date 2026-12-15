import { Injectable, Logger } from '@nestjs/common';
import { eq } from 'drizzle-orm';
import { Clock } from '../common/clock.js';
import { AppError } from '../common/errors.js';
import { describeZodError } from '../common/zod.pipe.js';
import { type Db, inMessTx, isUniqueViolation } from '../db/db.js';
import { InjectDb } from '../db/db.module.js';
import { appliedOps } from '../db/schema.js';
import type { UserCtx } from '../auth/request.js';
import { todayOf } from '../messes/days.js';
import { findUserMember } from '../messes/mess-data.js';
import { setDefault, setMeal, setMealsRange } from './meal-ops.js';
import { addCost, addDeposit, deleteCost, deleteDeposit, editCost, editDeposit, review } from './money-ops.js';
import {
  addMealType,
  addMemberWithoutApp,
  clearDuty,
  editMealType,
  editMessSettings,
  renameMember,
  setDuty,
} from './mess-ops.js';
import { OpCtx } from './op-context.js';
import { OP_SCHEMAS, type OpPayload, type OpResult, type OpType, type OpsBody } from './op-schemas.js';
import type { Outcome } from './outcome.js';

type Handler<T extends OpType> = (ctx: OpCtx, payload: OpPayload<T>) => Promise<Outcome>;

const HANDLERS: { [T in OpType]: Handler<T> } = {
  SetMeal: setMeal,
  SetMealsRange: setMealsRange,
  SetDefault: setDefault,
  AddCost: addCost,
  EditCost: editCost,
  DeleteCost: deleteCost,
  AddDeposit: addDeposit,
  EditDeposit: editDeposit,
  DeleteDeposit: deleteDeposit,
  Approve: (ctx, p) => review(ctx, p, 'APPROVED'),
  Reject: (ctx, p) => review(ctx, p, 'REJECTED'),
  SetDuty: setDuty,
  ClearDuty: clearDuty,
  AddMemberWithoutApp: addMemberWithoutApp,
  RenameMember: renameMember,
  AddMealType: addMealType,
  EditMealType: editMealType,
  EditMessSettings: editMessSettings,
};

const isOpType = (t: string): t is OpType => Object.hasOwn(OP_SCHEMAS, t);

/**
 * Applies a phone's ops in order (ARCHITECTURE section 8.2). Each op is its own transaction
 * under the mess lock. Its result, refused or not, is kept in applied_ops, so the same op sent
 * again gets the same answer and is never applied twice.
 */
@Injectable()
export class ApplyOpService {
  private readonly log = new Logger('Ops');

  constructor(
    @InjectDb() private readonly db: Db,
    private readonly clock: Clock,
  ) {}

  async applyAll(user: UserCtx, messId: string, ops: OpsBody['ops']): Promise<{ results: OpResult[] }> {
    const results: OpResult[] = [];
    for (const op of ops) results.push(await this.applyOne(user, messId, op));
    return { results };
  }

  private async applyOne(user: UserCtx, messId: string, op: OpsBody['ops'][number]): Promise<OpResult> {
    const refused = (e: AppError): OpResult => ({ opId: op.opId, status: 'refused', error: e.code, message: e.message });
    try {
      return await inMessTx(this.db, messId, async (tx) => {
        const [seen] = await tx.select().from(appliedOps).where(eq(appliedOps.opId, op.opId));
        if (seen) {
          if (seen.userId === user.id && seen.messId === messId) return seen.result as OpResult;
          return refused(new AppError('OP_ID_REUSED', 'This op id was already used for something else.'));
        }
        const now = this.clock.now();
        const today = todayOf(now);
        let result: OpResult;
        const actor = await findUserMember(tx, messId, user.id, today);
        if (!actor) {
          result = refused(new AppError('NOT_FOUND', 'Mess not found.'));
        } else if (!isOpType(op.type)) {
          result = refused(new AppError('INVALID', `Unknown op type "${op.type}".`));
        } else {
          const parsed = OP_SCHEMAS[op.type].safeParse(op.payload);
          if (!parsed.success) {
            result = refused(new AppError('INVALID', describeZodError(parsed.error)));
          } else {
            try {
              // A savepoint: if the handler refuses half way, its writes are undone,
              // but the refusal is still recorded below.
              const handler = HANDLERS[op.type] as Handler<OpType>;
              const outcome = await tx.transaction((sp) => handler(new OpCtx(sp, messId, actor, now, today), parsed.data as never));
              result = { opId: op.opId, status: 'ok', ...outcome };
            } catch (e) {
              if (e instanceof AppError) result = refused(e);
              else if (isUniqueViolation(e)) result = refused(new AppError('CONFLICT', 'This clashes with another change.'));
              else throw e;
            }
          }
        }
        await tx.insert(appliedOps).values({ opId: op.opId, userId: user.id, messId, result, at: new Date(now) });
        return result;
      });
    } catch (e) {
      // The same op id arrived for another mess at the same moment.
      if (isUniqueViolation(e)) return refused(new AppError('OP_ID_REUSED', 'This op id was already used.'));
      this.log.error(`op ${op.type} failed: ${e instanceof Error ? e.message : String(e)}`);
      throw e;
    }
  }
}
