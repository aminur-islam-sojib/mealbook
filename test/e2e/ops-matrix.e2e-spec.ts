import { type Client, type MessSetup, type TestApp, day, makeMess, startApp } from './harness.js';

// Every op × every role, allowed and refused (PLAN Phase 1 "done when"). The roles come from
// PRD section 8 / shared/fixtures/permissions.json. Each refused op must change nothing.

type Role = 'OWNER' | 'MANAGER' | 'MEMBER';
const ROLES: Role[] = ['OWNER', 'MANAGER', 'MEMBER'];

interface Actor {
  role: Role;
  client: Client;
  memberId: string;
}

interface Env {
  s: MessSetup;
  /** A member without the app: "someone else" for every actor. */
  otherId: string;
  actor: Actor;
}

type Expect = 'ok' | string;

interface Case {
  name: string;
  op: string;
  /** Makes whatever the op needs (as the Owner or the actor) and returns the payload. */
  payload: (e: Env) => Promise<unknown> | unknown;
  expect: Record<Role, Expect>;
  /** Extra check after an allowed op. */
  after?: (e: Env, t: TestApp) => Promise<void>;
}

const TOMORROW = day(2027, 1, 10);
const TODAY = day(2027, 1, 9); // the clock is 10:00, after lunch's 9:00 cutoff
const ALL: Record<Role, Expect> = { OWNER: 'ok', MANAGER: 'ok', MEMBER: 'ok' };
const MANAGERS = (memberGets: string): Record<Role, Expect> => ({ OWNER: 'ok', MANAGER: 'ok', MEMBER: memberGets });

const newId = () => crypto.randomUUID();

const cost = (over: Record<string, unknown> = {}) => ({
  id: newId(),
  day: TODAY,
  kind: 'BAZAR',
  amount: 125_050,
  title: 'Bazar',
  note: '',
  paidByMemberId: null,
  chargedMemberId: null,
  ...over,
});
const deposit = (memberId: string, over: Record<string, unknown> = {}) => ({
  id: newId(),
  day: TODAY,
  memberId,
  amount: 500_000,
  method: 'BKASH',
  note: '',
  ...over,
});

/** The Owner adds an approved cost; returns it. */
async function ownersCost(e: Env) {
  const c = cost();
  const r = await e.s.owner.op(e.s.messId, 'AddCost', c);
  expect(r.status).toBe('ok');
  return c;
}
/** The actor adds (or submits) a cost of their own; returns it. */
async function actorsCost(e: Env) {
  const c = cost({ paidByMemberId: e.actor.memberId });
  const r = await e.actor.client.op(e.s.messId, 'AddCost', c);
  expect(r.status).toBe('ok');
  return c;
}
async function ownersDeposit(e: Env) {
  const d = deposit(e.otherId);
  expect((await e.s.owner.op(e.s.messId, 'AddDeposit', d)).status).toBe('ok');
  return d;
}
async function actorsDeposit(e: Env) {
  const d = deposit(e.actor.memberId);
  expect((await e.actor.client.op(e.s.messId, 'AddDeposit', d)).status).toBe('ok');
  return d;
}
/** The Member submits something that waits for approval. */
async function pendingCost(e: Env) {
  const c = cost({ paidByMemberId: e.s.memberMemberId });
  expect((await e.s.member.op(e.s.messId, 'AddCost', c)).status).toBe('ok');
  return c;
}
async function pendingDeposit(e: Env) {
  const d = deposit(e.s.memberMemberId);
  expect((await e.s.member.op(e.s.messId, 'AddDeposit', d)).status).toBe('ok');
  return d;
}

async function statusOf(t: TestApp, e: Env, table: 'costs' | 'deposits', id: string) {
  const all = await e.s.owner.syncAll(e.s.messId);
  return all.rows[table]!.filter((r) => r.id === id).at(-1)!.status;
}

const CASES: Case[] = [
  // ---- meals ----
  {
    name: 'own meal before the cutoff',
    op: 'SetMeal',
    payload: (e) => ({ memberId: e.actor.memberId, day: TOMORROW, mealTypeId: e.s.types.Lunch, qty: 0 }),
    expect: ALL,
  },
  {
    name: "someone else's meal",
    op: 'SetMeal',
    // A different number per role: sending the same meal again is a no-op with no log line.
    payload: (e) => ({ memberId: e.otherId, day: TOMORROW, mealTypeId: e.s.types.Lunch, qty: 1 + ROLES.indexOf(e.actor.role), guestQty: 1 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'own meal after the cutoff',
    op: 'SetMeal',
    payload: (e) => ({ memberId: e.actor.memberId, day: TODAY, mealTypeId: e.s.types.Lunch, qty: 0 }),
    expect: MANAGERS('AFTER_CUTOFF'),
  },
  {
    name: 'own meals off for a range',
    op: 'SetMealsRange',
    payload: (e) => ({ memberId: e.actor.memberId, fromDay: TOMORROW, toDay: TOMORROW + 4, mealTypeIds: [e.s.types.Lunch, e.s.types.Dinner], qty: 0 }),
    expect: ALL,
  },
  {
    name: "someone else's meals for a range",
    op: 'SetMealsRange',
    payload: (e) => ({ memberId: e.otherId, fromDay: TOMORROW, toDay: TOMORROW + 4, mealTypeIds: [e.s.types.Lunch], qty: 0 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'own default',
    op: 'SetDefault',
    payload: (e) => ({ memberId: e.actor.memberId, mealTypeId: e.s.types.Breakfast, qty: 0 }),
    expect: ALL,
  },
  {
    name: "someone else's default",
    op: 'SetDefault',
    payload: (e) => ({ memberId: e.otherId, mealTypeId: e.s.types.Breakfast, qty: 2 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  // ---- costs ----
  {
    name: 'a bazar paid from the fund (a Member submits it for approval)',
    op: 'AddCost',
    payload: () => cost(),
    expect: ALL,
    after: async (e, t) => {
      const last = await statusOf(t, e, 'costs', (e as Env & { lastPayload: { id: string } }).lastPayload.id);
      expect(last).toBe(e.actor.role === 'MEMBER' ? 'PENDING' : 'APPROVED');
    },
  },
  {
    name: 'a bazar paid from their own pocket',
    op: 'AddCost',
    payload: (e) => cost({ paidByMemberId: e.actor.memberId }),
    expect: ALL,
  },
  {
    name: 'a cost paid by someone else',
    op: 'AddCost',
    payload: (e) => cost({ paidByMemberId: e.otherId }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'a personal charge on someone else',
    op: 'AddCost',
    payload: (e) => cost({ kind: 'PERSONAL', title: 'Fine', chargedMemberId: e.otherId }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'a personal charge on themselves',
    op: 'AddCost',
    payload: (e) => cost({ kind: 'PERSONAL', title: 'Extra egg', amount: 1_500, chargedMemberId: e.actor.memberId }),
    expect: ALL,
  },
  {
    name: "editing the Owner's approved cost",
    op: 'EditCost',
    payload: async (e) => ({ ...(await ownersCost(e)), amount: 99_900 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'editing their own entry (waiting, for a Member)',
    op: 'EditCost',
    payload: async (e) => ({ ...(await actorsCost(e)), title: 'Fish and rice' }),
    expect: ALL,
  },
  {
    name: "deleting the Owner's approved cost",
    op: 'DeleteCost',
    payload: async (e) => ({ id: (await ownersCost(e)).id }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'deleting their own entry (waiting, for a Member)',
    op: 'DeleteCost',
    payload: async (e) => ({ id: (await actorsCost(e)).id }),
    expect: ALL,
  },
  // ---- deposits ----
  {
    name: 'their own deposit (a Member submits it for approval)',
    op: 'AddDeposit',
    payload: (e) => deposit(e.actor.memberId),
    expect: ALL,
    after: async (e, t) => {
      const last = await statusOf(t, e, 'deposits', (e as Env & { lastPayload: { id: string } }).lastPayload.id);
      expect(last).toBe(e.actor.role === 'MEMBER' ? 'PENDING' : 'APPROVED');
    },
  },
  {
    name: "someone else's deposit",
    op: 'AddDeposit',
    payload: (e) => deposit(e.otherId, { method: 'CASH' }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'a refund',
    op: 'AddDeposit',
    payload: (e) => deposit(e.actor.memberId, { amount: -20_000, method: 'CASH' }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: "editing the Owner's approved deposit",
    op: 'EditDeposit',
    payload: async (e) => ({ ...(await ownersDeposit(e)), amount: 300_000 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'editing their own deposit (waiting, for a Member)',
    op: 'EditDeposit',
    payload: async (e) => ({ ...(await actorsDeposit(e)), method: 'NAGAD' }),
    expect: ALL,
  },
  {
    name: "deleting the Owner's approved deposit",
    op: 'DeleteDeposit',
    payload: async (e) => ({ id: (await ownersDeposit(e)).id }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'deleting their own deposit (waiting, for a Member)',
    op: 'DeleteDeposit',
    payload: async (e) => ({ id: (await actorsDeposit(e)).id }),
    expect: ALL,
  },
  // ---- approvals ----
  {
    name: "approving a Member's bazar",
    op: 'Approve',
    payload: async (e) => ({ entity: 'COST', id: (await pendingCost(e)).id }),
    expect: MANAGERS('FORBIDDEN'),
    after: async (e, t) => {
      expect(await statusOf(t, e, 'costs', (e as Env & { lastPayload: { id: string } }).lastPayload.id)).toBe('APPROVED');
    },
  },
  {
    name: "rejecting a Member's deposit",
    op: 'Reject',
    payload: async (e) => ({ entity: 'DEPOSIT', id: (await pendingDeposit(e)).id }),
    expect: MANAGERS('FORBIDDEN'),
    after: async (e, t) => {
      expect(await statusOf(t, e, 'deposits', (e as Env & { lastPayload: { id: string } }).lastPayload.id)).toBe('REJECTED');
    },
  },
  // ---- roster ----
  {
    name: 'setting bazar duty',
    op: 'SetDuty',
    payload: (e) => ({ day: TOMORROW, memberId: e.otherId }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'clearing bazar duty',
    op: 'ClearDuty',
    payload: async (e) => {
      const d = TOMORROW + 1 + ROLES.indexOf(e.actor.role);
      expect((await e.s.owner.op(e.s.messId, 'SetDuty', { day: d, memberId: e.otherId })).status).toBe('ok');
      return { day: d, memberId: e.otherId };
    },
    expect: MANAGERS('FORBIDDEN'),
  },
  // ---- members ----
  {
    name: 'adding a member without the app',
    op: 'AddMemberWithoutApp',
    payload: () => ({ id: newId(), name: 'Bua' }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'renaming a member',
    op: 'RenameMember',
    payload: (e) => ({ memberId: e.otherId, name: 'Tanvir Bhai' }),
    expect: MANAGERS('FORBIDDEN'),
  },
  // ---- settings ----
  {
    name: 'adding a meal type',
    op: 'AddMealType',
    payload: () => ({ id: newId(), name: 'Snacks', weight: 25, cutoffDayOffset: 0, cutoffMinute: 900 }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'editing a meal type',
    op: 'EditMealType',
    payload: (e) => ({ mealTypeId: e.s.types.Breakfast, name: 'Nasta', weight: 50, cutoffDayOffset: -1, cutoffMinute: 1290, sort: 0, active: true }),
    expect: MANAGERS('FORBIDDEN'),
  },
  {
    name: 'editing mess settings',
    op: 'EditMessSettings',
    payload: () => ({ name: 'Green Mess', sharedSplit: 'BY_DAYS', monthStartDay: 1 }),
    expect: MANAGERS('FORBIDDEN'),
  },
];

describe('every op × every role', () => {
  let t: TestApp;
  let s: MessSetup;
  let otherId: string;

  beforeAll(async () => {
    t = await startApp();
    s = await makeMess(t);
    otherId = crypto.randomUUID();
    const r = await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: otherId, name: 'Tanvir' });
    expect(r.status).toBe('ok');
  });
  afterAll(() => t.close());

  it('covers every op type', async () => {
    const { OP_TYPES } = await import('../../src/ops/op-schemas.js');
    expect(new Set(CASES.map((c) => c.op))).toEqual(new Set(OP_TYPES));
  });

  for (const c of CASES) {
    for (const role of ROLES) {
      const want = c.expect[role];
      it(`${c.op}: ${c.name} — ${role} → ${want}`, async () => {
        const actor: Actor =
          role === 'OWNER'
            ? { role, client: s.owner, memberId: s.ownerMemberId }
            : role === 'MANAGER'
              ? { role, client: s.manager, memberId: s.managerMemberId }
              : { role, client: s.member, memberId: s.memberMemberId };
        const env: Env & { lastPayload?: unknown } = { s, otherId, actor };
        const payload = await c.payload(env);
        env.lastPayload = payload;
        const before = (await s.owner.sync(s.messId, 0, 2000)).next;
        const result = await actor.client.op(s.messId, c.op, payload);
        if (want === 'ok') {
          expect(result, JSON.stringify(result)).toMatchObject({ status: 'ok', version: expect.any(Number) });
          const page = await s.owner.sync(s.messId, before);
          // An allowed op is in the activity log, by the right person, with the op's version.
          const log = page.changes.activity ?? [];
          expect(log.at(-1)).toMatchObject({ actorMemberId: actor.memberId, version: result.version });
          await c.after?.(env, t);
        } else {
          expect(result, JSON.stringify(result)).toMatchObject({ status: 'refused', error: want, message: expect.any(String) });
          // A refused op writes nothing.
          const page = await s.owner.sync(s.messId, before);
          expect(page.changes).toEqual({});
        }
      });
    }
  }
});

describe('every endpoint × every role', () => {
  let t: TestApp;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());

  const pick = (s: MessSetup, role: Role) => (role === 'OWNER' ? s.owner : role === 'MANAGER' ? s.manager : s.member);

  const ENDPOINTS: { name: string; call: (s: MessSetup, c: Client) => Promise<{ status: number }>; expect: Record<Role, number> }[] = [
    { name: 'GET sync', call: (s, c) => c.get(`/v1/messes/${s.messId}/sync`), expect: { OWNER: 200, MANAGER: 200, MEMBER: 200 } },
    { name: 'POST invites', call: (s, c) => c.post(`/v1/messes/${s.messId}/invites`, {}), expect: { OWNER: 201, MANAGER: 201, MEMBER: 403 } },
    {
      name: 'POST role',
      call: (s, c) => c.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MANAGER' }),
      expect: { OWNER: 200, MANAGER: 403, MEMBER: 403 },
    },
    {
      name: 'POST owner',
      call: (s, c) => c.post(`/v1/messes/${s.messId}/owner`, { memberId: s.managerMemberId }),
      expect: { OWNER: 200, MANAGER: 403, MEMBER: 403 },
    },
    {
      name: 'DELETE member',
      call: (s, c) => c.delete(`/v1/messes/${s.messId}/members/${s.memberMemberId}`),
      expect: { OWNER: 200, MANAGER: 403, MEMBER: 403 },
    },
    { name: 'POST leave', call: (s, c) => c.post(`/v1/messes/${s.messId}/leave`), expect: { OWNER: 409, MANAGER: 200, MEMBER: 200 } },
    {
      name: 'POST ops',
      call: (s, c) => c.post(`/v1/messes/${s.messId}/ops`, { ops: [{ opId: crypto.randomUUID(), type: 'SetDuty', payload: { day: TOMORROW, memberId: s.memberMemberId } }] }),
      expect: { OWNER: 200, MANAGER: 200, MEMBER: 200 }, // the op itself is checked per role (above)
    },
  ];

  for (const e of ENDPOINTS) {
    for (const role of ROLES) {
      it(`${e.name} — ${role} → ${e.expect[role]}`, async () => {
        // A fresh mess per case keeps role changes apart.
        const s = await makeMess(t, `Mess ${e.name} ${role}`);
        expect((await e.call(s, pick(s, role))).status).toBe(e.expect[role]);
      });
    }
  }
});
