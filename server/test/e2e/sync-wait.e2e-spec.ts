import { messEvents } from '../../src/db/mess-events.js';
import { type MessSetup, type SyncPage, type TestApp, day, makeMess, startApp } from './harness.js';

// GET /sync?wait=N: the long poll that brings a change to the other phones in about a second.
const D = (d: number) => day(2027, 1, d);

describe('sync with wait (long poll)', () => {
  let t: TestApp;
  let s: MessSetup;
  let other: MessSetup;
  beforeAll(async () => {
    t = await startApp();
    s = await makeMess(t);
    other = await makeMess(t, 'Other Mess');
  });
  afterAll(() => t.close());

  /** Starts a waiting sync now; resolves with the page and how long it took. */
  function waitFor(messId: string, since: number, wait: number): Promise<{ page: SyncPage; ms: number; status: number }> {
    const started = Date.now();
    return s.member
      .get(`/v1/messes/${messId}/sync?since=${since}&wait=${wait}`)
      .then((res) => ({ page: res.body as SyncPage, ms: Date.now() - started, status: res.status }));
  }

  const until = async (check: () => boolean): Promise<void> => {
    for (let i = 0; i < 200 && !check(); i++) await new Promise((r) => setTimeout(r, 10));
  };

  it('answers at once when there is something new', async () => {
    const r = await waitFor(s.messId, 0, 20);
    expect(r.status).toBe(200);
    expect(r.page.changes.members).toHaveLength(3);
    expect(r.ms).toBeLessThan(1000);
  });

  it('wakes as soon as another member writes, and sends that change', async () => {
    const { next } = await s.member.syncAll(s.messId);
    const waiting = waitFor(s.messId, next, 20);
    await until(() => messEvents.waiting(s.messId) === 1);
    expect(messEvents.waiting(s.messId)).toBe(1);

    const r1 = await s.owner.op(s.messId, 'RenameMember', { memberId: s.memberMemberId, name: 'Sajib Hasan' });
    const r = await waiting;
    expect(r.ms).toBeLessThan(2000);
    expect(r.page.changes.members).toEqual([expect.objectContaining({ id: s.memberMemberId, name: 'Sajib Hasan' })]);
    expect(r.page.next).toBe(r1.version);
    expect(messEvents.waiting(s.messId)).toBe(0);
  });

  it('is woken by plain endpoints and the lock job too', async () => {
    let { next } = await s.member.syncAll(s.messId);
    let waiting = waitFor(s.messId, next, 20);
    await until(() => messEvents.waiting(s.messId) === 1);
    // Making an invite writes nothing phones copy: the request keeps waiting through it.
    const invite = await s.owner.post(`/v1/messes/${s.messId}/invites`, {});
    expect(invite.status).toBe(201);
    const late = await t.signIn('Tanvir');
    expect((await late.post('/v1/join', { code: invite.body.code })).status).toBe(200);
    let r = await waiting;
    expect(r.ms).toBeLessThan(2000);
    expect(r.page.changes.members!.some((m) => m.name === 'Tanvir')).toBe(true);

    ({ next } = await s.member.syncAll(s.messId));
    waiting = waitFor(s.messId, next, 20);
    await until(() => messEvents.waiting(s.messId) === 1);
    await t.job.runOnce(Date.UTC(2027, 0, 10, 6)); // noon in Dhaka on 10 Jan: breakfast and lunch lock
    r = await waiting;
    expect(r.ms).toBeLessThan(2000);
    expect(r.page.changes.mealLocks?.length).toBeGreaterThan(0);
    expect(r.page.changes.mealLocks!.every((l) => l.day === D(10))).toBe(true);
  });

  it('gives up after the wait with an empty page', async () => {
    const { next } = await s.member.syncAll(s.messId);
    const r = await waitFor(s.messId, next, 1);
    expect(r.status).toBe(200);
    expect(r.page).toEqual({ changes: {}, next, hasMore: false, serverTime: t.clock.now() });
    expect(r.ms).toBeGreaterThanOrEqual(950);
    expect(r.ms).toBeLessThan(2500);
    expect(messEvents.waiting(s.messId)).toBe(0);
  });

  it('is not woken by another mess', async () => {
    const { next } = await s.member.syncAll(s.messId);
    const waiting = waitFor(s.messId, next, 1);
    await until(() => messEvents.waiting(s.messId) === 1);
    await other.owner.op(other.messId, 'RenameMember', { memberId: other.memberMemberId, name: 'Someone else' });
    const r = await waiting;
    expect(r.page.changes).toEqual({});
    expect(r.ms).toBeGreaterThanOrEqual(950);
  });

  it('refuses a wait longer than 25 seconds', async () => {
    const res = await s.member.get(`/v1/messes/${s.messId}/sync?since=0&wait=26`);
    expect(res.status).toBe(400);
    expect(res.body.error).toBe('INVALID');
  });

  it('still checks membership before waiting', async () => {
    const res = await other.member.get(`/v1/messes/${s.messId}/sync?since=0&wait=5`);
    expect(res.status).toBe(404);
    expect(messEvents.waiting(s.messId)).toBe(0);
  });
});
