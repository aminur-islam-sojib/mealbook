# MealBook

A small, fast Android app for running a Bangladeshi mess or home: meals,
bazar, deposits and the month-end hisab, shared by every member.

- `docs/PRD.md`: what we build and the hisab rules
- `docs/ARCHITECTURE.md`: how it's built (Kotlin app, NestJS server, PostgreSQL)
- `docs/DESIGN.md`: the green look, colours and parts
- `docs/PLAN.md`: phases, calendar, decisions, phase logs
- `docs/GOOGLE-SIGN-IN.md`: the Google Cloud setup for sign-in

Status: **Phase 1 (server core)** done 15 Dec 2026 (`PHASE-1-CHECKLIST.md`).
Phase 0 (foundation) done 14 Dec 2026.

## What's in the repo

| Folder | What |
| --- | --- |
| `android/` | The app. Open this folder in Android Studio. `core` = the hisab rules in plain Kotlin; `app` = the Compose app. |
| `server/` | The NestJS server (TypeScript) on PostgreSQL: sign-in, messes, ops, sync, the meal-lock job. The same hisab rules in `src/rules`. |
| `shared/fixtures/` | JSON test cases both sides must pass to the paisa (see `shared/README.md`). |
| `shared/api/examples/` | A request and response for every server endpoint and op, checked by the server's tests. |
| `docs/` | Plan, requirements, architecture, design. |

## Run the tests

Server rules (Node.js 24, no database needed):

```bash
cd server && npm ci && npm test
```

Server end to end (needs PostgreSQL; Docker gives you one, see `server/test/e2e/README.md`):

```bash
cd server && docker compose -f docker-compose.dev.yml up -d && npm run test:e2e
```

App rules and screens (JDK 17 or newer, Android SDK 37):

```bash
cd android && ./gradlew :core:test :app:testDebugUnitTest
```

## Build the APK

```bash
cd android && ./gradlew :app:assembleRelease
```

The APK is `android/app/build/outputs/apk/release/app-release.apk`. Without
`android/keystore.properties` it is signed with the shared debug key, which
is fine for testing.

## Run the server with Docker

From `server/`, start the API and PostgreSQL containers:

```bash
docker compose -f docker-compose.dev.yml up -d --build
```

The server brings the database up to date, then listens at
`http://localhost:3001` (container port 3000). `http://localhost:3001/health`
should answer `{"ok":true,…}`. With
`DEV_LOGIN=true` you can sign in with the ID token `dev:me:me@example.com:Me`
(never in production: the server refuses to start that way). Settings are in
`server/.env.example`. Stop both containers with
`docker compose -f docker-compose.dev.yml down`; the database volume is preserved.

## Rules for this repo

- Made-up names only in tests and fixtures. Never real khata data.
- Never commit `keystore.properties`, release keys, `.env` or
  `local.properties`.
