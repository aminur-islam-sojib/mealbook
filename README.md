# MealBook

A small, fast Android app for running a Bangladeshi mess or home: meals,
bazar, deposits and the month-end hisab, shared by every member.

- `docs/PRD.md`: what we build and the hisab rules
- `docs/ARCHITECTURE.md`: how it's built (Kotlin app, NestJS server, PostgreSQL)
- `docs/DESIGN.md`: the green look, colours and parts
- `docs/PLAN.md`: phases, calendar, decisions, phase logs
- `docs/GOOGLE-SIGN-IN.md`: the Google Cloud setup for sign-in

Status: **Phase 2 (app: sign-in, mess, sync)** done 15 Dec 2026
(`PHASE-2-CHECKLIST.md`). Phase 1 (server core) and Phase 0 (foundation)
done 15 and 14 Dec 2026.

## What's in the repo

| Folder | What |
| --- | --- |
| `android/` | The app. Open this folder in Android Studio. `core` = the hisab rules in plain Kotlin; `app` = the Compose app. |
| `server/` | The NestJS server (TypeScript) on PostgreSQL: sign-in, messes, ops, sync, the meal-lock job. The same hisab rules in `src/rules`. |
| `shared/fixtures/` | JSON test cases both sides must pass to the paisa (see `shared/README.md`). |
| `shared/api/examples/` | A request and response for every server endpoint and op, checked by the server's tests and read by the app's tests. |
| `docs/` | Plan, requirements, architecture, design. |

## Run the tests

Server rules (Node.js 24, no database needed):

```bash
cd server && npm ci && npm test
```

Server end to end (needs PostgreSQL; Docker gives you one on port 5434, see `server/test/e2e/README.md`):

```bash
cd server && docker compose -f docker-compose.dev.yml up -d && npm run test:e2e
```

App rules, database, sync and screens (JDK 17 or newer, Android SDK 37):

```bash
cd android && ./gradlew :core:test :app:testDebugUnitTest
```

The two-phone test runs too when a server with `DEV_LOGIN` is given (it
signs in 4 times and joins twice, so wait a minute between runs, or start
the server with `RATE_LIMIT_AUTH=1000`):

```bash
cd android && MEALBOOK_SERVER=http://127.0.0.1:3002 ./gradlew :app:testDebugUnitTest --tests '*TwoPhones*'
```

## Build the APK

```bash
cd android && ./gradlew :app:assembleRelease
```

The APK is `android/app/build/outputs/apk/release/app-release.apk`. Without
`android/keystore.properties` it is signed with the shared debug key, which
is fine for testing.

## Run the server on your laptop

The easy way: Docker runs PostgreSQL and the server (port **3002**, with
development sign-in on). After every update, `--build` rebuilds the server:

```bash
cd server && docker compose -f docker-compose.dev.yml up -d --build
```

`http://localhost:3002/health` should answer `{"ok":true,…}`. Phones on the
same Wi-Fi use `http://<your laptop's address>:3002`.

Or run the server yourself, outside Docker (port 3000):

```bash
npm ci && npm run build && DEV_LOGIN=true npm start
```

It brings the database up to date, then listens on port 3000. MealBook's
PostgreSQL is on port 5434 (not 5432 or 5433, which other projects often use);
if 5434 is taken too, `export MEALBOOK_PG_PORT=5435` before both commands.
`http://localhost:3000/health` should answer `{"ok":true,…}`. With
`DEV_LOGIN=true` you can sign in with the ID token `dev:me:me@example.com:Me`
(never in production: the server refuses to start that way). Settings are in
`server/.env.example`.

## Rules for this repo

- Made-up names only in tests and fixtures. Never real khata data.
- Never commit `keystore.properties`, release keys, `.env` or
  `local.properties`.
