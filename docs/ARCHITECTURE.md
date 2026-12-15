# MealBook — Architecture

Status: **Agreed** (14 Dec 2026). Phase 1 details added 15 Dec (section 17), Phase 2 details 15 Dec (section 18). App: MealBook (Kotlin). Server: NestJS. Database: PostgreSQL.
The Android app follows DayBook's Kotlin app: small, few libraries, own
components, money in paisa, tests for every piece of money logic. The one
big difference is a small server, because a mess is shared by many phones.

Related: `PRD.md` (what we build), `DESIGN.md` (look), `PLAN.md` (phases and decisions).

---

## 1. Big picture

DayBook lives on one phone. MealBook can't, because the manager, every
member and the cook all need the same khata. So MealBook has three parts:

- an **offline-first Android app** in Kotlin,
- **one small NestJS server** in TypeScript,
- **PostgreSQL**.

The phone keeps its own copy of the mess and works without internet. The
server holds the true copy and checks every change.

```
  Phone (Android, Kotlin)                          Server (NestJS, TypeScript)
┌───────────────────────────────┐            ┌────────────────────────────────┐
│ Compose UI (own components)   │            │ HTTP API  /v1/…                │
│        ▲ rememberQuery        │            │   auth · messes · members      │
│ SQLite: copy of my messes     │   HTTPS    │   ops   (apply changes)        │
│   + outbox (changes not sent) │◀── JSON ──▶│   sync  (changes since N)      │
│ SyncEngine                    │            │   months (close / reopen)      │
│ core: MealMath · Permissions  │            │ MealLockJob (every minute)     │
│       (Kotlin)                │            │ rules: MealMath · Permissions  │
└───────────────────────────────┘            │       (TypeScript)             │
                                             └───────────────┬────────────────┘
        Google sign-in gives an ID token,                    │ Drizzle ORM
        which the server checks                    ┌─────────▼─────────┐
                                                   │ PostgreSQL        │
                                                   └───────────────────┘
          shared/fixtures: the same test cases for both copies of the rules
```

Three ideas carry the design:

1. **The rules are written twice and tested once.**
   - The hisab maths (MealMath) and who may do what (Permissions) exist in
     Kotlin on the phone and in TypeScript on the server.
   - Both read the **same test files** in `shared/fixtures/`: real khata
     pages, 200 random months with their answers, and the role table.
   - A change to a rule must pass both test suites before it's done, so the
     two copies can't drift apart.
2. **Local first.** Every tap is written straight to the phone's SQLite (the
   screen updates in under 100 ms) and added to an **outbox**. The
   SyncEngine sends the outbox whenever there is internet.
3. **The server decides.** For every change it checks the role, the cutoff
   and whether the month is closed. It gives each change a **version
   number**, and every phone pulls "changes since my last version".

## 2. Why NestJS (not plain Express)

NestJS runs on Express by default, so you still get Express and its
middleware. On top of that, Nest gives us exactly the pieces this server
needs:

| We need | NestJS gives | With plain Express we'd build it by hand |
| --- | --- | --- |
| Roles checked on every request | **Guards** and a `@Can(Action.CloseMonth)` decorator | Middleware written per route |
| Clear structure across many build sessions | **Modules** (auth, messes, ops, sync, months, jobs), the same layout every time | Our own folder conventions |
| Input checks | **Pipes** (we use zod schemas, one per op) | Manual checks |
| A job every minute (meal locks) | `@nestjs/schedule` | node-cron + wiring |
| Rate limits | A guard and a decorator: our own `@RateLimit('ops')`, about 50 lines (section 17) | express-rate-limit + wiring |
| Easy tests | Dependency injection: swap the database or the clock in tests | Mocking by hand |
| API docs for the Kotlin side | `@nestjs/swagger` can generate them | Written by hand |

Your MERN background covers it: it's TypeScript and Node, with the Express you know underneath.

## 3. Decisions

| Topic | Decision |
| --- | --- |
| App language | Kotlin. |
| Server language | TypeScript on Node.js (LTS), with **NestJS**. |
| UI | Jetpack Compose **foundation only** (no Material 3): our own pills, cards and chips in the green theme (`DESIGN.md`). DayBook's `Navigation`, `Snackbar` and `PickDate` are the starting point. |
| App id | `app.mealbook`, name "MealBook" (decided 14 Dec). |
| Android | minSdk 26 (Android 8), targetSdk 36, compileSdk 37.2, as in DayBook. |
| App database | Android's own SQLite through `SQLiteOpenHelper`, **not Room**, for the same reasons as DayBook: no KSP, smaller, faster to build. Android 8/9 have no UPSERT, so we use `INSERT OR REPLACE` and unique keys. |
| Live data | DayBook's `rememberQuery { }`. It reads again when `MealDb.changes` goes up, which happens after each local write and after each sync. |
| DI / navigation (app) | No Hilt or Koin. DayBook's own back stack of route strings. |
| App network | `HttpURLConnection` with gzip and 15 s timeouts. No Retrofit or OkHttp (they add size). DayBook's Drive backup worked the same way. |
| App JSON | kotlinx.serialization with its compiler plugin, for the API types in `android/core`. |
| Server database access | **Drizzle ORM** with `pg` (node-postgres) and drizzle-kit migrations. You used Drizzle in DayBook's React Native version; it reads like SQL and handles our partial unique indexes. |
| Server input checks | **zod**: one schema per op and per request body, checked in a small Nest pipe. |
| Sign-in | Google, through Credential Manager on the phone (`androidx.credentials` and Google ID). The server checks the ID token with `google-auth-library` and gives back its own session token. |
| Money | Whole paisa everywhere. In Kotlin: `Long`. In TypeScript: `number` (safe up to 9 × 10¹⁵ paisa); `split` multiplies in `BigInt`. In Postgres: `bigint`. BDT only. Formatting as in DayBook (৳1,234.50). |
| Dates | Epoch days (`Int` / `number`). Times are minutes after midnight in Asia/Dhaka. Dhaka is UTC+6 all year (no daylight saving), and both sides use that zone name. |
| Text | `strings.xml` (English) and `values-bn/strings.xml` (Bangla) from the first screen. |
| Background work (app) | The platform's `JobScheduler` sends the outbox when the network comes back. `AlarmManager` schedules cutoff reminders. No WorkManager. |
| Reports | The platform's `PdfDocument` and `Canvas` on the phone; shared through a `FileProvider`. |
| Hosting | One small VPS in Singapore (close to Dhaka) running Docker Compose: the server, Postgres and Caddy (HTTPS). Nightly database backups stored off the server. |
| Tests | App: JUnit and Robolectric (as in DayBook). Server: **Vitest** + supertest (what the NestJS 12 starter uses) against a real local PostgreSQL. Both run the `shared/fixtures` tests. |

## 4. Versions

- **Android:** the same as DayBook's `kotlin/gradle/libs.versions.toml`.
  - Build: AGP 9.5.3 (built-in Kotlin), Kotlin 2.5.0, Gradle 9.9.4.
  - Libraries: Compose BOM 2026.12.00, activity-compose 1.13.0, core-ktx 1.19.1, lifecycle 2.11.1, coroutines 1.11.0, kotlinx-serialization-json 1.13.0.
  - Tests: JUnit 4.13.2, Robolectric 4.18.1.
  - New: Credential Manager 1.6.0 (the newest stable; with its Play services bridge, which Android 13 and older need) and Google ID 1.2.1.
- **Server** (pinned exactly in `server/package.json`, with a lockfile):
  - Phase 0: Node.js 24 LTS, NestJS 12.6 (ES modules, as its starter), TypeScript 6.0,
    Vitest 5.1 + supertest, tsx (for the fixture script). Built with plain `tsc`.
  - Phase 1: drizzle-orm 0.45.4 and drizzle-kit 0.31.11, pg 8.23.1, zod 4.6.7,
    google-auth-library 11.4.1, @nestjs/schedule 12.0.4, helmet 9.0.0.
    PostgreSQL 16 (`server/docker-compose.dev.yml` for development and tests;
    `deploy/docker-compose.yml` in Phase 7).
  - Not used after all: `@nestjs/throttler`. Our limits are per user after
    sign-in and must follow the test clock, which a small guard does more simply.

## 5. Repo layout

```
mealbook/
  android/                    open this folder in Android Studio
    settings.gradle.kts       :core, :app
    gradle/libs.versions.toml
    core/                     plain Kotlin (JVM), no Android
      src/main/kotlin/app/mealbook/core/
        Money.kt  Dates.kt  BanglaDigits.kt
        model/                Mess, Member, Role, MealType, Meal, Cost, Deposit, Period, …
        rules/                MealMath.kt, Split.kt, Cutoff.kt, Permissions.kt, Validate.kt
        api/                  request and response types, Op, SyncPage
      src/test/kotlin/        runs every file in ../../shared/fixtures, plus its own random months
    app/
      src/main/java/app/mealbook/
        MealBookApp.kt  MainActivity.kt
        data/                 MealDb (schema), Messes, Members, Meals, Costs, Deposits,
                              Periods, Activity, Settings
        sync/                 Api, Session, Outbox, SyncEngine, SyncJob
        ui/                   theme/, Navigation, Components, Snackbar, PickDate, …
          signin/ home/ meals/ sheet/ costs/ deposits/ members/ month/ activity/ settings/
      src/main/res/values/strings.xml  values-bn/strings.xml
      src/test/               Robolectric: database, sync against a fake server, screens
  server/                     NestJS
    src/
      main.ts                 migrate, then start
      app.module.ts  core.module.ts (Config + Clock)  app.setup.ts (Helmet, body size, trust proxy)
      config.ts               environment variables, checked with zod
      common/                 clock, errors (+ the {error, message} filter), zod.pipe, schemas, ids, rate-limit.guard
      rules/                  model.ts, meal-math.ts, split.ts, dates.ts, cutoff.ts, permissions.ts, validate.ts
      db/                     schema.ts (Drizzle), db.ts (pool, inMessTx, NEXT_VERSION), db.module.ts, migrate.ts
      auth/                   auth.controller, auth.service (sign-in + sessions), google-verifier, tokens, session.guard, request
      me/                     me.controller/service (me, rename, delete account)
      messes/                 messes.controller/service (create, invites, join, role, owner, remove, leave),
                              mess-member.guard (+ @Can), mess-data, days, presets
      activity/               activity.ts (the log)
      ops/                    ops.controller, apply-op.service, op-schemas (zod), op-context,
                              meal-ops, money-ops, mess-ops
      sync/                   sync.controller/service
      months/                 months.controller/service (close, reopen, result) — Phase 5
      jobs/                   meal-lock.job.ts, cleanup.job.ts
    drizzle/                  SQL migrations made by drizzle-kit (npm run db:generate)
    test/                     rules vs shared fixtures, random months, config
      e2e/                    the whole server on PostgreSQL: every op × every role, sync, lock job, API examples
    scripts/                  random-month generator for shared/fixtures/random; migrate.ts
    Dockerfile (Phase 7)  docker-compose.dev.yml  package.json  tsconfig.json  vitest.config.ts  vitest.config.e2e.ts
  shared/
    fixtures/
      hisab/                  real khata pages as JSON (made-up names): input → expected result
      random/                 200 random months with expected results (made by a seeded script)
      permissions.json        role × action → allowed
      cutoffs.json            cutoff moments, locked or not, Dhaka date and minute
      dates.json  validate.json
    api/examples/             a request and response for every endpoint
  deploy/                     docker-compose.yml  Caddyfile  backup.sh  .env.example
  docs/                       PRD.md  ARCHITECTURE.md  DESIGN.md  PLAN.md
```

## 6. Data model

Every table that phones copy has these columns as well as its own:

- `id`: a UUID made by whoever creates the row, so phones can create rows while offline
- `mess_id`
- `version`: a `bigint` from one server-wide sequence (`version_seq`). Every
  insert takes the next number and every update takes a new one, so no two
  rows share a version
- `updated_at`, `updated_by` (a **member** id; null when the server did it, e.g. the lock job)
- `deleted`: a soft-delete flag, so deletions sync too

The phone's SQLite has the same tables, plus `outbox` and `sync_state`.
The server's tables are defined in `server/src/db/schema.ts`; the
phone's are in `MealDb`.

| Table | Main columns | Notes |
| --- | --- | --- |
| `users` | id, google_sub (unique), email, name, photo_url, created_at | Server only. Phones see names through `members`. |
| `sessions` | token_hash, user_id, device, created_at, last_used_at, expires_at | Server only. Stores only the SHA-256 of the token. |
| `messes` | id, name, shared_split (`EQUAL` / `BY_DAYS`), month_start_day, created_at, created_by_user | `created_by_user` is not sent to phones |
| `members` | id, mess_id, user_id (null = without the app), name, role (`OWNER` / `MANAGER` / `MEMBER`), joined_day, left_day | Partial unique indexes: one OWNER and at most one MANAGER per mess; one current row (left_day null) per user per mess. Phones get `hasApp` instead of user_id. |
| `meal_types` | id, mess_id, name, weight (hundredths: 50 = 0.5), cutoff_day_offset (0 = same day, −1 = day before), cutoff_minute, sort, active, lock_from_day | `lock_from_day`: the lock job never locks earlier days (section 9) |
| `meal_defaults` | id, mess_id, member_id, meal_type_id, qty | Unique on (member_id, meal_type_id). New members get 1 for every active type. |
| `meals` | id, mess_id, member_id, day, meal_type_id, qty, guest_qty, weight, locked | Unique on (member_id, day, meal_type_id). `weight` is copied at lock time. |
| `meal_locks` | id, mess_id, day, meal_type_id, locked_at | Written by the lock job. Unique on (mess_id, day, meal_type_id); also indexed on (meal_type_id, day). |
| `periods` | id, mess_id, start_day, end_day, status (`OPEN` / `CLOSED`), manager_member_id, closed_at, closed_by | One OPEN period per mess (a partial unique index). A day belongs to the period whose range contains it; days after the open month are allowed (they belong to a later month). |
| `costs` | id, mess_id, day, kind (`BAZAR` / `SHARED` / `PERSONAL`), amount, title, note, paid_by_member_id (null = fund), charged_member_id (PERSONAL only), status (`PENDING` / `APPROVED` / `REJECTED`), created_by | |
| `deposits` | id, mess_id, day, member_id, amount (negative = refund), method (`CASH` / `BKASH` / `NAGAD` / `ROCKET` / `BANK` / `OTHER`), note, status, created_by | |
| `duties` | id, mess_id, day, member_id | The bazar roster |
| `period_results` | period_id, member_id, meal_units, meal_cost, shared_cost, personal_cost, credits, carry_in, balance | Written when a month closes; its `balance` is next month's `carry_in` |
| `invites` | code, mess_id, claim_member_id (optional), created_by, expires_at, uses_left | |
| `activity` | id, mess_id, actor_member_id, action, entity, entity_id, before, after (jsonb), at, version | Append only (no updated_at or deleted). Copied to phones. The actor is a member, so the name the mess knows is shown. |
| `applied_ops` | op_id, user_id, mess_id, result, at | So the same op sent twice is applied once and gets the same answer. Kept 120 days (longer than a session). |

Indexes:
- (mess_id, version) on every copied table, for sync
- (mess_id, day) on meals, costs and deposits
- unique (member_id, day, meal_type_id) on meals, (mess_id, day, member_id) on duties

## 7. The hisab engine (MealMath, in Kotlin and TypeScript)

The same function exists on both sides with the same names:
- Kotlin: `android/core/.../rules/MealMath.kt`
- TypeScript: `server/src/rules/meal-math.ts`

```
MonthInput
  period        startDay..endDay
  members       with joinedDay / leftDay
  meals         locked meals only, each with its weight (hundredths: 50 = 0.5)
  costs         APPROVED only
  deposits      APPROVED only; refunds are negative
  carryIn       memberId → paisa, from last month's period_results
  sharedSplit   EQUAL or BY_DAYS

MonthResult
  lines         per member: mealUnits, mealCost, sharedCost, personalCost, credits, carryIn, balance
  totalBazar, totalUnits, totalShared, cashInHand, warnings
  mealRate      for display only

calculate(input: MonthInput): MonthResult
```

Steps:

1. `units[m]` = sum of (qty + guest_qty) × weight over the member's locked meals.
2. `B` = sum of APPROVED bazar costs. `U` = sum of `units`.
3. `mealCost` = `split(B, units)`. If `U == 0` and `B > 0`, use equal
   weights and add the warning `BAZAR_WITHOUT_MEALS`.
4. `S` = sum of shared costs. `sharedCost` = `split(S, w)`, where `w` = 1
   for each member in the period (EQUAL), or their number of days present
   (BY_DAYS).
5. `personalCost[m]` = sum of PERSONAL costs charged to `m`.
6. `credits[m]` = deposits (refunds are negative) + costs `m` paid from their own pocket.
7. `balance[m]` = carryIn + credits − mealCost − sharedCost − personalCost.
8. `cashInHand` = sum of carryIn + sum of deposits − costs paid from the fund.

`split(total, weights)` works by the largest remainder method:
1. Each person gets `floor(total × w / W)`.
2. The paisa left over go one each to the biggest remainders.
3. Ties go by member id order, so both languages give the same answer.

Checks:
- Both languages must pass every file in `shared/fixtures/hisab` and
  `shared/fixtures/random`. A seeded TypeScript script makes the random
  months; the Kotlin side has to get every one right to the paisa.
- Each side also runs its own 10,000 random months for the invariants:
  - the sum of `mealCost` = B;
  - the sum of `sharedCost` = S;
  - **the sum of `balance` = `cashInHand`**;
  - the result doesn't change when the input lists are shuffled.

Speed: 30 members × 31 days × 4 meal types is 3,720 meals, which takes a
few milliseconds. The phone works out the dashboard live from its own data.
The server works it out again when the month closes and writes `period_results`.

## 8. Sync

### 8.0 Local first, uploaded later

| Step | Where | When |
| --- | --- | --- |
| Sign in | Google → our server → `users` and `sessions` in **PostgreSQL** | Once per phone (needs internet) |
| Make a change (meal, bazar, deposit…) | The phone's SQLite + the outbox | At once, online or offline; the screen updates in under 100 ms |
| Upload | Outbox → `POST /ops` → **PostgreSQL** | In the background, in batches: 0.3 s after the last change, before every pull, and as soon as the network comes back (`JobScheduler`, even if the app is closed) |
| Download others' changes | **PostgreSQL** → `GET /sync` → the phone's SQLite | While the app is open, a long poll: the server answers as soon as anything changes (about a second), or after 20 s with nothing new; also on "Sync now" and when the app comes to the front |

Offline for hours or days: every change waits safely in the outbox and goes
up when the internet is back. Waiting items show a small "not sent yet"
mark.

We don't wait longer before uploading, because a member's "meal off" must
reach the server **before the cutoff** to count (section 9).

### 8.1 Changes are commands ("ops")

The phone never sends raw rows. It sends commands. The server checks each
one against its zod schema, then with `permissions.ts` and `validate.ts`.

| Op | Who may send it | Offline? |
| --- | --- | --- |
| `SetMeal(member, day, type, qty, guests)` | Own meals before the cutoff; Owner or Manager at any time in an open month | ✅ |
| `SetMealsRange(member, from, to, types, qty)` | Same as `SetMeal` ("off from…to…") | ✅ |
| `SetDefault(member, type, qty)` | Own defaults; Owner or Manager | ✅ |
| `AddCost` / `EditCost` / `DeleteCost` | Owner or Manager (counts at once); Member (waits for approval; own waiting entries only) | ✅ |
| `AddDeposit` / `EditDeposit` / `DeleteDeposit` | Same as costs | ✅ |
| `Approve` / `Reject(entity)` | Owner or Manager | ✅ |
| `SetDuty` / `ClearDuty` | Owner or Manager | ✅ |
| `AddMemberWithoutApp` / `RenameMember` | Owner or Manager | ✅ |
| `AddMealType` / `EditMealType` / `EditMessSettings` | Owner or Manager | ✅ |

Every op is refused if its day falls in a closed month.

These are **online only**, as plain API calls: sign-in, create or join,
invites, role and ownership changes, removing or leaving, closing or
reopening a month, and deleting the account.

### 8.2 Sending

1. A tap writes the local row and an `outbox` entry `{op_id, type, payload}` in one `db.write {}`, and `changes` goes up.
2. SyncEngine posts the waiting ops in order to `POST /v1/messes/{id}/ops`.
3. `ApplyOpService` applies each op in its own database transaction and returns a result per op: `ok` with the new version, or `refused` with a reason.
4. `op_id` makes resending safe: the server remembers applied ops in `applied_ops`.
5. Answered ops (ok or refused) leave the outbox. If one was refused, the phone downloads that mess again in full and replaces its copy in one transaction (the ops still waiting are put back on top), so its copy can't keep a change the server never made. A snackbar says what happened, e.g. "A change wasn't saved: it's past the meal's cutoff time".
6. A 401 means the session ended: the phone keeps its copy and its outbox and asks to sign in again; the same account picks up where it left off. A 404 means I'm no longer in that mess (removed, or I left on another phone): its copy and its waiting ops leave the phone.

### 8.3 Pulling

1. `GET /v1/messes/{id}/sync?since=N` returns every row with `version > N`, at most 2,000 per page, plus `hasMore` (details in section 17). With `&wait=S` (1–25) and nothing new, the server holds the answer until another phone changes the mess or S seconds pass (a long poll, section 18).
2. The phone applies a page in one SQLite transaction, saves the highest version as `N`, and `changes` goes up. A row older than the copy already on the phone is skipped (two pulls can overlap).
3. Ops still waiting in the outbox are applied again on top, so an unsent toggle doesn't flicker back.

### 8.4 When it runs

- **While the app is on screen:** a loop for the current mess: send the outbox, then a long poll (`wait=20`). Another phone's change reaches this one in about a second (measured: 0.33 s on the same machine, including the 0.3 s send delay). With no network or no answer it tries again after 1 s, 2 s, 4 s… up to 30 s, and at once when the network comes back.
- **0.3 seconds after a local change**, so changes made close together go up as one batch.
- **When the app comes to the front:** `GET /v1/me` as well, to see roles and messes changed elsewhere.
- **"Sync now"** in the menu.
- **Through `JobScheduler`** (any network) when changes are waiting and the app goes to the back or a send fails: it sends every mess's outbox, even with the app closed, and asks to run again later while anything is left.

The loop stops when the app goes to the back, so a phone in a pocket makes no requests. Push notifications (FCM) can later tell a closed app to pull, but v1 doesn't need them.

### 8.5 Conflicts

The server's order wins (last write). Meals are unique on member + day +
meal type, so two phones can never create two rows for the same meal.
Every change is in the activity log, so nothing is lost silently.

### 8.6 What the phone keeps

- The open month and the one before it, in full.
- `period_results` for every closed month.
- Older months' details are fetched when you open them.

A busy month's first sync is under 100 KB gzipped. After that, each sync is a few hundred bytes.

## 9. Meal locks and time

- A meal type's cutoff is `cutoff_day_offset` + `cutoff_minute` in
  Asia/Dhaka. For example, offset 0 and minute 540 means 9:00 AM the same
  day; offset −1 and minute 1320 means 10:00 PM the day before.
- **MealLockJob** (`@Cron` every minute) takes a Postgres advisory lock, so
  only one copy runs even if a second server is ever added. Then, for each
  mess, day and meal type whose cutoff has passed and that isn't locked
  yet, it does the following in one transaction:
  1. writes a meal row from the default for every member present that day who has no row,
  2. sets `locked` and copies the meal type's current `weight` onto every row,
  3. adds a row to `meal_locks`.
- Running the job twice changes nothing. After the server has been down, the job catches up when it starts.
- The phone shows a meal as locked when the server says so, or when the
  phone's clock (in Dhaka time) has passed the cutoff. The server still has
  the final word.
- **Today's expected count** for the cook = locked meals + the choices or
  defaults for meals not locked yet.

## 10. API

| Method | Path | What it does | Who |
| --- | --- | --- | --- |
| POST | `/v1/auth/google` | Google ID token → session token | Anyone |
| POST | `/v1/auth/logout` | Ends this session | Signed in |
| GET | `/v1/me` | Me and my messes | Signed in |
| PATCH | `/v1/me` | Changes my own name | Signed in |
| DELETE | `/v1/me` | Deletes my account | Signed in |
| POST | `/v1/messes` | Creates a mess (I become the Owner) | Signed in |
| POST | `/v1/join` | Joins with a code | Signed in |
| POST | `/v1/messes/{id}/invites` | Makes a code (optionally for claiming a member without the app) | Owner, Manager |
| GET | `/v1/messes/{id}/sync?since=N&wait=S` | Changes after version N; with `wait` (1–25 s), waits for one when there's none yet | Members |
| POST | `/v1/messes/{id}/ops` | Applies a list of ops; returns a result per op | Members (checked per op) |
| POST | `/v1/messes/{id}/members/{m}/role` | Sets Manager or Member | Owner |
| POST | `/v1/messes/{id}/owner` | Hands over ownership | Owner |
| DELETE | `/v1/messes/{id}/members/{m}?lastDay=N` | Removes a member: N is their last day (default today) | Owner |
| POST | `/v1/messes/{id}/leave` | Leaves the mess | Manager, Member |
| POST | `/v1/messes/{id}/periods/{p}/close` | Closes the month | Owner, Manager |
| POST | `/v1/messes/{id}/periods/{p}/reopen` | Reopens the latest closed month | Owner |
| GET | `/v1/messes/{id}/periods/{p}/result` | The server's MealMath result, for checks | Members |
| GET | `/health` | For the uptime check | Anyone |

Errors come back as `{ "error": "AFTER_CUTOFF", "message": "…" }`. The phone
shows its own text for each code, in English or Bangla. Every endpoint has a
request and response example in `shared/api/examples/`:
- the server's e2e tests check their responses match;
- the Kotlin tests check its API types read them.

## 11. Sign-in and security

- **Sign-in:**
  1. The phone gets a Google ID token through Credential Manager.
  2. `AuthService` checks it with `google-auth-library`: signature, audience (our client ID) and expiry.
  3. It finds or creates the user and returns a random 32-byte session token.
  4. The database stores only the token's SHA-256.
  5. Tokens last 90 days and are renewed on use. The phone keeps the token in private SharedPreferences.
- **Every request** passes three guards:
  1. `SessionGuard`: token → user.
  2. `MessMemberGuard`: user → membership in that mess → role. A user who isn't a member gets 404, so messes can't be discovered.
  3. `@Can(Action.X)`: the role is checked with `permissions.ts`. Ops are also checked one by one inside `ApplyOpService`.
- **Rate limits** (our `RateLimitGuard`): sign-in and join, 10 per minute per
  IP address; ops requests, 120 per minute per user. Behind Caddy,
  `TRUST_PROXY=1` so the phone's address is counted, not Caddy's.
- **Development sign-in:** with `DEV_LOGIN=true` the server also accepts
  `dev:<id>:<email>:<name>` as an ID token, so the app can be tested before the
  OAuth clients exist. The server refuses to start with it on when
  `NODE_ENV=production`, and a test checks that.
- **Invite codes:** 8 characters from an alphabet without look-alike
  characters (no 0/O or 1/I), expiring after 7 days.
- **Network and logging:**
  - HTTPS only, through Caddy with automatic certificates;
  - Postgres is never reachable from the internet;
  - Helmet headers on;
  - no request bodies in the logs.
- **Backups:**
  - every night, `pg_dump` is copied off the server and kept for 30 days;
  - a restore is tested once a month.
- **Deleting an account:**
  - removes the email, photo and sessions;
  - in each mess, the person becomes a member without the app under the name the mess used, so past months still add up.
- **Secrets:** the release key and the server's `.env` are never committed.
  Create them in an editor; never paste passwords into chat or into shell
  commands (a lesson from DayBook).

## 12. Inside the app (DayBook's patterns)

- `MealBookApp` holds `MealDb`, `Settings`, `Session`, `SyncEngine` and the
  data objects (`Meals`, `Costs`, `Deposits`, …).
- Screens read with `rememberQuery`. Writes go through the data objects. In
  one `db.write {}` they write the local row, add the op to the outbox and
  raise `changes`. Then they tell the SyncEngine.
- The dashboard runs `MealMath.calculate` on local data inside
  `rememberQuery`. It is fast enough for the main thread at this size,
  which is measured in Phase 0.
- Network calls run on `Dispatchers.IO`, never on the main thread.
- Navigation: a back stack of route strings, e.g.
  `month?id=…`, `meals?member=…&day=…`. Screens slide in from the right and
  Back pops one.
- Theme: the green tokens in `DESIGN.md`, with light and dark mode and
  DayBook's text sizes.
- Sync status:
  - a small "not sent yet" mark on waiting items;
  - an "Offline" strip when there's no network, or "Can't reach the server" when there is a network but no answer, with the number of changes waiting;
  - the time of the last sync on Home and in the menu.

## 13. Speed and size rules

- **App:**
  - No new library goes in without measuring the APK before and after. Both sizes go in the phase log.
  - R8 and resource shrinking are on for release builds.
  - Meal sheet: fixed-size cells, one shared horizontal scroll, `LazyColumn` for members, and a changed cell redraws only itself (spike S3).
  - Sync never blocks the screen: the UI only reads SQLite.
- **Server:**
  - Each op is one short transaction.
  - Sync reads use the (mess_id, version) indexes.
  - One server process holds about 100 MB of memory.

## 14. Testing

| Where | What | How |
| --- | --- | --- |
| `shared/fixtures` | The cases both rule copies must pass | JSON files, run by both test suites |
| `android/core` | Split, MealMath, Cutoff, Permissions, Validate, Money, Dates | JUnit on the JVM: all shared fixtures, 10,000 random months, reading the API examples |
| `server` (unit) | The same rules in TypeScript | Vitest: all shared fixtures, 10,000 random months |
| `server` (e2e) | Every op × every role (allowed and refused), cutoff, closed month, lock job run twice, sync paging, close and reopen, responses vs API examples | Vitest + supertest against a real local PostgreSQL: `npm run test:e2e` (`server/test/e2e/README.md`) |
| `android/app` | Database, outbox, SyncEngine against a fake server, screens at 360×760 dp (light, dark, Bangla) | Robolectric; set `MEALBOOK_SHOTS` to save PNGs, as `DAYBOOK_SHOTS` did |
| End to end | Two app instances and the real local NestJS server: join, change, go offline, come back, agree | Robolectric tests with the server running beside them in the cloud |
| Phone | Everything in that phase's checklist | `PHASE-N-CHECKLIST.md` on the Vivo Y11 |

Tests use made-up names only. Never put real khata data in the repo.

## 15. Deployment

- **Server machine:** a VPS with 1 vCPU and 2 GB of RAM, in Singapore. That
  is enough for thousands of messes.
- **`deploy/docker-compose.yml`:**
  - `caddy` (HTTPS, ports 80/443);
  - `server` (a multi-stage `server/Dockerfile` on the Node LTS image, which runs `node dist/main.js`);
  - `postgres`, with its data in a volume.
- **`.env`** (never committed) holds the database URL, the Google client ID
  and the domain.
- **Deploying:** `git pull && docker compose up -d --build`. drizzle-kit
  migrations run before the server starts.
- **Monitoring:**
  - a free uptime check on `/health`;
  - `docker compose logs`;
  - a daily line in the log with counts (messes, ops, errors).
- **Cost:** about US$6–12 a month for the VPS and backup storage, plus a
  domain at about US$10 a year.

## 16. Not using

| Not using | Why |
| --- | --- |
| Plain Express | Nest runs on Express anyway and adds the guards, modules, pipes, jobs and test setup we'd otherwise build by hand (section 2) |
| MongoDB | The data is relational (members, meals, months), and closing a month needs transactions across many rows plus SUM queries. PostgreSQL does this simply, and Drizzle keeps it feeling like TypeScript. |
| Prisma, TypeORM | Prisma brings a separate query engine and makes partial unique indexes awkward; TypeORM is heavier and looser. Drizzle is thin and close to SQL. |
| Firebase Firestore, Supabase | Money totals and month locks need SQL transactions. The rules would live in security rules or SQL functions, not in our tested code. |
| Room, KSP, Hilt, Koin, a navigation library (app) | The same reasons as DayBook: size, build time, and not needed at this scale |
| Retrofit, OkHttp (app) | `HttpURLConnection` is enough for small JSON calls and adds nothing to the APK |
| Material 3, chart libraries (app) | Our own components are smaller and match the design |
| WorkManager (app) | The platform's `JobScheduler` and `AlarmManager` cover our two background jobs |
| A QR or camera library | Joining uses a code or link in v1. QR comes later. |
| Microservices, Redis, GraphQL | Far more than one small server needs |
| FCM in v1 | Phones sync when opened and every 30 s while open. Push can come in v1.1. |

## 17. Server details decided in Phase 1

**One mess at a time.** Every write to a mess runs in a transaction that
first takes `pg_advisory_xact_lock(1, hashtext(mess_id))` (`inMessTx` in
`db/db.ts`). Writes to one mess therefore happen one after another and take
their versions in commit order. That is what makes sync safe: a snapshot
that sees version N of a mess also sees everything below N, so "changes since
N" never skips a row. Different messes don't wait for each other.

**Ops** (`POST /v1/messes/{id}/ops`, body `{ "ops": [{ "opId", "type", "payload" }] }`, 1–200 ops):

- The payload of each op type is a zod schema in `server/src/ops/op-schemas.ts`;
  `shared/api/examples/ops-*.json` has a real example of each.
- Each op is its own transaction, run in order. Its result is stored in
  `applied_ops`, refusals too, so a resend gets exactly the first answer. An
  `opId` already used by another user or mess is refused `OP_ID_REUSED`.
- The handler runs inside a savepoint: if it refuses half way, its writes are
  undone and only the refusal is kept.
- Results: `{ "opId", "status": "ok", "version", "skipped"? }` or
  `{ "opId", "status": "refused", "error", "message" }`. `version` is the
  newest version the op wrote (its activity line). The whole request is 200
  even if some ops are refused; only a bad envelope is a 400.
- Refusal codes: `FORBIDDEN`, `AFTER_CUTOFF`, `MONTH_CLOSED`, `OUT_OF_RANGE`,
  `NOT_PRESENT`, `NOT_FOUND`, `INVALID`, `NOT_PENDING`, `MEAL_TYPE_OFF`,
  `MESS_FULL`, `CONFLICT`, `OP_ID_REUSED`. Plain endpoints can also answer
  `UNAUTHORIZED`, `OWNER_MUST_TRANSFER`, `NEEDS_ACCOUNT`, `RATE_LIMITED`,
  `INTERNAL`.

**The checks, in short** (all in `ops/*-ops.ts`):

| Check | Rule |
| --- | --- |
| Days | Before the mess's first month or more than 400 days ahead → `OUT_OF_RANGE`. Inside a closed month → `MONTH_CLOSED` (for an edit, the old day and the new day). |
| Meals | A member may set only their own meals and defaults. After the cutoff, or once the day is locked, only the Owner or Manager (`AFTER_CUTOFF`). Not on a day the member isn't in the mess (`NOT_PRESENT`). Not for a meal type that is off, unless that day was already locked (`MEAL_TYPE_OFF`). Sending the same meal again is a no-op. |
| Off from…to… | `SetMealsRange`: at most 62 days and 6 meal types. Cells that can't change are skipped and listed in `skipped` with their reason; the rest change. Off also clears guest meals; on keeps them. |
| Weights | An unlocked meal takes its type's weight now and again when it locks. A locked meal keeps its weight, even when the Manager edits it later. |
| Costs | `PERSONAL` needs `chargedMemberId`; other kinds must not have one. A Member's cost waits (`PENDING`), may be paid only by themselves or from the fund, and a personal one only charges themselves. |
| Deposits | A Member submits only their own, and never a refund (negative). |
| Changing entries | Owner and Manager: any entry. A Member: only their own, and only while it waits (`NOT_PENDING` after). Approve and Reject only work on waiting entries. |
| Members | At most 50 current members (`MESS_FULL`). A new member gets a default of 1 for every active meal type. |
| Meal types | 1 to 6 on at a time. A new or switched-on type starts locking from its next cutoff that is still ahead, so it never makes meals for the past. |
| Settings | A new month start day counts from the next month (Phase 5). |

**Sync** (`GET /v1/messes/{id}/sync?since=N&limit=L`, L ≤ 2000, default 2000):

```json
{ "changes": { "members": [ … ], "meals": [ … ] }, "next": 128, "hasMore": false, "serverTime": 1799467200000 }
```

- Tables with no changes are left out. Rows come in camelCase, oldest version
  first; times are epoch milliseconds; deletions are rows with `deleted: true`.
- It reads one snapshot (repeatable read). Each table gives at most L + 1 rows,
  they are merged by version, and the first L are sent; `next` is the last
  version sent.
- `serverTime` lets the phone see how far its own clock is off.

**MealLockJob** (`jobs/meal-lock.job.ts`, every minute):

- Only one copy runs: it holds `pg_try_advisory_lock(2, 0)` on its own
  connection while it works, and stops at once if another copy holds it.
- For each active meal type, it locks the days from
  max(`lock_from_day`, last locked day + 1) up to the last day whose cutoff has
  passed: `floor((now + 6 h − cutoff_minute) / 1 day) − cutoff_day_offset`.
  After downtime it catches up, at most 400 days per type.
- Each day of each type is one transaction under the mess lock: insert into
  `meal_locks` (if the row is there already, stop: that is why running twice
  changes nothing), then a meal from the default for every member present that
  day without a row (no default = 0), then lock every meal of that day and type
  with the type's weight. Closed months are left alone.
- Locks don't go into the activity log (they are not a person's change); phones
  see them as `mealLocks` rows.

**CleanupJob** (nightly, 03:17 Dhaka): expired sessions, op answers older than
120 days, invite codes expired more than 30 days ago.

**Accounts and memberships**

- A member is *current* while `left_day` is null or today or later. Former
  members get 404 for the mess, like strangers.
- Removing a member sets their last day, ends a Manager role, deletes their
  meals and duties after that day, and voids claim codes made for them. Their
  costs and deposits stay. Leaving is the same with today as the last day.
- Someone who left and joins again gets a new member row, so their earlier
  months still add up with the old one.
- Invite codes: 8 characters from `23456789ABCDEFGHJKMNPQRSTUVWXYZ` (no 0, 1,
  I, L, O), 7 days. A general code works for up to 50 joins; a claim code once.
  Joining twice with any code just returns the membership.
- Deleting an account: in each mess the member row loses its user (it becomes a
  member without the app, same name). An Owner's mess passes to the Manager,
  or else to the longest-standing current member with the app; with nobody
  else on the app, the row stays Owner. Then the user row is emptied (no
  Google id, email or photo; name "Deleted user") and its sessions deleted.
  Running it again finishes a half-done delete.
- Presets: 3 meals (Breakfast 0.5, 10 PM the day before; Lunch 1, 9 AM; Dinner
  1, 4 PM), 2 meals (Lunch, Dinner), Ramadan (Sehri 1, 10 PM the day before;
  Iftar 0.5, 2 PM; Dinner 1, 4 PM), with English or Bangla names (সকাল, দুপুর,
  রাত, সেহরি, ইফতার). All of it can be changed in settings.

**Development database** (`server/docker-compose.dev.yml`; it also runs the
API in a container on port 3002, with `DEV_LOGIN` on):

- PostgreSQL 16 on `127.0.0.1:5434`, user `mealbook`, no password. Not 5432
  or 5433, which other projects on the same laptop often use already.
  `MEALBOOK_PG_PORT` moves it, and the server, the e2e tests and drizzle-kit
  all follow (only when `DATABASE_URL` isn't set).
- MealBook records its migrations in its own table,
  `drizzle.mealbook_migrations`, not drizzle's default
  `drizzle.__drizzle_migrations`, which another project's database may have.
- On start the server refuses a database that already has tables but no
  MealBook migration record (another project's database, reached by a wrong
  `DATABASE_URL` or port), before writing anything to it.
- The e2e tests drop and make only a database named `mealbook…test…`.

## 18. App details decided in Phase 2

- **Long poll, not polling every 30 s.** `GET /sync?since=N&wait=S` (S at
  most 25) answers at once when something is new. Otherwise the request
  waits on an in-process signal (`MessEvents`) that every write to the mess
  raises after its transaction commits; the request listens before it reads,
  so a write can't slip between. A write that changes nothing the phones copy
  (an invite, say) doesn't end the wait. The wait holds no database
  connection, and ends early if the phone hangs up. One server process is
  enough for v1; with a second one, the signal would move to Postgres
  `LISTEN/NOTIFY`.
- **The phone's tables come from one list** (`core/.../api/SyncTables.kt`):
  the SQLite tables, the columns a sync row fills, and a test that every row
  in the sync examples has exactly those fields. The server and the phone
  can't drift apart without a test failing.
- **Kotlin API types** (`core/.../api/Api.kt`, `Ops.kt`) read every file in
  `shared/api/examples` in a test, and write the requests back exactly.
- **Ops change the phone's copy at once.** Phase 2 does this for the member
  ops (`AddMemberWithoutApp`, `RenameMember`); the others join with their
  screens in Phases 3 to 5. Until then an op only waits in the outbox and the
  next sync brings the server's result.
- **Online-only calls** (sign-in, create, join, invites, roles, ownership,
  removing, leaving) are in `Account`; after each the phone pulls at once.
- **The server's clock counts.** Each sync answer carries `serverTime`; the
  phone keeps the difference and uses it for cutoffs and locks, so a phone
  whose clock is wrong still shows the right lock.
- **Another account signing in** on the same phone wipes the previous
  account's copy and outbox first. The same account signing in again (after
  its session ended) keeps both.
- **Plain http stays allowed until Phase 7** (`usesCleartextTraffic`), so the
  phones can reach the server on a laptop over Wi-Fi. It comes from
  `mealbook.allowHttp` in `local.properties` (default `true`); Phase 7 puts
  the server on https and sets it to `false` for release.
- **Sharing an invite** sends a text message with the code (in two halves,
  `K7Q2-M9XA`). The Join screen finds the code in whatever is pasted (the
  whole message is fine). A tappable link needs our own domain for Android
  App Links, so it comes in Phase 7 with the live server.
- **Test sign-in** while the server runs with `DEV_LOGIN`: a name and an
  email on the sign-in screen make `dev:<id>:<email>:<name>` (the id comes
  from the email, so the same email is the same person on every phone).
  Google sign-in shows once `mealbook.googleWebClientId` is set. The server
  address can be changed on the sign-in screen and in Settings.
