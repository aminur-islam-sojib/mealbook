import { Config } from '../src/config.js';

describe('Config', () => {
  it('has safe defaults for development', () => {
    const c = Config.fromEnv({});
    expect(c.nodeEnv).toBe('development');
    expect(c.port).toBe(3000);
    expect(c.databaseUrl).toBe('postgres://mealbook@localhost:5434/mealbook');
    expect(c.devLogin).toBe(false);
    expect(c.lockJob).toBe(true);
    expect(c.rateLimits).toEqual({ auth: 10, ops: 120 });
    expect(c.googleWebClientId).toBeNull();
  });

  it('reads flags and numbers', () => {
    const c = Config.fromEnv({ DEV_LOGIN: 'true', LOCK_JOB: 'false', PORT: '8080', RATE_LIMIT_OPS: '5', GOOGLE_WEB_CLIENT_ID: ' abc.apps.googleusercontent.com ' });
    expect(c.devLogin).toBe(true);
    expect(c.lockJob).toBe(false);
    expect(c.port).toBe(8080);
    expect(c.rateLimits.ops).toBe(5);
    expect(c.googleWebClientId).toBe('abc.apps.googleusercontent.com');
  });

  it('finds the development database on another port with MEALBOOK_PG_PORT', () => {
    expect(Config.fromEnv({ MEALBOOK_PG_PORT: '5440' }).databaseUrl).toBe('postgres://mealbook@localhost:5440/mealbook');
    // DATABASE_URL always wins.
    expect(Config.fromEnv({ MEALBOOK_PG_PORT: '5440', DATABASE_URL: 'postgres://x/y' }).databaseUrl).toBe('postgres://x/y');
    expect(() => Config.fromEnv({ MEALBOOK_PG_PORT: '99999' })).toThrow(/MEALBOOK_PG_PORT/);
  });

  it('never allows DEV_LOGIN in production', () => {
    expect(() =>
      Config.fromEnv({ NODE_ENV: 'production', DEV_LOGIN: 'true', DATABASE_URL: 'postgres://x/y', GOOGLE_WEB_CLIENT_ID: 'id' }),
    ).toThrow(/DEV_LOGIN/);
  });

  it('needs the database and Google client in production', () => {
    expect(() => Config.fromEnv({ NODE_ENV: 'production', GOOGLE_WEB_CLIENT_ID: 'id' })).toThrow(/DATABASE_URL/);
    expect(() => Config.fromEnv({ NODE_ENV: 'production', DATABASE_URL: 'postgres://x/y' })).toThrow(/GOOGLE_WEB_CLIENT_ID/);
    expect(Config.fromEnv({ NODE_ENV: 'production', DATABASE_URL: 'postgres://x/y', GOOGLE_WEB_CLIENT_ID: 'id' }).devLogin).toBe(false);
  });

  it('refuses bad values with a clear message', () => {
    expect(() => Config.fromEnv({ PORT: 'abc' })).toThrow(/PORT/);
    expect(() => Config.fromEnv({ DEV_LOGIN: 'yes' })).toThrow(/DEV_LOGIN/);
  });
});
