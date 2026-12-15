# MealBook — Build Plan

Status: **Phase 2 built (15 Dec 2026): the app signs in, makes or joins a mess and syncs with the server, offline too (`PHASE-2-CHECKLIST.md`). Next: Phase 3 (meals).** Phase 1 done 15 Dec, Phase 0 done 14 Dec. App name: **MealBook**. Server: **NestJS + PostgreSQL**. Look: the **green theme** (`DESIGN.md`).

**Goal: by the end of March 2027, MealBook is on the Play Store, and at
least 10 real messes have run a full month in it with the same numbers as
their paper khata.**

Reference: DayBook (`aminur-islam-sojib/dailybook`, folder `kotlin/`) for the
theme, components, navigation, database style, tests and delivery.
Docs: `PRD.md` (what we build), `ARCHITECTURE.md` (how it's built), `DESIGN.md` (the green look and its mockup).

---

## 1. How we work (as with DayBook)

- **Who does what.** Claude writes the code, builds the APK and runs every
  test in the cloud, including a local copy of the server. You install the
  APK on the test phone, go through the phone checklist, and reply
  "Everything is fine, start phase N" or send what's wrong (screenshots
  help).
- **One phase per request.** Every phase builds, installs and works on its
  own. Money logic gets tests first.
- **Effort.** High for the plan, the data, MealMath and sync (phases 0, 1,
  2, 4, 5). Medium for screens and polish (3, 6).
- **End of every phase:**
  - all tests pass;
  - the release APK size is recorded;
  - a `PHASE-N-CHECKLIST.md` comes with the APK;
  - a "Phase N log" is added at the end of this file.
- **Delivery through git this time.** Connect GitHub to Claude so Claude
  can push each phase to a branch; you review, merge and pull.
  - If that isn't possible: a zip of the whole repo, and **delete the old
    folders before unzipping**. Leftover old files caused DayBook's last
    build to break.
- **Your own changes.** If you change code yourself, or with another AI
  tool, push it before asking for the next phase, so Claude starts from
  your latest code.
- **Server.** During phases 0–6 the server only runs in the cloud for
  tests. In phase 7 you put it on a VPS with copy-paste commands.

## 2. What I need from you before Phase 0

1. ~~Your answers to the decisions in section 8.~~ ✅ Done 14 Dec.
2. **Photos of 3–5 real khata pages or Excel sheets** from any mess you
   know (blur the names if you like). They become the test cases MealMath
   must match.
3. ~~An empty GitHub repo, with GitHub connected to Claude.~~ You chose a
   zip per phase instead (14 Dec); you commit it to your own repo.
4. In Phase 0, together: a free Google Cloud project and an OAuth client for
   sign-in. These are the same steps as DayBook's Drive setup.

## 3. Phases

| Phase | What we build | Done when |
| --- | --- | --- |
| **0. Foundation** | Repo with `android/` (Gradle: `core`, `app`), `server/` (NestJS) and `shared/fixtures/`; the green theme from `DESIGN.md` on DayBook's components and navigation; Money, Dates, BanglaDigits; `Split`, `MealMath`, `Cutoff`, `Permissions` and `Validate` **in Kotlin and in TypeScript**; khata fixtures, 200 random months and the role table as shared JSON; spikes S1–S4 (section 5); Google OAuth client with the debug key | Both languages pass every shared fixture to the paisa; each also passes its own 10,000 random months where the balances add up to the cash in hand; empty APK measured; S1–S4 decided |
| **1. Server core (NestJS)** | Drizzle schema and migrations; Google sign-in → session; guards (`SessionGuard`, `MessMemberGuard`, `@Can`); create a mess, invites, join, members without the app, roles and ownership; the ops endpoint with zod schemas and every check; sync pull; MealLockJob; activity log; API examples in `shared/api/examples` | Server tests cover every op × every role, allowed and refused; two test clients see each other's changes; the lock job is safe to run twice |
| **2. App: sign-in, mess, sync** | Sign-in screen; create or join (code + share link); local SQLite; outbox, SyncEngine and JobScheduler; Home skeleton; Members screen (roles, invite, add without the app); Offline strip | Two phones join the same mess and see each other within 2 s. In airplane mode, make changes; turn the network back on; both phones agree. |
| **3. Meals** | Meal types with presets (3 meals, 2 meals, Ramadan) and cutoffs; defaults; Today / Tomorrow card; My meals calendar with "off from…to…"; guest meals; locks; Meal sheet; today's count, shared as text with the cook | Turning off tomorrow's lunch takes 2 taps; after the cutoff a member can't change the meal (on the phone and on the server); a 30 × 31 sheet scrolls at 60 fps on the Vivo |
| **4. Money** | Costs (Bazar / Shared / Personal, from the fund or a member's own pocket); deposits and refunds; member submissions and approvals; duty roster; dashboard: meal rate, my balance with "How this was worked out", everyone's balances, Manager card with cash in hand | Dashboard numbers equal the MealMath fixtures; the balances add up to the cash in hand on every screen; adding a bazar takes 3 taps + the amount |
| **5. Month close** | Close month (summary, warnings, choose next month's manager); `period_results`; carry forward; reopen the latest month; past months; month report; activity screen | A closed month can't be changed on the phone or the server; the next month starts with the right carried amounts; reopen → fix → close gives the right numbers |
| **6. Reports and polish** | Share the report as an image or PDF; cutoff reminders; Bangla text and Bangla digits; settings (theme, text size, language, delete account); empty states; Undo everywhere; app icon and name | Every **Must** in the PRD works in English and Bangla; every target in PRD section 10 is met on the Vivo |
| **7. Server live and beta** | VPS with Docker Compose, Caddy, backups and an uptime check; release key and its OAuth client (same steps as DayBook's `RELEASE-KEY-AND-DRIVE.md`); privacy policy and account-deletion page; Play Console closed test; beta with 10–15 messes for all of February | The beta exit rules in section 6 are met |
| **8. Play Store launch** | Fix what the beta found; AAB; store listing in Bangla and English with screenshots; Data safety form; apply for production access | MealBook is live on the Play Store, with crash-free sessions at 99.5% or more in the first 2 weeks |
| After launch (v1.1+) | Push notifications, receipt photos, phone sign-in, QR join, notices, paying through bKash, web dashboard | Chosen from beta and user feedback |

## 4. Calendar

Claude needs about 20–60 minutes per phase. The calendar is set by your
testing time and by one fixed thing: **the beta has to cover a whole month.**

| Dates | Work | Milestone |
| --- | --- | --- |
| 15–19 Dec | Phase 0 | Hisab engine proven against real khata pages |
| 20–31 Dec | Phases 1–2 | Two phones share one mess |
| 1–14 Jan | Phases 3–4 | Meals and money work end to end |
| 15–27 Jan | Phases 5–6 | Feature complete, in English and Bangla |
| 28–31 Jan | Phase 7, part 1 | Server live; closed test open; beta messes installed |
| 1–28 Feb | Phase 7, part 2: **beta** | 10+ messes run February in MealBook as well as on paper |
| 1–7 Mar | Compare February with paper; fix | Numbers match; apply for production |
| by 25 Mar | Phase 8 | **Live on the Play Store, so new messes can start April in it** |

Notes:

- **Ramadan** starts around 8 Feb 2027, during the beta. Messes will switch
  to Sehri / Iftar meal types mid-month, which is a good real test of meal
  types and weights changing mid-month.
- **Eid ul-Fitr** is around 9–10 Mar. Many members go home, so launching
  after Eid, ready for April, is better than launching during it.
- **If the build slips** past 31 January, the beta moves to March (after Eid
  it may be patchy) and the launch moves to late April. Missing a few days
  in January costs a month, so phases 0–6 are kept small.

## 5. Spikes (small experiments in Phase 0, before committing)

| Spike | Question | Pass if |
| --- | --- | --- |
| S1 Google sign-in | Does Credential Manager's Google sign-in work on the Vivo (Android 9), and what does it add to the APK? | Signs in; adds under 500 KB |
| S2 Sync round trip | Phone → local server → second phone | Under 2 s, including on a slow (3G-like) connection |
| S3 Meal sheet | 30 members × 31 days grid, with each cell tappable | 60 fps on the Vivo; tapping a cell redraws only that cell |
| S4 Empty app size | Theme + sign-in + networking + SQLite, nothing else | Release APK under 2 MB |

## 6. Beta plan (February 2027)

- **Who.** 10–15 messes: friends, office colleagues, university halls. The mix:
  - 4–6 person flats and 10–20 person messes;
  - 1–2 family homes;
  - at least one mess with 2 meals a day;
  - at least 2 messes where someone doesn't use the app.
- **How.** Each mess runs February in MealBook and keeps its paper khata as usual.
  - The app goes out through the **Play Console closed test**.
  - New personal developer accounts must have at least 12 testers opted in
    for 14 days in a row before they can publish to production (check the
    current rule in Play Console). The beta covers this.
- **Support.**
  - A WhatsApp group for install help.
  - A short check-in every week.
- **Comparing numbers.** On 1 March, each mess's February numbers are
  compared with its paper khata, line by line. Every difference is checked:
  - our bug → fixed first;
  - a paper mistake → noted;
  - a rule we didn't support → added.
- **We track:**
  - crashes;
  - refused changes (are the cutoffs right?);
  - minutes the manager spends per day;
  - what people ask for.
- **The beta ends when:**
  - every mess's numbers match, or the difference is explained;
  - crash-free sessions are at 99.5% or more;
  - no data has been lost.

## 7. Risks

| Risk | What it would cause | What we do |
| --- | --- | --- |
| Messes do the hisab differently from what we assumed | Wrong numbers, lost trust | Real khata pages before any code (section 2); settings for weights and split; the beta compares with paper |
| Members don't install the app | The manager does everything, and the app is just a calculator | Members without the app; a fast Meal sheet; report sharing on WhatsApp |
| Arguments about the cutoff when a phone is offline | Disputes | The server's clock decides; a "not sent yet" mark; the Owner or Manager can always fix it, and the fix is logged |
| Server goes down | Members can't sync | The app works offline and sends later; uptime check; nightly backups; a restore tested every month |
| Data loss | The worst possible outcome | Backups; closed months stored as `period_results`; the activity log keeps "before" values |
| APK grows | Slower and bigger on cheap phones | Size measured every phase; no library without a measurement |
| The Kotlin and TypeScript copies of the rules drift apart | Phone and server show different numbers | Both must pass the same `shared/fixtures` files; a rule change isn't done until both test suites pass |
| Claude hits a usage limit mid-phase (it happened with DayBook) | A half-finished phase | Small phases; this file and the phase logs are the memory; every phase ends in a working state |
| Google sign-in setup (SHA-1, consent screen) | Sign-in fails on release builds | Set up with the debug key in Phase 0 and the release key in Phase 7, following the DayBook steps |
| Build slips past January | Beta and launch move a month (section 4) | Keep phases small; Should items can move to v1.1 |

## 8. Decisions (answered 14 Dec 2026)

You said "go with your recommendations", so every row below is decided.

| Question | Answer | Effect on the plan |
| --- | --- | --- |
| App name | ✅ **MealBook** | Package `app.mealbook`. Check the Play Store listing name again before release. |
| Where data lives | ✅ **On the phone first, then uploaded to PostgreSQL.** Accounts (sign-in) are stored in PostgreSQL. | Every change saves in the phone's SQLite at once and uploads in the background (ARCHITECTURE section 8). The app works offline after the first sign-in. |
| Server | ✅ **NestJS + PostgreSQL + Drizzle** | The rules are written in Kotlin and TypeScript, kept equal by shared test files |
| Database | ✅ **PostgreSQL** (server); Android's own SQLite (phone copy) | No MongoDB, no Firebase |
| Hosting | ✅ **One VPS in Singapore**, about US$6–12 a month | You need a payment card for the VPS and a domain (about US$10 a year), by Phase 7 |
| Sign-in | ✅ **Google only in v1** | Phone OTP later, because each SMS costs money |
| Language | ✅ **English and Bangla in v1** (Bangla complete by Phase 6) | `strings.xml` from the first screen |
| Look | ✅ **The green theme from your reference image** | Colours, shapes and parts in `DESIGN.md`; mockup on the canvas |
| Test phone | ✅ **Vivo Y11** (Android 9, 3 GB RAM, 360×760 dp) | Every speed target is measured on it |
| Code delivery | ✅ **Through GitHub**: Claude pushes each phase to a branch | Until GitHub is connected, each phase comes as a zip (delete the old folders before unzipping) |
| Repo | ✅ **Private** repo `mealbook` under your account | Nothing secret is ever committed either way |
| Mess size | ✅ **Designed for 30 members, hard limit 50** | Meal sheet and sync are tested at 30 |
| Play Console | ✅ **A personal developer account** (US$25, one time), opened in January | Needed for the closed test in February |

---

## Phase logs

Each phase adds a short log here: what was built, the test count, the APK
size, decisions made along the way, and anything left for later.

### Phase 0 log (14 Dec 2026)

**Built**
- `shared/fixtures/`: 7 hisab months (the PRD worked example, rounding,
  weights/guests/statuses/own pocket/refunds, join and leave with shared
  costs by days, bazar without meals, id order and ties, biggest
  remainder), 200 seeded random months, and the permission, cutoff, date
  and input-limit tables. The hand-made months and the 200 random ones were
  also checked by a third, independent calculation (Python): 0 differences.
- `server/`: NestJS 12 on Node 24 (ES modules, as the official starter),
  TypeScript 6, Vitest 5. The rules in `src/rules` (Split, MealMath, Dates,
  Cutoff, Permissions, Validate), `GET /health`, and the seeded
  random-fixture script.
- `android/core`: the same rules in plain Kotlin (`model/`, `rules/`), plus
  Money (lakh grouping: ৳1,20,000), Dates and BanglaDigits.
- `android/app`: the green theme on DayBook's patterns (tokens, scaled
  type, AppText, Card, HeroCard, StatTile, PillButton, Chip, Toggle,
  BalanceAmount, back stack, snackbar), our own line icons as SVG paths (no
  icon font), English and Bangla strings, and the Phase 0 check screen with
  the worked example worked out live by `core`.
- Spikes: S1 Credential Manager sign-in screen, S2 server ping, S3 a
  30 × 31 meal sheet with a frame counter, S4 size on screen.
- `docs/GOOGLE-SIGN-IN.md`; a shared debug key in `android/app/debug.keystore`
  so every build has the same SHA-1 for the OAuth client.

**Tests:** server 353 · Kotlin core 16 (each fixture file is one test;
10,000 random months and 10,000 splits on each side) · app screens 4
(light, dark, Bangla, every spike) · all pass.

**APK:** release **1,622,086 bytes (1.62 MB)**. Without the sign-in libraries
it would be 1.17 MB, so sign-in costs 450 KB (S1 budget: 500 KB). Keeping
only English and Bangla resources saved 230 KB.

**Decisions along the way**
- NestJS 12 is ES-modules only, and its starter moved from Jest to
  **Vitest**; we follow it (ARCHITECTURE.md updated). Built with plain `tsc`,
  no Nest CLI.
- Drizzle, `pg`, zod and the other server libraries are added in Phase 1,
  when they are first used.
- Credential Manager stays on **1.6.0**, the newest stable (1.7.0 is alpha).
- Phase 0 allows plain `http` (for the laptop ping). Remove it in Phase 2.
- Tile amounts shrink to fit: Bangla digits are wider and were cut off.
- The S3 frame counter only runs while a scroll is moving, so it costs
  nothing when the sheet is still.

**Spikes, measured in the cloud:** S4 ✅ (1.62 MB < 2 MB), S1 size ✅
(450 KB < 500 KB). **On the phone, still to do:** S1 sign-in (needs the
OAuth clients), S2 round trip, S3 frame rate.

**Left for later:** real khata pages as fixtures (when you send photos);
the release key and its OAuth client (Phase 7).

### Phase 1 log (15 Dec 2026)

**Built** (all in `server/`; the app is unchanged)
- **Database:** 16 tables in Drizzle (`src/db/schema.ts`): the 12 that phones
  copy, plus `users`, `sessions`, `invites` and `applied_ops`. One migration,
  `drizzle/0000_init.sql`, run automatically when the server starts.
  `docker-compose.dev.yml` gives a PostgreSQL 16 for development and tests.
- **Sign-in:** Google ID token → our own session token (only its SHA-256 is
  stored; 90 days, renewed on use at most once a day); logout; development
  sign-in with `DEV_LOGIN=true`, which the server refuses in production.
- **Guards:** `SessionGuard`, `MessMemberGuard` with `@Can(action)` (strangers
  and former members get 404), and `@RateLimit` (10 sign-ins or joins a minute
  per IP, 120 ops requests a minute per user).
- **Endpoints:** me (get, rename, delete account), create a mess from a preset
  in English or Bangla, invite codes (general and claim), join, set the
  Manager, hand over ownership, remove from a date, leave.
- **Ops:** all 18 op types, each with a zod schema and every check from
  PRD section 8 and ARCHITECTURE section 17: role, cutoff, lock, closed month,
  day range, presence, meal type on/off, limits, member-submission rules. Each
  op is its own transaction; every answer is stored so a resend gets the same
  answer.
- **Sync pull:** one snapshot, paged by version, nothing skipped even while
  other phones write.
- **MealLockJob** every minute (plus a nightly **CleanupJob**), and the
  **activity log** for every change, with before and after.
- **`shared/api/examples/`:** 42 real request/response pairs, one per
  endpoint and per op, recorded by a test and checked on every run.

**Tests:** server unit **365** (the Phase 0 rules plus config, ids and lock
days) · server end to end **206**, on PostgreSQL 16 (every op × every role
allowed and refused, every endpoint × every role, two clients, paging, the
lock job run twice and twice at once, API examples) · all pass. Kotlin and
app tests are unchanged from Phase 0. A real run of the built server
(migrations on start, sign-in, a mess, ops, sync, bad input) also worked.
`npm audit`: 0 issues in the server's runtime dependencies; 4 moderate in an
old esbuild inside drizzle-kit, a development tool that only writes migration
files (the affected esbuild dev server is never run).

**APK:** unchanged: Phase 1 doesn't touch the app (still 1,622,086 bytes).

**Decisions along the way**
- **Every row gets its own version** (insert: the next number; update: a new
  one), and **every write to a mess holds that mess's lock**. Together these
  make paged sync exact: a page never splits a version and never skips a row.
- **Own rate-limit guard** instead of `@nestjs/throttler`: our limits are per
  user after sign-in and must follow the test clock.
- `updated_by` and the activity log's actor are **member** ids, so a deleted
  account still shows the name the mess knew.
- A meal type has a **`lock_from_day`**: a new or switched-on type starts
  locking from its next cutoff that is still ahead, so it never makes meals
  out of defaults for the past (e.g. a mess created at 10 AM doesn't get
  today's lunch locked from defaults).
- **"Off from…to…"** never fails as a whole for one bad cell: cells past the
  cutoff, in a closed month or on a day the member isn't in the mess are
  skipped and listed back to the phone.
- Two error codes added for the plain endpoints: `OWNER_MUST_TRANSFER`
  (leaving as Owner) and `NEEDS_ACCOUNT` (a Manager or Owner must use the app).
- Removing a member deletes their meals and duties after their last day;
  their money entries stay. Someone who joins again gets a new member row.
- Deleting an account hands an Owner's mess to the Manager, or else to the
  longest-standing member with the app.
- New members get every meal type **on** (1) by default. A per-mess "defaults
  for new members" setting (PRD F3.3) is in Phase 3.
- Op answers are kept 120 days, longer than a session (90), so a phone can
  never resend an op whose answer is gone.

**Fix after your laptop run (15 Dec)**

Your laptop already had another project's PostgreSQL on port 5433, so
MealBook's Docker database couldn't start, and the tests and server reached
that other database instead. Fixed:
- MealBook's development database moved to port **5434** (`MEALBOOK_PG_PORT`
  to choose another); your Docker setup (database plus API container on port 3002) is kept.
- The server refuses to set up a database that already has another
  project's tables, and keeps its own migrations table
  (`drizzle.mealbook_migrations`).
- The e2e tests only ever drop a database named `mealbook…test…`.
- 3 unit and 2 end-to-end tests for these; rehearsed with Docker: another
  database on 5433, MealBook on 5434, then on 5435.

**Left for later**
- Month close, reopen and the result endpoint (Phase 5). Until then the open
  month from the mess's creation is the only month, and days after it are
  allowed.
- Deleting a whole mess (Owner): not in the v1 API list; decide in Phase 6.
- The Kotlin API types and the test that reads `shared/api/examples` (Phase 2).
- From you, before Phase 2's phone test: the **Web client ID** (not the
  secret) for real Google sign-in (`docs/GOOGLE-SIGN-IN.md`), and the S1–S3
  phone results if not sent yet. Until the client ID exists the app can use
  `DEV_LOGIN`.

### Phase 2 log (15 Dec 2026)

**Built**
- **Server: long poll.** `GET /sync?…&wait=S` (1–25 s) holds the answer until
  another phone changes the mess, so changes arrive in about a second without
  push notifications (ARCHITECTURE section 18). 7 new end-to-end tests; 2 new
  API examples (`sync-since-money.json`, `sync-wait.json`), 44 in all.
- **Kotlin API types** in `core` (`api/Api.kt`, `api/Ops.kt`): every request,
  answer and op payload, with kotlinx.serialization. A test reads all 44
  examples and writes the requests back exactly. **`SyncTables`**: one list
  of the 12 copied tables that makes the phone's SQLite tables and fills them
  from sync rows; a test checks every example row against it.
- **The phone's database** (`MealDb`, Android's own SQLite, no Room): the 12
  tables, the outbox, how far each mess is synced, and my messes.
- **Sync:** `Outbox` (a change and its op in one transaction), `SyncEngine`
  (send in order in batches of 200, long-poll pull, put waiting ops back on
  top, full re-sync after a refusal, 401 keeps everything, 404 removes the
  mess, the server's clock for cutoffs), `SyncJob` (JobScheduler, sends
  waiting changes when the network is back, even with the app closed),
  `Network` (the offline strip), `Account` (sign-in and the online-only
  calls).
- **Screens:** sign-in (Google once the client ID is set; test sign-in with a
  name and email while the server has `DEV_LOGIN`; the server address),
  start (create or join), create a mess (name, 3 meals / 2 meals / Ramadan,
  English or Bangla meal names, shared costs equal or by days), join (paste
  the whole message, the code is found in it), Home (today's meal types with
  their cutoffs and locks, members, invite, sync status, mess switcher),
  Members (roles, You, No app, Not sent yet, left; add without the app),
  a member (rename, Manager/Member, hand over ownership, remove from a date,
  claim code, leave), invite (code, share, copy), menu (my name, my messes,
  sync now, sign out with a warning when changes are unsent), settings
  (theme, text size, server address), and the offline strip. English and
  Bangla. The Phase 0 check screen and spikes are gone.

**Tests:** server unit **365** · server end to end **213** (206 + 7 long
poll) · Kotlin core **24** (16 + API examples, sync tables, invite codes) ·
app **27**: database 3 (every column of every example row stored and read
back), sync engine 12 (against a fake server: ack, refusal → undo, offline,
background job, put-back of waiting ops, 401, 404, paging, long poll, server
clock, older rows), screens 10 (light, dark, Bangla), and **two phones 2,
against the real server** · all pass.

**Phase 2's "done when", against the real server** (two phones in one
process, each with its own database, session and sync engine; `TwoPhonesE2eTest`):
- Two phones join the same mess (B pastes A's shared message): ✅.
- A change on one phone shows on the other in **0.33 s** (target 2 s),
  including the 0.3 s send delay. A rename back: also 0.33 s.
- A in airplane mode, both phones change things (including the same
  member's name): when A's network is back, both phones agree after
  **0.05 s**; the later rename wins, as decided (last write wins).
- A member's manager-only change is refused by the server, undone on the
  phone, and reported.

**APK:** release **1,709,398 bytes (1.71 MB)**, up 87,312 bytes from
1,622,086, for every Phase 2 screen, the sync engine and the generated JSON
code. Under the 2 MB target. No new library.

**Decisions along the way**
- **Long poll instead of asking every 30 s** (ARCHITECTURE section 8.4):
  seconds instead of half a minute, and no requests at all while the app is
  in the back.
- **Plain http stays allowed until Phase 7** (not removed in Phase 2 as the
  Phase 0 log said): the phones must reach the server on your laptop. It's
  now a switch in `local.properties` (`mealbook.allowHttp`, default true).
- **Share link:** Phase 2 shares a text message with the code; a tappable
  link needs our own domain (Android App Links), so it comes with the live
  server in Phase 7.
- **After a refusal the phone downloads the whole mess again** instead of
  trying to undo one op: simple, and always right.
- Codes are shown in two halves (`K7Q2-M9XA`); the Join screen reads the code
  in either form, inside any message, in English or Bangla. (The two-phone
  test found that a split code wasn't read: fixed, with tests.)
- The app's default server address is `http://10.0.2.2:3002`: your Docker API
  container, seen from the Android emulator. On a phone, type your laptop's
  address on the sign-in screen.
- Version **0.2.0** (code 2).

**Left for later**
- Meals (Phase 3) and money (Phase 4) ops change the phone's copy at once
  only when their screens come; until then they aren't used by the app.
- Real Google sign-in on the phone needs the **Web client ID** (not the
  secret). Until then: test sign-in.
- Waking a waiting long poll when the server shuts down (it ends by itself
  within 25 s; `docker compose stop` waits 10 s and then stops it anyway).
