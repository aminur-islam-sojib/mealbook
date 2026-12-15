import { newId } from '../../src/common/ids.js';
import { type MessSetup, type Row, type TestApp, day, makeMess, startApp } from './harness.js';

const D = (d: number) => day(2027, 1, d);

/** The newest copy of every row, as a phone that applied the pages in order would hold. */
function latest(rows: Record<string, Row[]>): Map<string, Row> {
  const out = new Map<string, Row>();
  for (const [table, list] of Object.entries(rows)) for (const r of list) out.set(`${table}/${r.id}`, r);
  return out;
}

describe('sync', () => {
  let t: TestApp;
  let s: MessSetup;
  beforeAll(async () => {
    t = await startApp();
    s = await makeMess(t);
  });
  afterAll(() => t.close());

  it('two clients see each other’s changes', async () => {
    const a = await s.owner.syncAll(s.messId);
    const b = await s.member.syncAll(s.messId);
    expect(b.next).toBe(a.next);

    // The Member turns off tomorrow's lunch; the Owner pulls it.
    const r1 = await s.member.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(10), mealTypeId: s.types.Lunch, qty: 0 });
    const pa = await s.owner.sync(s.messId, a.next);
    expect(pa.changes.meals).toEqual([expect.objectContaining({ memberId: s.memberMemberId, day: D(10), qty: 0, updatedBy: s.memberMemberId })]);
    expect(pa.changes.activity).toEqual([expect.objectContaining({ action: 'SET_MEAL', actorMemberId: s.memberMemberId })]);
    expect(pa.next).toBe(r1.version);
    expect(pa.hasMore).toBe(false);

    // The Owner adds a bazar; the Member pulls it.
    const costId = newId();
    await s.owner.op(s.messId, 'AddCost', { id: costId, day: D(9), kind: 'BAZAR', amount: 245_000, title: 'Bazar', paidByMemberId: null });
    const pb = await s.member.sync(s.messId, b.next);
    expect(pb.changes.meals).toHaveLength(1);
    expect(pb.changes.costs).toEqual([expect.objectContaining({ id: costId, amount: 245_000, status: 'APPROVED' })]);

    // Both end with the same copy.
    const fa = latest((await s.owner.syncAll(s.messId)).rows);
    const fb = latest((await s.member.syncAll(s.messId)).rows);
    expect([...fb.entries()]).toEqual([...fa.entries()]);
  });

  it('sends rows the way phones keep them', async () => {
    const page = await s.member.sync(s.messId);
    expect(page.serverTime).toBe(t.clock.now());
    for (const m of page.changes.members!) {
      expect(m).not.toHaveProperty('userId');
      expect(typeof m.hasApp).toBe('boolean');
    }
    expect(page.changes.messes![0]).not.toHaveProperty('createdByUser');
    for (const [table, list] of Object.entries(page.changes)) {
      for (const r of list) {
        expect(typeof r.version).toBe('number');
        if (table === 'activity') {
          // The log is append only: no updatedAt or deleted, but a time.
          expect(typeof r.at).toBe('number');
        } else {
          expect(typeof r.updatedAt).toBe('number');
          expect(typeof r.deleted).toBe('boolean');
        }
      }
    }
  });

  it('pages: every change exactly once, in version order, whatever the page size', async () => {
    // Make a few hundred changes across tables.
    await s.owner.ops(s.messId, [
      ...[s.ownerMemberId, s.managerMemberId, s.memberMemberId].map((memberId) => ({
        type: 'SetMealsRange',
        payload: { memberId, fromDay: D(11), toDay: D(31), mealTypeIds: [s.types.Breakfast, s.types.Lunch, s.types.Dinner], qty: 1 },
      })),
      ...Array.from({ length: 30 }, (_, i) => ({
        type: 'AddDeposit',
        payload: { id: newId(), day: D(9), memberId: s.memberMemberId, amount: 1000 + i, method: 'CASH' },
      })),
    ]);
    const full = await s.owner.syncAll(s.messId);
    const total = Object.values(full.rows).reduce((n, l) => n + l.length, 0);
    expect(total).toBeGreaterThan(200);
    expect(full.pages).toBe(1);

    for (const size of [1, 7, 100]) {
      const paged = await s.owner.syncAll(s.messId, 0, size);
      expect(paged.pages).toBe(Math.ceil(total / size));
      expect(paged.next).toBe(full.next);
      const versions = Object.values(paged.rows)
        .flat()
        .map((r) => r.version)
        .sort((a, b) => a - b);
      expect(new Set(versions).size).toBe(versions.length);
      expect(versions).toHaveLength(total);
      expect([...latest(paged.rows).entries()]).toEqual([...latest(full.rows).entries()]);
    }
  });

  it('nothing new: empty changes, same next', async () => {
    const { next } = await s.owner.syncAll(s.messId);
    const page = await s.owner.sync(s.messId, next);
    expect(page).toEqual({ changes: {}, next, hasMore: false, serverTime: t.clock.now() });
  });

  it('changes made between pages are not missed', async () => {
    const start = (await s.owner.syncAll(s.messId)).next;
    for (let i = 0; i < 5; i++) {
      await s.member.op(s.messId, 'SetMeal', { memberId: s.memberMemberId, day: D(20 + i), mealTypeId: s.types.Dinner, qty: 2 });
    }
    // A phone reads 2 rows at a time while the Manager keeps writing.
    const seen: Row[] = [];
    let next = start;
    for (let i = 0; i < 50; i++) {
      const page = await s.owner.sync(s.messId, next, 2);
      seen.push(...Object.values(page.changes).flat());
      next = page.next;
      if (i < 3) await s.manager.op(s.messId, 'SetDuty', { day: D(20 + i), memberId: s.managerMemberId });
      if (!page.hasMore && i >= 3) break;
    }
    const all = Object.values((await s.owner.syncAll(s.messId, start)).rows).flat();
    expect(seen.map((r) => r.version).sort((a, b) => a - b)).toEqual(all.map((r) => r.version).sort((a, b) => a - b));
  });

  it("never shows another mess's rows", async () => {
    const other = await makeMess(t, 'Another Mess');
    await other.owner.op(other.messId, 'AddCost', { id: newId(), day: D(9), kind: 'BAZAR', amount: 1, title: 'Secret', paidByMemberId: null });
    const mine = await s.owner.syncAll(s.messId);
    for (const list of Object.values(mine.rows)) {
      for (const r of list) {
        if ('messId' in r) expect(r.messId).toBe(s.messId);
        else expect(r.id).toBe(s.messId);
      }
    }
    await s.owner.get(`/v1/messes/${other.messId}/sync`).expect(404);
  });

  it('checks since and limit', async () => {
    expect((await s.owner.get(`/v1/messes/${s.messId}/sync?since=-1`).expect(400)).body.error).toBe('INVALID');
    await s.owner.get(`/v1/messes/${s.messId}/sync?limit=2001`).expect(400);
    await s.owner.get(`/v1/messes/${s.messId}/sync?limit=0`).expect(400);
    await s.owner.get(`/v1/messes/${s.messId}/sync?since=abc`).expect(400);
  });
});
