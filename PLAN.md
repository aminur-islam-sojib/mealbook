# MealBook — Build Plan

Status: **Decisions made (14 Dec 2026). Next: Phase 0.** App name: **MealBook**. Server: **NestJS + PostgreSQL**. Look: the **green theme** (`DESIGN.md`).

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
3. An empty GitHub repo (e.g. `mealbook`), with GitHub connected to Claude.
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
