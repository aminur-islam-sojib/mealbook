import { sql } from 'drizzle-orm';
import { DAY, type TestApp, day, dhaka, makeMess, startApp } from './harness.js';

describe('messes, invites, join, roles', () => {
  let t: TestApp;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());
  beforeEach(() => t.clock.set(dhaka(2027, 1, 9, 10, 0)));

  it('creates a mess: meal types from the preset, the Owner, defaults and the open month', async () => {
    const owner = await t.signIn('Rahim');
    const res = await owner.post('/v1/messes', { name: '  Green Mess ' }).expect(201);
    expect(res.body).toEqual({ id: expect.any(String), name: 'Green Mess', memberId: expect.any(String), role: 'OWNER' });
    const page = await owner.sync(res.body.id);
    expect(page.changes.messes).toEqual([
      expect.objectContaining({ id: res.body.id, name: 'Green Mess', sharedSplit: 'EQUAL', monthStartDay: 1, deleted: false }),
    ]);
    const types = page.changes.mealTypes!.map((x) => [x.name, x.weight, x.cutoffDayOffset, x.cutoffMinute, x.sort, x.lockFromDay]);
    // Created at 10:00 on 9 Jan: today's breakfast and lunch cutoffs have passed, dinner's hasn't.
    expect(types).toEqual([
      ['Breakfast', 50, -1, 1320, 0, day(2027, 1, 10)],
      ['Lunch', 100, 0, 540, 1, day(2027, 1, 10)],
      ['Dinner', 100, 0, 960, 2, day(2027, 1, 9)],
    ]);
    expect(page.changes.members).toEqual([
      expect.objectContaining({ id: res.body.memberId, name: 'Rahim', role: 'OWNER', hasApp: true, joinedDay: day(2027, 1, 9), leftDay: null }),
    ]);
    expect(page.changes.members![0]).not.toHaveProperty('userId');
    expect(page.changes.mealDefaults!.map((d) => d.qty)).toEqual([1, 1, 1]);
    expect(page.changes.periods).toEqual([
      expect.objectContaining({ startDay: day(2027, 1, 1), endDay: day(2027, 1, 31), status: 'OPEN' }),
    ]);
    expect(page.changes.activity!.map((a) => a.action)).toEqual(['CREATE_MESS']);
    const me = await owner.get('/v1/me').expect(200);
    expect(me.body.messes).toEqual([res.body]);
  });

  it('has presets in English and Bangla, and a month start day', async () => {
    const owner = await t.signIn('Preset');
    const two = await owner.post('/v1/messes', { name: 'Two', preset: 'TWO_MEALS', lang: 'bn' }).expect(201);
    expect((await owner.sync(two.body.id)).changes.mealTypes!.map((x) => x.name)).toEqual(['দুপুর', 'রাত']);
    const ram = await owner.post('/v1/messes', { name: 'Ramadan', preset: 'RAMADAN', monthStartDay: 5, sharedSplit: 'BY_DAYS' }).expect(201);
    const page = await owner.sync(ram.body.id);
    expect(page.changes.mealTypes!.map((x) => [x.name, x.weight])).toEqual([
      ['Sehri', 100],
      ['Iftar', 50],
      ['Dinner', 100],
    ]);
    expect(page.changes.periods![0]).toMatchObject({ startDay: day(2027, 1, 5), endDay: day(2027, 2, 4) });
    expect(page.changes.messes![0]).toMatchObject({ sharedSplit: 'BY_DAYS', monthStartDay: 5 });
  });

  it('creating with an id is safe to send twice; someone else can not reuse it', async () => {
    const owner = await t.signIn('Idem');
    const id = crypto.randomUUID();
    const a = await owner.post('/v1/messes', { id, name: 'Same' }).expect(201);
    const b = await owner.post('/v1/messes', { id, name: 'Same' }).expect(201);
    expect(b.body).toEqual(a.body);
    const other = await t.signIn('Other');
    expect((await other.post('/v1/messes', { id, name: 'Same' }).expect(409)).body.error).toBe('CONFLICT');
    const rows = await t.db.execute(sql`select count(*)::int as n from members where mess_id = ${id}`);
    expect(rows.rows[0]).toEqual({ n: 1 });
  });

  it('checks the create body', async () => {
    const owner = await t.signIn('Bad');
    for (const body of [{}, { name: '' }, { name: 'X', monthStartDay: 29 }, { name: 'X', preset: 'FOUR' }, { name: 'X', id: 'nope' }]) {
      const res = await owner.post('/v1/messes', body).expect(400);
      expect(res.body.error).toBe('INVALID');
    }
  });

  it('hides messes from people who are not in them', async () => {
    const s = await makeMess(t);
    const stranger = await t.signIn('Stranger');
    expect((await stranger.get(`/v1/messes/${s.messId}/sync`).expect(404)).body.error).toBe('NOT_FOUND');
    await stranger.get(`/v1/messes/${crypto.randomUUID()}/sync`).expect(404);
    await stranger.get('/v1/messes/not-a-uuid/sync').expect(404);
    await stranger.post(`/v1/messes/${s.messId}/invites`, {}).expect(404);
  });

  it('makes invite codes (Owner and Manager only)', async () => {
    const s = await makeMess(t);
    const res = await s.manager.post(`/v1/messes/${s.messId}/invites`, {}).expect(201);
    expect(res.body).toEqual({ code: expect.stringMatching(/^[2-9A-HJKMNP-Z]{8}$/), expiresAt: t.clock.now() + 7 * DAY, claimMemberId: null, usesLeft: 50 });
    expect((await s.member.post(`/v1/messes/${s.messId}/invites`, {}).expect(403)).body.error).toBe('FORBIDDEN');
  });

  it('joins with a code: once, case and dashes ignored, not after 7 days', async () => {
    const s = await makeMess(t);
    const inv = await s.owner.post(`/v1/messes/${s.messId}/invites`, {}).expect(201);
    const tanvir = await t.signIn('Tanvir');
    const code: string = inv.body.code;
    const loose = `${code.slice(0, 4).toLowerCase()}-${code.slice(4)}`;
    const a = await tanvir.post('/v1/join', { code: loose }).expect(200);
    expect(a.body).toEqual({ id: s.messId, name: 'Green Mess', memberId: expect.any(String), role: 'MEMBER' });
    const b = await tanvir.post('/v1/join', { code }).expect(200);
    expect(b.body.memberId).toBe(a.body.memberId);
    const uses = await t.db.execute<{ uses_left: number }>(sql`select uses_left from invites where code = ${code}`);
    expect(uses.rows[0]!.uses_left).toBe(49);
    const page = await tanvir.sync(s.messId);
    expect(page.changes.mealDefaults!.filter((d) => d.memberId === a.body.memberId)).toHaveLength(3);
    expect(page.changes.activity!.map((x) => x.action)).toContain('JOIN');

    t.clock.advance(7 * DAY + 1);
    const late = await t.signIn('Late');
    expect((await late.post('/v1/join', { code }).expect(404)).body.error).toBe('NOT_FOUND');
    await late.post('/v1/join', { code: 'ZZZZZZZZ' }).expect(404);
  });

  it('claims a member without the app with a code made for them', async () => {
    const s = await makeMess(t);
    const nadimId = crypto.randomUUID();
    expect(await s.manager.op(s.messId, 'AddMemberWithoutApp', { id: nadimId, name: 'Nadim' })).toMatchObject({ status: 'ok' });
    const inv = await s.manager.post(`/v1/messes/${s.messId}/invites`, { claimMemberId: nadimId }).expect(201);
    expect(inv.body).toMatchObject({ claimMemberId: nadimId, usesLeft: 1 });
    const nadim = await t.signIn('Nadim Hasan');
    const res = await nadim.post('/v1/join', { code: inv.body.code }).expect(200);
    expect(res.body).toMatchObject({ memberId: nadimId, role: 'MEMBER' });
    const member = (await nadim.sync(s.messId)).changes.members!.find((m) => m.id === nadimId);
    expect(member).toMatchObject({ name: 'Nadim', hasApp: true });
    // Used up, and a member with the app can't get a claim code.
    await (await t.signIn('Copy')).post('/v1/join', { code: inv.body.code }).expect(404);
    expect((await s.owner.post(`/v1/messes/${s.messId}/invites`, { claimMemberId: nadimId }).expect(409)).body.error).toBe('CONFLICT');
    await s.owner.post(`/v1/messes/${s.messId}/invites`, { claimMemberId: crypto.randomUUID() }).expect(404);
  });

  it('a mess holds at most 50 members', async () => {
    const s = await makeMess(t);
    const ops = Array.from({ length: 47 }, (_, i) => ({ type: 'AddMemberWithoutApp', payload: { id: crypto.randomUUID(), name: `Member ${i + 4}` } }));
    const results = await s.owner.ops(s.messId, ops);
    expect(results.every((r) => r.status === 'ok')).toBe(true);
    const extra = await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: crypto.randomUUID(), name: 'One too many' });
    expect(extra).toMatchObject({ status: 'refused', error: 'MESS_FULL' });
    const inv = await s.owner.post(`/v1/messes/${s.messId}/invites`, {}).expect(201);
    const res = await (await t.signIn('Full')).post('/v1/join', { code: inv.body.code }).expect(409);
    expect(res.body.error).toBe('MESS_FULL');
  });

  it('the Owner sets the Manager; the old Manager becomes a Member', async () => {
    const s = await makeMess(t);
    const roles = async () =>
      Object.fromEntries((await s.owner.sync(s.messId)).changes.members!.map((m) => [m.id, m.role]));
    await s.owner.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MANAGER' }).expect(200, {
      memberId: s.memberMemberId,
      role: 'MANAGER',
    });
    expect(await roles()).toEqual({ [s.ownerMemberId]: 'OWNER', [s.managerMemberId]: 'MEMBER', [s.memberMemberId]: 'MANAGER' });
    await s.owner.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MEMBER' }).expect(200);
    expect(Object.values(await roles()).filter((r) => r === 'MANAGER')).toHaveLength(0);

    const noApp = crypto.randomUUID();
    await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: noApp, name: 'No App' });
    expect((await s.owner.post(`/v1/messes/${s.messId}/members/${noApp}/role`, { role: 'MANAGER' }).expect(409)).body.error).toBe('NEEDS_ACCOUNT');
    expect((await s.owner.post(`/v1/messes/${s.messId}/members/${s.ownerMemberId}/role`, { role: 'MEMBER' }).expect(400)).body.error).toBe('INVALID');
    await s.owner.post(`/v1/messes/${s.messId}/members/${crypto.randomUUID()}/role`, { role: 'MEMBER' }).expect(404);
    await s.owner.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'OWNER' }).expect(400);
    // Only the Owner.
    await s.member.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MANAGER' }).expect(403);
  });

  it('the Owner hands over ownership and becomes a Member', async () => {
    const s = await makeMess(t);
    const noApp = crypto.randomUUID();
    await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: noApp, name: 'No App' });
    expect((await s.owner.post(`/v1/messes/${s.messId}/owner`, { memberId: noApp }).expect(409)).body.error).toBe('NEEDS_ACCOUNT');
    expect((await s.owner.post(`/v1/messes/${s.messId}/owner`, { memberId: s.ownerMemberId }).expect(400)).body.error).toBe('INVALID');
    await s.manager.post(`/v1/messes/${s.messId}/owner`, { memberId: s.managerMemberId }).expect(403);
    await s.owner.post(`/v1/messes/${s.messId}/owner`, { memberId: s.managerMemberId }).expect(200, { ownerMemberId: s.managerMemberId });
    const members = (await s.owner.sync(s.messId)).changes.members!;
    expect(members.find((m) => m.id === s.ownerMemberId)!.role).toBe('MEMBER');
    expect(members.find((m) => m.id === s.managerMemberId)!.role).toBe('OWNER');
    await s.owner.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MANAGER' }).expect(403);
    await s.manager.post(`/v1/messes/${s.messId}/members/${s.memberMemberId}/role`, { role: 'MANAGER' }).expect(200);
  });

  it('the Owner removes a member from a date: history stays, later meals go', async () => {
    const s = await makeMess(t);
    // Sajib turns on guests for the next days, then is removed from tomorrow on (last day: today).
    const r = await s.member.op(s.messId, 'SetMealsRange', {
      memberId: s.memberMemberId,
      fromDay: day(2027, 1, 9),
      toDay: day(2027, 1, 12),
      mealTypeIds: [s.types.Dinner],
      qty: 2,
    });
    expect(r.status).toBe('ok');
    await s.owner.op(s.messId, 'SetDuty', { day: day(2027, 1, 11), memberId: s.memberMemberId });
    const before = (await s.owner.sync(s.messId)).next;
    await s.manager.delete(`/v1/messes/${s.messId}/members/${s.memberMemberId}`).expect(403);
    await s.owner.delete(`/v1/messes/${s.messId}/members/${s.ownerMemberId}`).expect(400);
    await s.owner.delete(`/v1/messes/${s.messId}/members/${s.memberMemberId}?lastDay=${day(2026, 12, 1)}`).expect(400);
    await s.owner.delete(`/v1/messes/${s.messId}/members/${s.memberMemberId}`).expect(200, { memberId: s.memberMemberId, lastDay: day(2027, 1, 9) });
    const page = await s.owner.sync(s.messId, before);
    expect(page.changes.members).toEqual([expect.objectContaining({ id: s.memberMemberId, leftDay: day(2027, 1, 9) })]);
    expect(page.changes.meals!.map((m) => [m.day, m.deleted])).toEqual([
      [day(2027, 1, 10), true],
      [day(2027, 1, 11), true],
      [day(2027, 1, 12), true],
    ]);
    expect(page.changes.duties).toEqual([expect.objectContaining({ deleted: true })]);
    // Still in the mess today; gone tomorrow.
    await s.member.get(`/v1/messes/${s.messId}/sync`).expect(200);
    t.clock.advance(DAY);
    await s.member.get(`/v1/messes/${s.messId}/sync`).expect(404);
    expect((await s.member.get('/v1/me')).body.messes).toEqual([]);
  });

  it('removing the Manager also ends their Manager role', async () => {
    const s = await makeMess(t);
    await s.owner.delete(`/v1/messes/${s.messId}/members/${s.managerMemberId}?lastDay=${day(2027, 1, 20)}`).expect(200);
    const m = (await s.owner.sync(s.messId)).changes.members!.find((x) => x.id === s.managerMemberId)!;
    expect(m).toMatchObject({ role: 'MEMBER', leftDay: day(2027, 1, 20) });
  });

  it('members leave; the Owner must hand over first', async () => {
    const s = await makeMess(t);
    expect((await s.owner.post(`/v1/messes/${s.messId}/leave`).expect(409)).body.error).toBe('OWNER_MUST_TRANSFER');
    await s.member.post(`/v1/messes/${s.messId}/leave`).expect(200, { memberId: s.memberMemberId, lastDay: day(2027, 1, 9) });
    await s.manager.post(`/v1/messes/${s.messId}/leave`).expect(200);
    const members = (await s.owner.sync(s.messId)).changes.members!;
    expect(members.find((m) => m.id === s.managerMemberId)).toMatchObject({ role: 'MEMBER', leftDay: day(2027, 1, 9) });
    t.clock.advance(DAY);
    await s.member.post(`/v1/messes/${s.messId}/leave`).expect(404);
  });

  it('a person who left can join again with a new code (a new member row)', async () => {
    const s = await makeMess(t);
    await s.member.post(`/v1/messes/${s.messId}/leave`).expect(200);
    t.clock.advance(DAY);
    const inv = await s.owner.post(`/v1/messes/${s.messId}/invites`, {}).expect(201);
    const res = await s.member.post('/v1/join', { code: inv.body.code }).expect(200);
    expect(res.body.memberId).not.toBe(s.memberMemberId);
  });

  it('deleting an account: the Manager becomes Owner; the person stays as a member without the app', async () => {
    const s = await makeMess(t);
    await s.owner.delete('/v1/me').expect(200, { ok: true });
    await s.owner.get('/v1/me').expect(401);
    const members = (await s.manager.sync(s.messId)).changes.members!;
    expect(members.find((m) => m.id === s.ownerMemberId)).toMatchObject({ role: 'MEMBER', hasApp: false, name: 'Rahim', leftDay: null });
    expect(members.find((m) => m.id === s.managerMemberId)).toMatchObject({ role: 'OWNER' });
    const user = await t.db.execute(sql`select google_sub, email, photo_url, name, deleted_at is not null as gone from users where id = ${s.owner.userId}`);
    expect(user.rows[0]).toEqual({ google_sub: null, email: null, photo_url: null, name: 'Deleted user', gone: true });
    const left = await t.db.execute(sql`select count(*)::int as n from sessions where user_id = ${s.owner.userId}`);
    expect(left.rows[0]).toEqual({ n: 0 });
  });

  it('deleting an account with no Manager: the longest-standing member with the app becomes Owner', async () => {
    const s = await makeMess(t);
    await s.owner.post(`/v1/messes/${s.messId}/members/${s.managerMemberId}/role`, { role: 'MEMBER' }).expect(200);
    await s.owner.op(s.messId, 'AddMemberWithoutApp', { id: crypto.randomUUID(), name: 'Old Timer', joinedDay: day(2027, 1, 2) });
    await s.owner.delete('/v1/me').expect(200);
    const members = (await s.manager.sync(s.messId)).changes.members!;
    // Karim and Sajib joined the same day; Old Timer joined earlier but has no app.
    const owner = members.find((m) => m.role === 'OWNER')!;
    expect([s.managerMemberId, s.memberMemberId]).toContain(owner.id);
    expect(owner.hasApp).toBe(true);
  });

  it('deleting the account of a mess-alone Owner keeps the mess and its numbers', async () => {
    const solo = await t.signIn('Solo');
    const mess = await solo.post('/v1/messes', { name: 'Solo Mess' }).expect(201);
    await solo.delete('/v1/me').expect(200);
    const rows = await t.db.execute(sql`select role, user_id from members where mess_id = ${mess.body.id}`);
    expect(rows.rows).toEqual([{ role: 'OWNER', user_id: null }]);
  });
});
