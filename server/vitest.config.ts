import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    globals: true,
    include: ['test/**/*.spec.ts'],
    // The 10,000 random months take a few seconds.
    testTimeout: 60_000,
    env: { LOCK_JOB: 'false', NODE_ENV: 'test' },
  },
});
