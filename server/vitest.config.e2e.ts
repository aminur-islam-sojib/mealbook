import { defineConfig } from 'vitest/config';

// End-to-end tests: the real server against a real PostgreSQL (see test/e2e/README.md).
export default defineConfig({
  test: {
    globals: true,
    include: ['test/e2e/**/*.e2e-spec.ts'],
    globalSetup: ['test/e2e/global-setup.ts'],
    // One file at a time: they share one test database.
    fileParallelism: false,
    testTimeout: 60_000,
    hookTimeout: 60_000,
    env: { LOCK_JOB: 'false', NODE_ENV: 'test' },
  },
});
