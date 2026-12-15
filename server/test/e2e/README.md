# End-to-end tests

The whole server (every module, guard and job) against a real PostgreSQL, with
a fake clock and a fake Google sign-in. Run from `server/`:

```bash
docker compose -f docker-compose.dev.yml up -d
```

It listens on `127.0.0.1:5434`. If that port is taken on your computer (by
another project's database, say), choose another for everything, in the same
terminal, before both commands:

```bash
export MEALBOOK_PG_PORT=5435
```

```bash
npm run test:e2e
```

- `global-setup.ts` drops and makes the database `mealbook_test` (on the
  server in `TEST_DATABASE_URL`, default `postgres://mealbook@localhost:5434/mealbook_test`;
  port 5434 is docker-compose.dev.yml's, or `MEALBOOK_PG_PORT` if you moved it)
  and runs every migration, once per run. It refuses any database whose name
  doesn't start with `mealbook` and contain `test`, so a `TEST_DATABASE_URL`
  left over from another project can't wipe that project's database.
- Each file starts the app with `startApp()` (`harness.ts`), which empties
  every table first. Files run one at a time.
- The clock starts at **Saturday 9 January 2027, 10:00 in Dhaka**: after
  lunch's 9:00 cutoff, before dinner's 16:00. Tests move it by hand, and run
  the meal-lock job by hand with `t.job.runOnce(time)`.
- `FakeGoogle` accepts `google:<sub>:<email>:<name>` as an ID token.

| File | What it proves |
| --- | --- |
| `auth.e2e-spec.ts` | Sign-in, sessions (hash only, 90 days, renewal, logout), DEV_LOGIN, rate limits, Helmet, error shape |
| `messes.e2e-spec.ts` | Create (presets, Bangla, retry-safe), invites, join, claim, 50-member limit, roles, ownership, remove from a date, leave, delete account |
| `ops-matrix.e2e-spec.ts` | **Every op × every role**, allowed and refused; a refused op writes nothing; every endpoint × every role |
| `ops-rules.e2e-spec.ts` | Cutoffs to the millisecond, closed months, out-of-range days, presence, "off from…to…", meal type limits, money rules, resends, batches |
| `sync.e2e-spec.ts` | **Two clients see each other's changes**; paging at any size gives every change once; nothing missed while writes happen between pages |
| `lock-job.e2e-spec.ts` | Locks from defaults at the cutoff, **safe to run twice** (and two at once), catch-up after downtime, weights, presence; the nightly cleanup |
| `migrate.e2e-spec.ts` | Migrations refuse a database that already has another project's tables, and change nothing in it; an empty database is set up, and running again is safe |
| `api-examples.e2e-spec.ts` | Every response equals its file in `shared/api/examples` (`WRITE_EXAMPLES=1 npm run test:e2e` rewrites them after an API change) |
