import { mkdirSync, readFileSync, readdirSync, unlinkSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { OP_TYPES } from '../../src/ops/op-schemas.js';
import { type Client, type TestApp, day, dhaka, startApp } from './harness.js';

// Records a request and response for every endpoint and every op into shared/api/examples
// (ARCHITECTURE section 10). Run with WRITE_EXAMPLES=1 to write them after an API change and
// review the diff; otherwise every response must equal its file exactly. Ids, tokens and invite
// codes are replaced by stable stand-ins so the files don't change from run to run.

const DIR = fileURLToPath(new URL('../../../shared/api/examples/', import.meta.url));
const WRITE = process.env.WRITE_EXAMPLES === '1';
const UUID = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/g;
const CODES = ['K7Q2M9XA', 'H4N8P3WT', 'R6D5F2JC'];

class Recorder {
  readonly names: string[] = [];
  private readonly uuids = new Map<string, string>();
  private readonly codes = new Map<string, string>();
  private readonly tokens = new Map<string, string>();

  constructor(private readonly t: TestApp) {}

  token(c: Client): void {
    if (c.token && !this.tokens.has(c.token)) this.tokens.set(c.token, `example-session-token-${(c.name ?? 'x').toLowerCase()}`);
  }

  private norm(v: unknown): unknown {
    if (typeof v === 'string') {
      let s = v;
      for (const [real, fake] of this.tokens) s = s.split(real).join(fake);
      for (const [real, fake] of this.codes) s = s.split(real).join(fake);
      return s.replace(UUID, (u) => {
        if (!this.uuids.has(u)) this.uuids.set(u, `00000000-0000-4000-8000-${String(this.uuids.size + 1).padStart(12, '0')}`);
        return this.uuids.get(u)!;
      });
    }
    if (Array.isArray(v)) return v.map((x) => this.norm(x));
    if (v && typeof v === 'object') return Object.fromEntries(Object.entries(v).map(([k, x]) => [k, this.norm(x)]));
    return v;
  }

  async call(name: string, title: string, who: Client | null, method: 'GET' | 'POST' | 'PATCH' | 'DELETE', path: string, body?: object) {
    const c = who ?? this.t.client();
    const res = method === 'GET' ? await c.get(path) : method === 'POST' ? await c.post(path, body) : method === 'PATCH' ? await c.patch(path, body) : await c.delete(path);
    if (typeof res.body?.token === 'string') this.tokens.set(res.body.token, `example-session-token-${String(res.body.user.name).toLowerCase()}`);
    if (typeof res.body?.code === 'string') this.codes.set(res.body.code, CODES[this.codes.size]!);
    const example = this.norm({
      title,
      request: {
        method,
        path,
        ...(c.token ? { headers: { Authorization: `Bearer ${c.token}` } } : {}),
        ...(body !== undefined ? { body } : {}),
      },
      response: { status: res.status, body: res.body },
    });
    this.names.push(name);
    const file = join(DIR, `${name}.json`);
    if (WRITE) {
      mkdirSync(DIR, { recursive: true });
      writeFileSync(file, `${JSON.stringify(example, null, 2)}\n`);
    } else {
      let saved: unknown;
      try {
        saved = JSON.parse(readFileSync(file, 'utf8'));
      } catch {
        throw new Error(`Missing example ${name}.json: run WRITE_EXAMPLES=1 npm run test:e2e`);
      }
      expect(example, `${name}.json differs: if the API change is intended, run WRITE_EXAMPLES=1 npm run test:e2e`).toEqual(saved);
    }
    return res;
  }

  async op(name: string, title: string, who: Client, messId: string, type: string, payload: unknown) {
    const res = await this.call(name, title, who, 'POST', `/v1/messes/${messId}/ops`, {
      ops: [{ opId: crypto.randomUUID(), type, payload }],
    });
    expect(res.status).toBe(200);
    return res.body.results[0] as { status: string; error?: string; version: number };
  }
}

describe('API examples', () => {
  let t: TestApp;
  let rec: Recorder;
  beforeAll(async () => {
    t = await startApp();
    rec = new Recorder(t);
  });
  afterAll(() => t.close());

  it('records every endpoint and op', async () => {
    const D = (d: number) => day(2027, 1, d);
    await rec.call('health', 'Is the server up? What day is it in Dhaka?', null, 'GET', '/health');
    const signIn = await rec.call('auth-google', 'Sign in with a Google ID token from Credential Manager', null, 'POST', '/v1/auth/google', {
      idToken: 'google:rahim:rahim@example.com:Rahim',
      device: 'vivo 1906',
    });
    const rahim = t.client(signIn.body.token);
    Object.assign(rahim, { name: 'Rahim' });
    const karim = await t.signIn('Karim');
    const sajib = await t.signIn('Sajib');
    const tanvir = await t.signIn('Tanvir');
    for (const c of [karim, sajib, tanvir]) rec.token(c);

    await rec.call('me-patch', 'Change my own name', rahim, 'PATCH', '/v1/me', { name: 'Rahim Uddin' });
    const mess = await rec.call('messes-create', 'Create a mess (the phone makes the id, so a retry is safe)', rahim, 'POST', '/v1/messes', {
      id: '6f1c2a40-5b7e-4c1d-9a8f-3e2d1c0b9a87',
      name: 'Green Mess',
      preset: 'THREE_MEALS',
      lang: 'en',
      sharedSplit: 'EQUAL',
      monthStartDay: 1,
    });
    const messId: string = mess.body.id;
    await rec.call('me-get', 'Me and my messes', rahim, 'GET', '/v1/me');
    const inv = await rec.call('messes-invite', 'Make a join code (Owner or Manager)', rahim, 'POST', `/v1/messes/${messId}/invites`, {});
    const k = await rec.call('join', 'Join with a code', karim, 'POST', '/v1/join', { code: inv.body.code });
    const s = await sajib.post('/v1/join', { code: inv.body.code });
    const tanvirId = '9b3e7d21-8c4f-4a6b-b1e2-5d7c9f0a3b64';
    await rec.op('ops-AddMemberWithoutApp', 'Add a member who does not use the app', rahim, messId, 'AddMemberWithoutApp', { id: tanvirId, name: 'Tanvir' });
    const claim = await rec.call('messes-invite-claim', 'Make a code for one member without the app to claim', rahim, 'POST', `/v1/messes/${messId}/invites`, {
      claimMemberId: tanvirId,
    });
    await rec.call('join-claim', 'Claim a member without the app', tanvir, 'POST', '/v1/join', { code: claim.body.code });
    await rec.call('members-role', 'Make someone the Manager (Owner only)', rahim, 'POST', `/v1/messes/${messId}/members/${k.body.memberId}/role`, { role: 'MANAGER' });

    const karimId: string = k.body.memberId;
    const sajibId: string = s.body.memberId;
    const types = Object.fromEntries(((await rahim.sync(messId)).changes.mealTypes ?? []).map((x) => [x.name as string, x.id]));

    // ---- one example per op ----
    await rec.op('ops-SetMeal', 'Turn my lunch tomorrow off', sajib, messId, 'SetMeal', { memberId: sajibId, day: D(10), mealTypeId: types.Lunch, qty: 0, guestQty: 0 });
    await rec.op('ops-SetMealsRange', 'Meals off from 15 to 18 January (going home)', sajib, messId, 'SetMealsRange', {
      memberId: sajibId,
      fromDay: D(15),
      toDay: D(18),
      mealTypeIds: [types.Breakfast, types.Lunch, types.Dinner],
      qty: 0,
    });
    const beforeMoney = await rec.op('ops-SetDefault', 'No breakfast by default', sajib, messId, 'SetDefault', { memberId: sajibId, mealTypeId: types.Breakfast, qty: 0 });
    const bazar = { id: 'c0a8f3e2-1d4b-4e6a-8c7f-2b9d0e1f3a45', day: D(9), kind: 'BAZAR', amount: 245050, title: 'Bazar', note: 'Fish, rice, oil', paidByMemberId: null, chargedMemberId: null };
    await rec.op('ops-AddCost', "Add a bazar paid from the fund (counts at once: it's the Manager)", karim, messId, 'AddCost', bazar);
    await rec.op('ops-EditCost', 'Fix the amount', karim, messId, 'EditCost', { ...bazar, amount: 254050 });
    const wrong = { ...bazar, id: 'd1b9e4f3-2e5c-4f7b-9d8a-3c0e1f2a4b56', amount: 1000, title: 'Mistake', note: '' };
    await karim.op(messId, 'AddCost', wrong);
    await rec.op('ops-DeleteCost', 'Delete a cost', karim, messId, 'DeleteCost', { id: wrong.id });
    const dep = { id: 'e2c0f5a4-3f6d-4a8c-8e9b-4d1f2a3b5c67', day: D(9), memberId: sajibId, amount: 500000, method: 'BKASH', note: '' };
    await rec.op('ops-AddDeposit', "Record a member's deposit", karim, messId, 'AddDeposit', dep);
    await rec.op('ops-EditDeposit', 'It was Nagad, not bKash', karim, messId, 'EditDeposit', { ...dep, method: 'NAGAD' });
    const dup = { ...dep, id: 'f3d1a6b5-4a7e-4b9d-9f0c-5e2a3b4c6d78' };
    await karim.op(messId, 'AddDeposit', dup);
    await rec.op('ops-DeleteDeposit', 'Delete a deposit entered twice', karim, messId, 'DeleteDeposit', { id: dup.id });
    const submitted = { id: 'a4e2b7c6-5b8f-4cad-8a1d-6f3b4c5d7e89', day: D(9), kind: 'BAZAR', amount: 82000, title: 'Bazar', note: 'Vegetables', paidByMemberId: sajibId, chargedMemberId: null };
    await sajib.op(messId, 'AddCost', submitted);
    await rec.op('ops-Approve', "Approve a member's bazar", karim, messId, 'Approve', { entity: 'COST', id: submitted.id });
    const claimDep = { id: 'b5f3c8d7-6c9a-4dbe-9b2e-7a4c5d6e8f90', day: D(9), memberId: sajibId, amount: 300000, method: 'BKASH', note: 'I paid by bKash' };
    await sajib.op(messId, 'AddDeposit', claimDep);
    await rec.op('ops-Reject', "Reject a member's deposit", karim, messId, 'Reject', { entity: 'DEPOSIT', id: claimDep.id });
    await rec.op('ops-SetDuty', 'Bazar duty on 12 January', karim, messId, 'SetDuty', { day: D(12), memberId: sajibId });
    await rec.op('ops-ClearDuty', 'Take the duty off', karim, messId, 'ClearDuty', { day: D(12), memberId: sajibId });
    await rec.op('ops-RenameMember', 'Rename a member', karim, messId, 'RenameMember', { memberId: tanvirId, name: 'Tanvir Ahmed' });
    const snacks = '7c5a9e8f-0d1b-4c2e-8f3a-9b6d7e8f0a12';
    await rec.op('ops-AddMealType', 'Add a meal type', karim, messId, 'AddMealType', { id: snacks, name: 'Snacks', weight: 25, cutoffDayOffset: 0, cutoffMinute: 900 });
    await rec.op('ops-EditMealType', 'Change a meal type (here: switch it off)', karim, messId, 'EditMealType', {
      mealTypeId: snacks,
      name: 'Snacks',
      weight: 25,
      cutoffDayOffset: 0,
      cutoffMinute: 900,
      sort: 3,
      active: false,
    });
    const settings = await rec.op('ops-EditMessSettings', 'Mess name, shared cost split, month start day', karim, messId, 'EditMessSettings', {
      name: 'Green Mess',
      sharedSplit: 'BY_DAYS',
      monthStartDay: 1,
    });
    const refused = await rec.op('ops-refused', 'A refused op: lunch after its 9:00 cutoff', sajib, messId, 'SetMeal', {
      memberId: sajibId,
      day: D(9),
      mealTypeId: types.Lunch,
      qty: 0,
      guestQty: 0,
    });
    expect(refused.error).toBe('AFTER_CUTOFF');

    // ---- sync ----
    const first = await rec.call('sync', 'The first page of changes (a small limit, to show paging)', sajib, 'GET', `/v1/messes/${messId}/sync?since=0&limit=6`);
    await rec.call('sync-next', 'The next page', sajib, 'GET', `/v1/messes/${messId}/sync?since=${first.body.next}&limit=6`);
    const all = await sajib.syncAll(messId);
    t.clock.set(dhaka(2027, 1, 10, 9, 0));
    await t.job.runOnce(t.clock.now());
    const locked = await rec.call('sync-after-lock', 'Changes after the 9:00 lock: meal_locks and locked meals', sajib, 'GET', `/v1/messes/${messId}/sync?since=${all.next}`);
    await rec.call('sync-up-to-date', 'Nothing new', sajib, 'GET', `/v1/messes/${messId}/sync?since=${locked.body.next}`);

    // ---- membership changes ----
    await rec.call('members-remove', 'Remove a member; 20 January is their last day (Owner only)', rahim, 'DELETE', `/v1/messes/${messId}/members/${tanvirId}?lastDay=${D(20)}`);
    await rec.call('messes-leave', 'Leave the mess (not the Owner)', sajib, 'POST', `/v1/messes/${messId}/leave`);
    await rec.call('messes-owner', 'Hand over ownership', rahim, 'POST', `/v1/messes/${messId}/owner`, { memberId: karimId });
    await rec.call('error-not-a-member', 'Errors: a mess you are not in looks like no mess at all', tanvir, 'GET', `/v1/messes/${crypto.randomUUID()}/sync`);
    await rec.call('error-forbidden', 'Errors: your role does not allow it', rahim, 'POST', `/v1/messes/${messId}/members/${karimId}/role`, { role: 'MEMBER' });
    await rec.call('error-unauthorized', 'Errors: no or expired session', null, 'GET', '/v1/me');
    await rec.call('error-invalid', 'Errors: a bad request body', rahim, 'POST', '/v1/messes', { name: '' });
    // Every kind of row a phone copies (but month results, which come with month close): the
    // changes from the money ops to the settings op, as one page.
    const upTo = settings.version;
    const rows = Object.values((await karim.syncAll(messId, beforeMoney.version)).rows).flat();
    const limit = rows.filter((r) => r.version <= upTo).length;
    await rec.call('sync-since-money', 'Costs, deposits, duties, a meal type and the settings, in one page', karim, 'GET', `/v1/messes/${messId}/sync?since=${beforeMoney.version}&limit=${limit}`);
    const end = await karim.syncAll(messId);
    await rec.call('sync-wait', 'Nothing new: with wait=N the server holds the answer up to N seconds (max 25) for a change', karim, 'GET', `/v1/messes/${messId}/sync?since=${end.next}&wait=1`);
    await rec.call('auth-logout', 'Sign out this phone', karim, 'POST', '/v1/auth/logout');
    await rec.call('me-delete', 'Delete my account', rahim, 'DELETE', '/v1/me');
  });

  it('has one example per op type', () => {
    for (const type of OP_TYPES) expect(rec.names).toContain(`ops-${type}`);
  });

  it('has no stale example files', () => {
    const files = readdirSync(DIR).filter((f) => f.endsWith('.json'));
    const stale = files.filter((f) => !rec.names.includes(f.replace(/\.json$/, '')));
    if (WRITE) for (const f of stale) unlinkSync(join(DIR, f));
    else expect(stale).toEqual([]);
  });
});
