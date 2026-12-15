import { and, eq } from 'drizzle-orm';
import { AppError, forbidden, invalid, notFound } from '../common/errors.js';
import { NEXT_VERSION } from '../db/db.js';
import { costs, deposits } from '../db/schema.js';
import { logActivity } from '../activity/activity.js';
import type { OpCtx } from './op-context.js';
import type { OpPayload } from './op-schemas.js';
import type { Outcome } from './outcome.js';

// Costs and deposits (PRD F5, F6). The Owner and Manager add entries that count at once;
// a Member submits entries that wait for approval, and may change only their own waiting ones.

type CostRow = typeof costs.$inferSelect;
type DepositRow = typeof deposits.$inferSelect;
type CostIn = OpPayload<'AddCost'>;
type DepositIn = OpPayload<'AddDeposit'>;

const costView = (c: Pick<CostRow, 'day' | 'kind' | 'amount' | 'title' | 'note' | 'paidByMemberId' | 'chargedMemberId' | 'status'>) => ({
  day: c.day,
  kind: c.kind,
  amount: c.amount,
  title: c.title,
  note: c.note,
  paidByMemberId: c.paidByMemberId,
  chargedMemberId: c.chargedMemberId,
  status: c.status,
});
const depositView = (d: Pick<DepositRow, 'day' | 'memberId' | 'amount' | 'method' | 'note' | 'status'>) => ({
  day: d.day,
  memberId: d.memberId,
  amount: d.amount,
  method: d.method,
  note: d.note,
  status: d.status,
});

/** Shape, people and day checks shared by AddCost and EditCost. */
async function checkCost(ctx: OpCtx, p: CostIn, asManager: boolean): Promise<void> {
  if (p.kind === 'PERSONAL' && !p.chargedMemberId) throw invalid('A personal cost needs the member it is charged to.');
  if (p.kind !== 'PERSONAL' && p.chargedMemberId) throw invalid('Only a personal cost is charged to one member.');
  if (!asManager) {
    if (p.paidByMemberId !== null && p.paidByMemberId !== ctx.actor.id) {
      throw forbidden('A member can only submit a cost they paid themselves or from the fund.');
    }
    if (p.chargedMemberId && p.chargedMemberId !== ctx.actor.id) {
      throw forbidden('A member can only submit a personal cost for themselves.');
    }
  }
  if (p.paidByMemberId) await ctx.member(p.paidByMemberId);
  if (p.chargedMemberId) await ctx.member(p.chargedMemberId);
  await ctx.checkDay(p.day);
}

async function checkDeposit(ctx: OpCtx, p: DepositIn, asManager: boolean): Promise<void> {
  if (!asManager) {
    if (p.memberId !== ctx.actor.id) throw forbidden('A member can only submit their own deposit.');
    if (p.amount < 0) throw forbidden('Only the Owner or Manager records refunds.');
  }
  await ctx.member(p.memberId);
  await ctx.checkDay(p.day);
}

/** May the actor change (edit, delete) this entry? Members: only their own, only while waiting. */
function checkCanChange(ctx: OpCtx, row: { createdBy: string; status: string }): boolean {
  if (ctx.can('EDIT_ANY_ENTRY')) return true;
  ctx.require('EDIT_OWN_PENDING');
  if (row.createdBy !== ctx.actor.id) throw forbidden("A member can only change their own entries.");
  if (row.status !== 'PENDING') throw new AppError('NOT_PENDING', 'This entry is no longer waiting for approval.');
  return false;
}

async function findCost(ctx: OpCtx, id: string): Promise<CostRow> {
  const [row] = await ctx.tx.select().from(costs).where(and(eq(costs.id, id), eq(costs.messId, ctx.messId), eq(costs.deleted, false)));
  if (!row) throw notFound('Cost');
  return row;
}

async function findDeposit(ctx: OpCtx, id: string): Promise<DepositRow> {
  const [row] = await ctx.tx
    .select()
    .from(deposits)
    .where(and(eq(deposits.id, id), eq(deposits.messId, ctx.messId), eq(deposits.deleted, false)));
  if (!row) throw notFound('Deposit');
  return row;
}

async function idTaken(ctx: OpCtx, table: typeof costs | typeof deposits, id: string): Promise<void> {
  const [row] = await ctx.tx.select({ id: table.id }).from(table).where(eq(table.id, id));
  if (row) throw new AppError('CONFLICT', 'An entry with this id already exists.');
}

export async function addCost(ctx: OpCtx, p: OpPayload<'AddCost'>): Promise<Outcome> {
  const asManager = ctx.can('ADD_COST');
  if (!asManager) ctx.require('SUBMIT_COST');
  await checkCost(ctx, p, asManager);
  await idTaken(ctx, costs, p.id);
  const status = asManager ? 'APPROVED' : 'PENDING';
  await ctx.tx.insert(costs).values({
    id: p.id,
    messId: ctx.messId,
    day: p.day,
    kind: p.kind,
    amount: p.amount,
    title: p.title,
    note: p.note,
    paidByMemberId: p.paidByMemberId,
    chargedMemberId: p.chargedMemberId,
    status,
    createdBy: ctx.actor.id,
    createdAt: ctx.at,
    updatedAt: ctx.at,
    updatedBy: ctx.actor.id,
  });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'ADD_COST',
      entity: 'cost',
      entityId: p.id,
      after: costView({ ...p, status }),
      at: ctx.at,
    }),
  };
}

export async function editCost(ctx: OpCtx, p: OpPayload<'EditCost'>): Promise<Outcome> {
  const row = await findCost(ctx, p.id);
  const asManager = checkCanChange(ctx, row);
  await ctx.checkDay(row.day);
  await checkCost(ctx, p, asManager);
  await ctx.tx
    .update(costs)
    .set({
      day: p.day,
      kind: p.kind,
      amount: p.amount,
      title: p.title,
      note: p.note,
      paidByMemberId: p.paidByMemberId,
      chargedMemberId: p.chargedMemberId,
      version: NEXT_VERSION,
      updatedAt: ctx.at,
      updatedBy: ctx.actor.id,
    })
    .where(eq(costs.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'EDIT_COST',
      entity: 'cost',
      entityId: row.id,
      before: costView(row),
      after: costView({ ...p, status: row.status }),
      at: ctx.at,
    }),
  };
}

export async function deleteCost(ctx: OpCtx, p: OpPayload<'DeleteCost'>): Promise<Outcome> {
  const row = await findCost(ctx, p.id);
  checkCanChange(ctx, row);
  await ctx.checkDay(row.day);
  await ctx.tx
    .update(costs)
    .set({ deleted: true, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(costs.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'DELETE_COST',
      entity: 'cost',
      entityId: row.id,
      before: costView(row),
      at: ctx.at,
    }),
  };
}

export async function addDeposit(ctx: OpCtx, p: OpPayload<'AddDeposit'>): Promise<Outcome> {
  const asManager = ctx.can('ADD_DEPOSIT');
  if (!asManager) ctx.require('SUBMIT_DEPOSIT');
  await checkDeposit(ctx, p, asManager);
  await idTaken(ctx, deposits, p.id);
  const status = asManager ? 'APPROVED' : 'PENDING';
  await ctx.tx.insert(deposits).values({
    id: p.id,
    messId: ctx.messId,
    day: p.day,
    memberId: p.memberId,
    amount: p.amount,
    method: p.method,
    note: p.note,
    status,
    createdBy: ctx.actor.id,
    createdAt: ctx.at,
    updatedAt: ctx.at,
    updatedBy: ctx.actor.id,
  });
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'ADD_DEPOSIT',
      entity: 'deposit',
      entityId: p.id,
      after: depositView({ ...p, status }),
      at: ctx.at,
    }),
  };
}

export async function editDeposit(ctx: OpCtx, p: OpPayload<'EditDeposit'>): Promise<Outcome> {
  const row = await findDeposit(ctx, p.id);
  const asManager = checkCanChange(ctx, row);
  await ctx.checkDay(row.day);
  await checkDeposit(ctx, p, asManager);
  await ctx.tx
    .update(deposits)
    .set({
      day: p.day,
      memberId: p.memberId,
      amount: p.amount,
      method: p.method,
      note: p.note,
      version: NEXT_VERSION,
      updatedAt: ctx.at,
      updatedBy: ctx.actor.id,
    })
    .where(eq(deposits.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'EDIT_DEPOSIT',
      entity: 'deposit',
      entityId: row.id,
      before: depositView(row),
      after: depositView({ ...p, status: row.status }),
      at: ctx.at,
    }),
  };
}

export async function deleteDeposit(ctx: OpCtx, p: OpPayload<'DeleteDeposit'>): Promise<Outcome> {
  const row = await findDeposit(ctx, p.id);
  checkCanChange(ctx, row);
  await ctx.checkDay(row.day);
  await ctx.tx
    .update(deposits)
    .set({ deleted: true, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(deposits.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: 'DELETE_DEPOSIT',
      entity: 'deposit',
      entityId: row.id,
      before: depositView(row),
      at: ctx.at,
    }),
  };
}

/** Approve or reject a member's waiting cost or deposit. */
export async function review(ctx: OpCtx, p: OpPayload<'Approve'>, decision: 'APPROVED' | 'REJECTED'): Promise<Outcome> {
  ctx.require('APPROVE', 'Only the Owner or Manager can approve or reject.');
  const table = p.entity === 'COST' ? costs : deposits;
  const row = p.entity === 'COST' ? await findCost(ctx, p.id) : await findDeposit(ctx, p.id);
  if (row.status !== 'PENDING') throw new AppError('NOT_PENDING', 'This entry is not waiting for approval.');
  await ctx.checkDay(row.day);
  await ctx.tx
    .update(table)
    .set({ status: decision, version: NEXT_VERSION, updatedAt: ctx.at, updatedBy: ctx.actor.id })
    .where(eq(table.id, row.id));
  return {
    version: await logActivity(ctx.tx, {
      messId: ctx.messId,
      actorMemberId: ctx.actor.id,
      action: decision === 'APPROVED' ? 'APPROVE' : 'REJECT',
      entity: p.entity === 'COST' ? 'cost' : 'deposit',
      entityId: row.id,
      before: { status: row.status },
      after: { status: decision },
      at: ctx.at,
    }),
  };
}
