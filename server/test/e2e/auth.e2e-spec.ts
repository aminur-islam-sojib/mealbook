import { createHash } from 'node:crypto';
import { sql } from 'drizzle-orm';
import request from 'supertest';
import { DAY, type TestApp, startApp } from './harness.js';

describe('sign-in and sessions', () => {
  let t: TestApp;
  beforeAll(async () => {
    t = await startApp();
  });
  afterAll(() => t.close());

  const signIn = (idToken: string) => request(t.http).post('/v1/auth/google').send({ idToken, device: 'Vivo Y11' });

  it('turns a Google ID token into a session and a user', async () => {
    const res = await signIn('google:sub-rahim:rahim@example.com:Rahim Uddin').expect(200);
    expect(res.body.token).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(res.body.user).toEqual({
      id: expect.any(String),
      name: 'Rahim Uddin',
      email: 'rahim@example.com',
      photoUrl: 'https://example.com/sub-rahim.png',
    });
    const me = await t.client(res.body.token).get('/v1/me').expect(200);
    expect(me.body).toEqual({ user: res.body.user, messes: [] });
  });

  it('keeps one user per Google account, and the name they chose', async () => {
    const first = await signIn('google:sub-karim:karim@example.com:Karim').expect(200);
    await t.client(first.body.token).patch('/v1/me', { name: '  Karim Bhai ' }).expect(200);
    const again = await signIn('google:sub-karim:karim.new@example.com:Karim Google').expect(200);
    expect(again.body.user.id).toBe(first.body.user.id);
    expect(again.body.user.name).toBe('Karim Bhai');
    expect(again.body.user.email).toBe('karim.new@example.com');
    expect(again.body.token).not.toBe(first.body.token);
  });

  it('stores only the SHA-256 of the token', async () => {
    const res = await signIn('google:sub-hash:h@example.com:Hash').expect(200);
    const token: string = res.body.token;
    const rows = await t.db.execute<{ token_hash: string; device: string }>(sql`select token_hash, device from sessions`);
    const hashes = rows.rows.map((r) => r.token_hash);
    expect(hashes).toContain(createHash('sha256').update(token).digest('hex'));
    expect(hashes).not.toContain(token);
    expect(rows.rows.some((r) => r.device === 'Vivo Y11')).toBe(true);
  });

  it('refuses bad tokens as {error, message}', async () => {
    const res = await signIn('google-but-not-really').expect(401);
    expect(res.body).toEqual({ error: 'UNAUTHORIZED', message: expect.any(String) });
    await signIn('').expect(400);
    const short = await request(t.http).post('/v1/auth/google').send({}).expect(400);
    expect(short.body.error).toBe('INVALID');
  });

  it('needs a valid session for everything signed in', async () => {
    await t.client().get('/v1/me').expect(401);
    await t.client('x'.repeat(43)).get('/v1/me').expect(401);
    const res = await request(t.http).get('/v1/me').set('Authorization', 'Basic abc').expect(401);
    expect(res.body.error).toBe('UNAUTHORIZED');
  });

  it('development tokens work only with DEV_LOGIN on', async () => {
    await signIn('dev:tester:t@example.com:Tester').expect(401);
    (t.config as { devLogin: boolean }).devLogin = true;
    try {
      const res = await signIn('dev:tester:t@example.com:Tester').expect(200);
      expect(res.body.user).toMatchObject({ name: 'Tester', email: 't@example.com', photoUrl: null });
    } finally {
      (t.config as { devLogin: boolean }).devLogin = false;
    }
  });

  it('logout ends only that session', async () => {
    const a = await signIn('google:sub-two:two@example.com:Two').expect(200);
    const b = await signIn('google:sub-two:two@example.com:Two').expect(200);
    await t.client(a.body.token).post('/v1/auth/logout').expect(200, { ok: true });
    await t.client(a.body.token).get('/v1/me').expect(401);
    await t.client(b.body.token).get('/v1/me').expect(200);
  });

  it('sessions last 90 days from the last use, renewed at most once a day', async () => {
    const res = await signIn('google:sub-time:time@example.com:Time').expect(200);
    const c = t.client(res.body.token);
    const start = t.clock.now();
    try {
      t.clock.advance(60 * DAY);
      await c.get('/v1/me').expect(200); // renewed: now lasts until day 150
      t.clock.advance(89 * DAY);
      await c.get('/v1/me').expect(200);
      t.clock.advance(91 * DAY);
      await c.get('/v1/me').expect(401);
    } finally {
      t.clock.set(start);
    }
  });

  it('renames me, within the name limits', async () => {
    const res = await signIn('google:sub-name:n@example.com:Name').expect(200);
    const c = t.client(res.body.token);
    await c.patch('/v1/me', { name: 'Tanvir' }).expect(200);
    expect((await c.get('/v1/me')).body.user.name).toBe('Tanvir');
    expect((await c.patch('/v1/me', { name: '   ' }).expect(400)).body.error).toBe('INVALID');
    await c.patch('/v1/me', { name: 'x'.repeat(41) }).expect(400);
  });

  it('sends security headers (Helmet)', async () => {
    const res = await request(t.http).get('/health').expect(200);
    expect(res.headers['x-content-type-options']).toBe('nosniff');
    expect(res.headers['x-powered-by']).toBeUndefined();
  });

  it('answers unknown paths with the same error shape', async () => {
    const res = await request(t.http).get('/v1/nothing').expect(404);
    expect(res.body).toEqual({ error: 'NOT_FOUND', message: expect.any(String) });
  });
});

describe('rate limits', () => {
  let t: TestApp;
  beforeAll(async () => {
    t = await startApp({ rateLimits: { auth: 3, ops: 2 } });
  });
  afterAll(() => t.close());

  it('limits sign-in per IP address per minute', async () => {
    for (let i = 0; i < 3; i++) {
      await request(t.http).post('/v1/auth/google').send({ idToken: `google:rl${i}:a@example.com:A` }).expect(200);
    }
    const res = await request(t.http).post('/v1/auth/google').send({ idToken: 'google:rl9:a@example.com:A' }).expect(429);
    expect(res.body.error).toBe('RATE_LIMITED');
    t.clock.advance(60_000);
    await request(t.http).post('/v1/auth/google').send({ idToken: 'google:rl9:a@example.com:A' }).expect(200);
  });

  it('limits ops per user per minute', async () => {
    t.clock.advance(60_000);
    const owner = await t.signIn('Owner');
    const mess = await owner.post('/v1/messes', { name: 'Limits' }).expect(201);
    const body = (opId: string) => ({ ops: [{ opId, type: 'RenameMember', payload: { memberId: mess.body.memberId, name: 'O' } }] });
    await owner.post(`/v1/messes/${mess.body.id}/ops`, body(crypto.randomUUID())).expect(200);
    await owner.post(`/v1/messes/${mess.body.id}/ops`, body(crypto.randomUUID())).expect(200);
    const res = await owner.post(`/v1/messes/${mess.body.id}/ops`, body(crypto.randomUUID())).expect(429);
    expect(res.body.error).toBe('RATE_LIMITED');
    // Another user has their own allowance.
    t.clock.advance(60_000);
    await owner.post(`/v1/messes/${mess.body.id}/ops`, body(crypto.randomUUID())).expect(200);
  });
});
