import { sql } from 'drizzle-orm';
import { newId } from '../../src/common/ids.js';
import { periods } from '../../src/db/schema.js';
import { DAY, type MessSetup, type TestApp, day, dhaka, makeMess, startApp } from './harness.js';

const D = (d: number) => day(2027, 1, d);

describe('op rules', () => {
  let t: TestApp;
  let s: MessSetup;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());
  beforeEach(async () => {
    t.clock.set(dhaka(2027, 1, 9, 10, 0));
    s = await makeMess(t, `Rules ${Math.random()}`);
  });

  const meal = (memberId: string, d: number, mealTypeId: string, qty = 0, guestQty = 0) => ({ memberId, day: d, mealTypeId, qty, guestQty });
  const cost = (over: Record<string, unknown> = {}) => ({
    id: newId(),
    day: D(9),
    kind: 'BAZAR',
    amount: 100_000,
    title: 'Bazar',
    paidByMemberId: null,
    ...over,
  });

  describe('cutoffs', () => {
    it('a member can change a meal until the cutoff, not at it', async () => {
      t.clock.set(dhaka(2027, 1, 10, 8, 59) + 59_999);
      expect(await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(10), s.types.Lunch))).toMatchObject({ status: 'ok' });
      t.clock.set(dhaka(2027, 1, 10, 9, 0));
      expect(await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(10), s.types.Lunch, 1))).toMatchObject({
        status: 'refused',
        error: 'AFTER_CUTOFF',
      });
    });

    it("breakfast's cutoff is 10 PM the night before", async () => {
      t.clock.set(dhaka(2027, 1, 9, 21, 59));
      expect((await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(10), s.types.Breakfast))).status).toBe('ok');
      t.clock.set(dhaka(2027, 1, 9, 22, 0));
      expect((await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(10), s.types.Breakfast, 1))).error).toBe('AFTER_CUTOFF');
    });

    it('the Owner and Manager can fix any meal after the cutoff and after the lock', async () => {
      t.clock.set(dhaka(2027, 1, 9, 16, 0));
      await t.job.runOnce(t.clock.now());
      const r = await s.manager.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(9), s.types.Dinner, 2, 1));
      expect(r.status).toBe('ok');
      const row = (await s.owner.syncAll(s.messId)).rows.meals!.filter((m) => m.memberId === s.memberMemberId && m.day === D(9)).at(-1)!;
      expect(row).toMatchObject({ qty: 2, guestQty: 1, locked: true, weight: 100, updatedBy: s.managerMemberId });
      const log = (await s.owner.syncAll(s.messId)).rows.activity!.at(-1)!;
      expect(log).toMatchObject({ action: 'SET_MEAL', before: { qty: 1, guestQty: 0 }, after: expect.objectContaining({ qty: 2, guestQty: 1 }) });
    });

    it('a locked meal keeps its weight when the meal type changes later', async () => {
      t.clock.set(dhaka(2027, 1, 9, 16, 0));
      await t.job.runOnce(t.clock.now());
      const edit = { mealTypeId: s.types.Dinner, name: 'Dinner', weight: 150, cutoffDayOffset: 0, cutoffMinute: 960, sort: 2, active: true };
      expect((await s.owner.op(s.messId, 'EditMealType', edit)).status).toBe('ok');
      await s.owner.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(9), s.types.Dinner, 3));
      await s.owner.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(12), s.types.Dinner, 1, 1));
      const rows = (await s.owner.syncAll(s.messId)).rows.meals!;
      const last = (d: number) => rows.filter((m) => m.memberId === s.memberMemberId && m.day === d).at(-1)!;
      expect(last(D(9))).toMatchObject({ qty: 3, weight: 100, locked: true });
      expect(last(D(12))).toMatchObject({ qty: 1, guestQty: 1, weight: 150, locked: false });
    });

    it('sending the same meal again changes nothing', async () => {
      const m = meal(s.memberMemberId, D(11), s.types.Lunch, 2);
      const a = await s.member.op(s.messId, 'SetMeal', m);
      const b = await s.member.op(s.messId, 'SetMeal', m);
      expect(b.status).toBe('ok');
      expect((await s.owner.sync(s.messId, a.version)).changes).toEqual({});
    });
  });

  describe('days', () => {
    it('refuses days before the mess started or too far ahead', async () => {
      expect((await s.owner.op(s.messId, 'AddCost', cost({ day: D(1) - 1 }))).error).toBe('OUT_OF_RANGE');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ day: D(1) }))).status).toBe('ok');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ day: D(9) + 400 }))).status).toBe('ok');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ day: D(9) + 401 }))).error).toBe('OUT_OF_RANGE');
      expect((await s.owner.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(9) + 401, s.types.Lunch))).error).toBe('OUT_OF_RANGE');
    });

    it('refuses every change inside a closed month', async () => {
      // Phase 5 closes months; here December is closed by hand.
      await t.db.insert(periods).values({ id: newId(), messId: s.messId, startDay: day(2026, 12, 1), endDay: day(2026, 12, 31), status: 'CLOSED' });
      const dec = day(2026, 12, 20);
      const oldCost = cost({ day: dec });
      await t.db.execute(sql`insert into costs (id, mess_id, day, kind, amount, title, status, created_by)
        values (${oldCost.id}, ${s.messId}, ${dec}, 'BAZAR', 5000, 'Old', 'APPROVED', ${s.ownerMemberId})`);
      const pendingId = newId();
      await t.db.execute(sql`insert into deposits (id, mess_id, day, member_id, amount, method, status, created_by)
        values (${pendingId}, ${s.messId}, ${dec}, ${s.memberMemberId}, 5000, 'CASH', 'PENDING', ${s.memberMemberId})`);
      const refused = async (type: string, payload: unknown) => expect((await s.owner.op(s.messId, type, payload)).error).toBe('MONTH_CLOSED');
      // Everyone joined on 9 Jan; move the Owner's join day back so presence isn't what refuses.
      const oldId = newId();
      await t.db.execute(sql`update members set joined_day = ${day(2026, 12, 1)} where id = ${s.ownerMemberId}`);
      await refused('SetMeal', meal(s.ownerMemberId, dec, s.types.Lunch, 2));
      await refused('AddCost', cost({ day: dec }));
      await refused('EditCost', { ...oldCost, amount: 6000, note: '' });
      await refused('DeleteCost', { id: oldCost.id });
      await refused('Approve', { entity: 'DEPOSIT', id: pendingId });
      await refused('AddDeposit', { id: newId(), day: dec, memberId: s.ownerMemberId, amount: 100, method: 'CASH' });
      await refused('SetDuty', { day: dec, memberId: s.ownerMemberId });
      await refused('AddMemberWithoutApp', { id: oldId, name: 'Old', joinedDay: dec });
      // Moving an open-month cost into the closed month is refused too.
      const jan = cost();
      await s.owner.op(s.messId, 'AddCost', jan);
      await refused('EditCost', { ...jan, day: dec, note: '' });
    });

    it('a range skips closed days instead of refusing', async () => {
      await t.db.insert(periods).values({ id: newId(), messId: s.messId, startDay: day(2026, 12, 1), endDay: day(2026, 12, 31), status: 'CLOSED' });
      await t.db.execute(sql`update members set joined_day = ${day(2026, 12, 1)} where id = ${s.ownerMemberId}`);
      const r = await s.owner.op(s.messId, 'SetMealsRange', { memberId: s.ownerMemberId, fromDay: day(2026, 12, 30), toDay: D(2), mealTypeIds: [s.types.Dinner], qty: 0 });
      expect(r.status).toBe('ok');
      expect(r.skipped).toEqual([
        { day: day(2026, 12, 30), mealTypeId: s.types.Dinner, reason: 'MONTH_CLOSED' },
        { day: day(2026, 12, 31), mealTypeId: s.types.Dinner, reason: 'MONTH_CLOSED' },
      ]);
    });

    it('meals only on days the member is in the mess', async () => {
      const lateId = newId();
      await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: lateId, name: 'Late', joinedDay: D(15) });
      expect((await s.owner.op(s.messId, 'SetMeal', meal(lateId, D(14), s.types.Lunch, 1))).error).toBe('NOT_PRESENT');
      expect((await s.owner.op(s.messId, 'SetMeal', meal(lateId, D(15), s.types.Lunch, 1))).status).toBe('ok');
      expect((await s.owner.op(s.messId, 'SetDuty', { day: D(14), memberId: lateId })).error).toBe('NOT_PRESENT');
    });
  });

  describe('off from … to …', () => {
    it('turns meals off for many days, skipping what can no longer change', async () => {
      await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(12), s.types.Dinner, 1, 2));
      const r = await s.member.op(s.messId, 'SetMealsRange', {
        memberId: s.memberMemberId,
        fromDay: D(9),
        toDay: D(15),
        mealTypeIds: [s.types.Lunch, s.types.Dinner],
        qty: 0,
      });
      // 9 Jan lunch is past its 9:00 cutoff; everything else changes.
      expect(r).toMatchObject({ status: 'ok', skipped: [{ day: D(9), mealTypeId: s.types.Lunch, reason: 'AFTER_CUTOFF' }] });
      const rows = (await s.owner.syncAll(s.messId)).rows.meals!;
      const latest = new Map(rows.map((m) => [m.id, m]));
      const mine = [...latest.values()].filter((m) => m.memberId === s.memberMemberId);
      expect(mine).toHaveLength(13);
      expect(mine.every((m) => m.qty === 0 && m.guestQty === 0)).toBe(true);
      expect((await s.owner.syncAll(s.messId)).rows.activity!.at(-1)).toMatchObject({
        action: 'SET_MEALS_RANGE',
        after: expect.objectContaining({ changed: 13, skipped: 1 }),
      });
    });

    it('turning meals back on keeps guest meals', async () => {
      await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(12), s.types.Dinner, 1, 2));
      await s.member.op(s.messId, 'SetMealsRange', { memberId: s.memberMemberId, fromDay: D(12), toDay: D(13), mealTypeIds: [s.types.Dinner], qty: 1 });
      const rows = (await s.owner.syncAll(s.messId)).rows.meals!;
      const last = (d: number) => rows.filter((m) => m.memberId === s.memberMemberId && m.day === d).at(-1)!;
      expect(last(D(12))).toMatchObject({ qty: 1, guestQty: 2 });
      expect(last(D(13))).toMatchObject({ qty: 1, guestQty: 0 });
    });

    it('checks the range', async () => {
      const base = { memberId: s.memberMemberId, mealTypeIds: [s.types.Lunch], qty: 0 };
      expect((await s.member.op(s.messId, 'SetMealsRange', { ...base, fromDay: D(12), toDay: D(11) })).error).toBe('INVALID');
      expect((await s.member.op(s.messId, 'SetMealsRange', { ...base, fromDay: D(10), toDay: D(10) + 62 })).error).toBe('INVALID');
      expect((await s.member.op(s.messId, 'SetMealsRange', { ...base, fromDay: D(10), toDay: D(10) + 61 })).status).toBe('ok');
      expect((await s.member.op(s.messId, 'SetMealsRange', { ...base, fromDay: D(10), toDay: D(11), mealTypeIds: [newId()] })).error).toBe('NOT_FOUND');
    });
  });

  describe('meal types', () => {
    it('a meal type that is off takes no new meals', async () => {
      const off = { mealTypeId: s.types.Breakfast, name: 'Breakfast', weight: 50, cutoffDayOffset: -1, cutoffMinute: 1320, sort: 0, active: false };
      expect((await s.owner.op(s.messId, 'EditMealType', off)).status).toBe('ok');
      expect((await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(12), s.types.Breakfast, 1))).error).toBe('MEAL_TYPE_OFF');
      const r = await s.member.op(s.messId, 'SetMealsRange', { memberId: s.memberMemberId, fromDay: D(12), toDay: D(12), mealTypeIds: [s.types.Breakfast], qty: 1 });
      expect(r.skipped).toEqual([{ day: D(12), mealTypeId: s.types.Breakfast, reason: 'MEAL_TYPE_OFF' }]);
    });

    it('keeps at least one and at most six meal types on', async () => {
      const types = Object.entries(s.types);
      for (const [name, id] of types.slice(0, 2)) {
        const r = await s.owner.op(s.messId, 'EditMealType', { mealTypeId: id, name, weight: 100, cutoffDayOffset: 0, cutoffMinute: 540, sort: 0, active: false });
        expect(r.status).toBe('ok');
      }
      const [lastName, lastId] = types[2]!;
      const r = await s.owner.op(s.messId, 'EditMealType', { mealTypeId: lastId, name: lastName, weight: 100, cutoffDayOffset: 0, cutoffMinute: 540, sort: 0, active: false });
      expect(r.error).toBe('INVALID');
      for (let i = 0; i < 5; i++) {
        expect((await s.owner.op(s.messId, 'AddMealType', { id: newId(), name: `T${i}`, weight: 50, cutoffDayOffset: 0, cutoffMinute: 600 })).status).toBe('ok');
      }
      expect((await s.owner.op(s.messId, 'AddMealType', { id: newId(), name: 'T6', weight: 50, cutoffDayOffset: 0, cutoffMinute: 600 })).error).toBe('INVALID');
    });

    it('a new meal type gets a default of 1 for every current member', async () => {
      const id = newId();
      await s.manager.op(s.messId, 'AddMealType', { id, name: 'Snacks', weight: 25, cutoffDayOffset: 0, cutoffMinute: 900 });
      const page = await s.owner.syncAll(s.messId);
      expect(page.rows.mealDefaults!.filter((d) => d.mealTypeId === id).map((d) => d.qty)).toEqual([1, 1, 1]);
      expect(page.rows.mealTypes!.find((x) => x.id === id)).toMatchObject({ sort: 3, active: true, lockFromDay: D(9) });
    });
  });

  describe('money rules', () => {
    it('a personal cost names one member; other kinds name none', async () => {
      expect((await s.owner.op(s.messId, 'AddCost', cost({ kind: 'PERSONAL' }))).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ chargedMemberId: s.memberMemberId }))).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ kind: 'SHARED', title: 'Rent', amount: 2_000_000 }))).status).toBe('ok');
    });

    it('checks the people and amounts named', async () => {
      expect((await s.owner.op(s.messId, 'AddCost', cost({ paidByMemberId: newId() }))).error).toBe('NOT_FOUND');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ amount: 0 }))).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ amount: 10_000_000_001 }))).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddDeposit', { id: newId(), day: D(9), memberId: s.memberMemberId, amount: 0, method: 'CASH' })).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddDeposit', { id: newId(), day: D(9), memberId: s.memberMemberId, amount: 100, method: 'PAYPAL' })).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ title: 'x'.repeat(61) }))).error).toBe('INVALID');
      expect((await s.owner.op(s.messId, 'AddCost', cost({ note: 'x'.repeat(201) }))).error).toBe('INVALID');
    });

    it('a member changes their entry only while it waits', async () => {
      const c = cost({ paidByMemberId: s.memberMemberId });
      await s.member.op(s.messId, 'AddCost', c);
      expect((await s.member.op(s.messId, 'EditCost', { ...c, amount: 120_000 })).status).toBe('ok');
      expect((await s.manager.op(s.messId, 'Approve', { entity: 'COST', id: c.id })).status).toBe('ok');
      expect((await s.member.op(s.messId, 'EditCost', { ...c, amount: 130_000 })).error).toBe('NOT_PENDING');
      expect((await s.member.op(s.messId, 'DeleteCost', { id: c.id })).error).toBe('NOT_PENDING');
      expect((await s.manager.op(s.messId, 'Approve', { entity: 'COST', id: c.id })).error).toBe('NOT_PENDING');
      expect((await s.manager.op(s.messId, 'Reject', { entity: 'COST', id: c.id })).error).toBe('NOT_PENDING');
      // The Manager still can, and the entry stays approved.
      expect((await s.manager.op(s.messId, 'EditCost', { ...c, amount: 125_000 })).status).toBe('ok');
      const row = (await s.owner.syncAll(s.messId)).rows.costs!.at(-1)!;
      expect(row).toMatchObject({ amount: 125_000, status: 'APPROVED', createdBy: s.memberMemberId, updatedBy: s.managerMemberId });
    });

    it("a member can't edit someone else's waiting entry", async () => {
      const otherClient = await t.signIn('Other');
      const inv = await s.owner.post(`/v1/messes/${s.messId}/invites`, {});
      const joined = await otherClient.post('/v1/join', { code: inv.body.code });
      const d = { id: newId(), day: D(9), memberId: joined.body.memberId, amount: 50_000, method: 'NAGAD', note: '' };
      await otherClient.op(s.messId, 'AddDeposit', d);
      expect((await s.member.op(s.messId, 'EditDeposit', { ...d, amount: 1 })).error).toBe('FORBIDDEN');
      expect((await s.member.op(s.messId, 'DeleteDeposit', { id: d.id })).error).toBe('FORBIDDEN');
    });

    it('keeps the before and after of an edit in the activity log', async () => {
      const c = cost();
      await s.owner.op(s.messId, 'AddCost', c);
      await s.manager.op(s.messId, 'EditCost', { ...c, amount: 150_000, title: 'Fish' });
      const log = (await s.owner.syncAll(s.messId)).rows.activity!.at(-1)!;
      expect(log).toMatchObject({
        action: 'EDIT_COST',
        entity: 'cost',
        entityId: c.id,
        actorMemberId: s.managerMemberId,
        before: expect.objectContaining({ amount: 100_000, title: 'Bazar' }),
        after: expect.objectContaining({ amount: 150_000, title: 'Fish' }),
      });
    });

    it('deleted entries are gone for good', async () => {
      const c = cost();
      await s.owner.op(s.messId, 'AddCost', c);
      await s.owner.op(s.messId, 'DeleteCost', { id: c.id });
      expect((await s.owner.op(s.messId, 'EditCost', c)).error).toBe('NOT_FOUND');
      expect((await s.owner.op(s.messId, 'DeleteCost', { id: c.id })).error).toBe('NOT_FOUND');
      expect((await s.owner.op(s.messId, 'AddCost', c)).error).toBe('CONFLICT');
    });
  });

  describe('sending ops', () => {
    it('the same op sent twice is applied once and answered the same', async () => {
      const opId = newId();
      const c = cost();
      const a = await s.owner.op(s.messId, 'AddCost', c, opId);
      const b = await s.owner.op(s.messId, 'AddCost', c, opId);
      expect(b).toEqual(a);
      const adds = (await s.owner.syncAll(s.messId)).rows.activity!.filter((x) => x.action === 'ADD_COST');
      expect(adds).toHaveLength(1);
    });

    it('a refusal sent again stays a refusal, even when the op would now pass', async () => {
      const opId = newId();
      const lunch = meal(s.memberMemberId, D(10), s.types.Lunch, 1);
      t.clock.set(dhaka(2027, 1, 10, 9, 30));
      expect((await s.member.op(s.messId, 'SetMeal', lunch, opId)).error).toBe('AFTER_CUTOFF');
      t.clock.set(dhaka(2027, 1, 9, 10, 0));
      expect((await s.member.op(s.messId, 'SetMeal', lunch, opId)).error).toBe('AFTER_CUTOFF');
    });

    it('an op id belongs to the person who used it first', async () => {
      const opId = newId();
      await s.member.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(11), s.types.Lunch), opId);
      const r = await s.manager.op(s.messId, 'SetMeal', meal(s.managerMemberId, D(11), s.types.Lunch), opId);
      expect(r).toMatchObject({ status: 'refused', error: 'OP_ID_REUSED' });
    });

    it('applies a batch in order, each op on its own', async () => {
      const c = cost();
      const results = await s.owner.ops(s.messId, [
        { type: 'AddCost', payload: c },
        { type: 'EditCost', payload: { ...c, amount: 200_000 } },
        { type: 'SetMeal', payload: meal(newId(), D(11), s.types.Lunch) },
        { type: 'NoSuchOp', payload: {} },
        { type: 'AddCost', payload: { ...c, id: 'not-a-uuid' } },
        { type: 'DeleteCost', payload: { id: c.id } },
      ]);
      expect(results.map((r) => r.status === 'ok' || r.error)).toEqual([true, true, 'NOT_FOUND', 'INVALID', 'INVALID', true]);
      expect(results[3]!.message).toMatch(/NoSuchOp/);
      expect(results[4]!.message).toMatch(/id/);
      const versions = results.filter((r) => r.status === 'ok').map((r) => r.version!);
      expect(versions).toEqual([...versions].sort((a, b) => a - b));
    });

    it('checks the envelope as a whole', async () => {
      const post = (body: object) => s.owner.post(`/v1/messes/${s.messId}/ops`, body);
      expect((await post({}).expect(400)).body.error).toBe('INVALID');
      await post({ ops: [] }).expect(400);
      await post({ ops: [{ type: 'SetMeal', payload: {} }] }).expect(400);
      const many = Array.from({ length: 201 }, () => ({ opId: newId(), type: 'SetDuty', payload: {} }));
      await post({ ops: many }).expect(400);
      const ok = Array.from({ length: 200 }, () => ({ opId: newId(), type: 'SetDuty', payload: { day: D(12), memberId: s.memberMemberId } }));
      const res = await post({ ops: ok }).expect(200);
      expect(res.body.results).toHaveLength(200);
    });

    it("ops for a member of another mess are refused as not found", async () => {
      const other = await makeMess(t, 'Other Mess');
      expect((await s.owner.op(s.messId, 'SetMeal', meal(other.memberMemberId, D(11), s.types.Lunch))).error).toBe('NOT_FOUND');
      expect((await s.owner.op(s.messId, 'SetMeal', meal(s.memberMemberId, D(11), other.types.Lunch))).error).toBe('NOT_FOUND');
      expect((await s.owner.op(s.messId, 'RenameMember', { memberId: other.ownerMemberId, name: 'X' })).error).toBe('NOT_FOUND');
    });

    it('someone who left can no longer send ops', async () => {
      await s.member.post(`/v1/messes/${s.messId}/leave`).expect(200);
      t.clock.advance(DAY);
      await s.member.post(`/v1/messes/${s.messId}/ops`, { ops: [{ opId: newId(), type: 'SetDuty', payload: {} }] }).expect(404);
    });

    it("an op's version is the newest row it wrote", async () => {
      const before = (await s.owner.sync(s.messId)).next;
      const r = await s.owner.op(s.messId, 'AddCost', cost());
      const page = await s.owner.sync(s.messId, before);
      expect(page.next).toBe(r.version);
    });
  });
});
