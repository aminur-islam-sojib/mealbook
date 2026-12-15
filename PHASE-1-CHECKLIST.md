# Phase 1 checklist

Phase 1 is the **server core**: the NestJS server on PostgreSQL that every
phone will talk to. Sign-in, messes, invites, roles, every change ("op") with
all its checks, sync, the meal-lock job and the activity log.

**The app didn't change in this phase**, so there is nothing new to try on the
phone. The Phase 0 APK is still the current one.

Reply with **"Everything is fine, start phase 2"**, or send what's wrong, plus
your answers to section 4 if you want anything changed.

---

## 0. Unzip

1. **Delete the old `mealbook` folder first**, then unzip `mealbook-phase1.zip`.
   It holds the whole repo (Phase 0 and Phase 1).
2. If you keep it in your own git repo, commit it as one "Phase 1" commit.

## 1. What Claude already checked in the cloud

| Check | Result |
| --- | --- |
| Server rules: every shared fixture, 10,000 random months, config, ids, lock days | ✅ 365 tests, all pass |
| Server end to end on a real PostgreSQL 16 | ✅ 206 tests, all pass |
| …every op × every role (Owner, Manager, Member), allowed and refused; a refused op writes nothing | ✅ 96 cases: 32 situations × 3 roles |
| …every endpoint × every role | ✅ 21 cases |
| …two clients see each other's changes; paging gives every change exactly once | ✅ |
| …the lock job is safe to run twice, and with two copies at once | ✅ |
| …cutoffs to the millisecond, closed months, "off from…to…", money rules, resending the same op | ✅ |
| …a request and response for every endpoint and op in `shared/api/examples` (42 files) | ✅ checked on every run |
| A real run of the built server: migrations on start, sign-in, a mess in Bangla, ops, sync, bad input | ✅ |
| `DEV_LOGIN` can't be turned on in production | ✅ the server refuses to start |
| Rebuilt and retested from a clean unzip of the zip | ✅ |

## 2. On your computer (optional, 15 minutes)

You'll need this for **Phase 2's phone test** anyway (the phones talk to the
server on your laptop over Wi-Fi), so it's worth trying now.

You need **Node.js 24** and **Docker Desktop**.

```bash
cd mealbook/server
```

```bash
npm ci
```

```bash
npm test
```

- [ ] Ends with `Tests  365 passed (365)`.

Start PostgreSQL in Docker (it keeps running in the background). Run this
from `server/`, like every command here:

```bash
docker compose -f docker-compose.dev.yml up -d
```

- [ ] It ends with `Started` for postgres. MealBook's
      database listens on port **5434**. If you see `address already in use`,
      something else has 5434: pick another port with
      `export MEALBOOK_PG_PORT=5435` and run every command below in that same
      terminal. Don't go on to the tests until this step works.

```bash
npm run test:e2e
```

- [ ] Ends with `Tests  206 passed (206)` (takes about 30 seconds).

Run the server:

```bash
npm run build
```

```bash
DEV_LOGIN=true npm start
```

On Windows PowerShell the last command is two:

```powershell
$env:DEV_LOGIN="true"
```

```powershell
npm start
```

- [ ] It prints `MealBook server on port 3000 (DEV_LOGIN on)`.
- [ ] `http://localhost:3000/health` in a browser shows `{"ok":true,…}` with
      today's `dhakaToday`.

Stop it with Ctrl+C. `docker compose -f docker-compose.dev.yml down`, run
from `server/`, stops PostgreSQL (your data stays).

## 3. Look through (optional)

- `shared/api/examples/`: what the app will send and get back. For example
  `ops-SetMeal.json` (turn tomorrow's lunch off), `ops-refused.json` (too late:
  after the cutoff), `sync.json` (what a phone downloads).
- `docs/ARCHITECTURE.md` section 17: every server rule decided in this phase,
  in one place.
- `docs/PLAN.md`, "Phase 1 log".

## 4. Choices I made that you may want to change

These follow the PRD; where it didn't say, I picked what most messes do.
Say if any is wrong for the messes you know.

| Choice | Now |
| --- | --- |
| Ramadan preset | Sehri **1** (cutoff 10 PM the day before), Iftar **0.5** (2 PM), Dinner **1** (4 PM). Editable per mess. |
| Bangla meal names | সকাল, দুপুর, রাত, সেহরি, ইফতার |
| A new member's meals | Every meal **on** by default (they turn off what they don't want) |
| A member submits a bazar "paid from the fund" | Allowed (e.g. on bazar duty with fund money), waits for approval |
| A member submits a refund | Not allowed: only the Owner or Manager records refunds |
| Invite codes | 7 days; a general code works for up to 50 joins, a claim code once |
| A brand-new mess | Locks start from the next cutoff still ahead, so today's lunch isn't counted from defaults if the mess is made at 10 AM |
| When the Owner deletes their account | The Manager becomes Owner; with no Manager, the longest-standing member with the app |

## 5. What I need before Phase 2

Phase 2 is the app talking to this server: sign-in, create or join a mess,
local SQLite, the outbox and sync. It isn't blocked, but these make its phone
test real:

1. **The Web client ID** from Google Cloud (`docs/GOOGLE-SIGN-IN.md`, step for
   the "Web application" client). It looks like
   `123456789012-abc….apps.googleusercontent.com`. Send only the ID, **never
   the client secret**. Without it, Phase 2 uses development sign-in.
2. The Phase 0 phone results, if you haven't sent them yet: S1 sign-in screen,
   S2 round trip time, S3 meal sheet frame rate.
3. Khata photos still help whenever you have them (names blurred is fine).
