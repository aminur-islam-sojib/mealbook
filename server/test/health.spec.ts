import 'reflect-metadata';
import type { INestApplication } from '@nestjs/common';
import { Test } from '@nestjs/testing';
import request from 'supertest';
import { AppModule } from '../src/app.module.js';
import { Clock } from '../src/common/clock.js';

describe('GET /health', () => {
  let app: INestApplication;

  beforeAll(async () => {
    const moduleRef = await Test.createTestingModule({ imports: [AppModule] })
      // 14 Dec 2026, 23:30 in Dhaka (17:30 UTC).
      .overrideProvider(Clock)
      .useValue({ now: () => Date.UTC(2026, 11, 14, 17, 30) })
      .compile();
    app = moduleRef.createNestApplication();
    await app.init();
  });

  afterAll(async () => {
    await app.close();
  });

  it('says the server is up and what day it is in Dhaka', async () => {
    const res = await request(app.getHttpServer()).get('/health').expect(200);
    expect(res.body).toEqual({ ok: true, time: '2026-12-14T17:30:00.000Z', dhakaToday: 20801 });
  });

  it('turns over at Dhaka midnight, not UTC midnight', async () => {
    const clock = app.get(Clock);
    const now = clock.now;
    (clock as { now: () => number }).now = () => Date.UTC(2026, 11, 14, 18, 0);
    const res = await request(app.getHttpServer()).get('/health').expect(200);
    expect(res.body.dhakaToday).toBe(20802);
    (clock as { now: () => number }).now = now;
  });
});
