# Phase 2 checklist

Phase 2 is the **app talking to the server**: sign in, create or join a mess,
the phone's own database, and sync that keeps working offline. Home shows the
mess, today's meal types and the members; the Members screens handle roles,
invites and people without the app. Turning meals on and off is Phase 3.

Reply with **"Everything is fine, start phase 3"**, or send what's wrong
(a screenshot helps), plus your answers to section 7 if you want anything
changed.

---

## 0. Unzip

1. **Delete the old `mealbook` folder first**, then unzip `mealbook-phase2.zip`.
   It holds the whole repo (Phases 0, 1 and 2), including your Docker files
   (`server/Dockerfile`, `server/.dockerignore`, and the `server` service in
   `server/docker-compose.dev.yml`) and the port 5434 setup you made.
2. Copy your own `android/local.properties` back in if you had one (it's
   never in the zip). Android Studio makes a new one if it's missing.
3. If you keep it in your own git repo, commit it as one "Phase 2" commit.

## 1. What Claude already checked in the cloud

| Check | Result |
| --- | --- |
| Server rules | ✅ 365 tests, all pass |
| Server end to end on PostgreSQL 16, now with the long poll (`wait`) | ✅ 213 tests, all pass |
| Kotlin core: rules, and the API types read all 44 files in `shared/api/examples` | ✅ 24 tests |
| Phone database: every column of every example sync row is stored and read back | ✅ 3 tests |
| Sync engine against a fake server: send, refusal undone, offline, background job, unsent changes stay on top, signed out, removed from the mess, paging, server clock | ✅ 12 tests |
| Screens in light, dark and Bangla | ✅ 10 tests (screenshots attached) |
| **Two phones against the real server** (the "done when" of Phase 2) | ✅ see below |
| …B joins from A's shared message | ✅ |
| …A's change shows on B | ✅ in **0.33 s** (target 2 s) |
| …A offline, both change things, A back online: both phones the same | ✅ after **0.05 s** |
| …a member's manager-only change: refused, undone on the phone, reported | ✅ |
| Release APK | ✅ **1.71 MB** (1,709,398 bytes; Phase 0: 1.62 MB; target under 2 MB) |
| Rebuilt and retested from a clean unzip of the zip | ✅ |

## 2. Start the server on your laptop

Run this from `server/`. `--build` matters: your API container must be
rebuilt to get Phase 2's server changes.

```bash
cd mealbook/server
```

```bash
docker compose -f docker-compose.dev.yml up -d --build
```

- [ ] Docker Desktop shows `postgres` and `server` running (the `server`
      log ends with `MealBook server on port 3000 (DEV_LOGIN on)`; outside the
      container that's port 3002).
- [ ] `http://localhost:3002/health` in your laptop's browser shows
      `{"ok":true,…}`.

Find your laptop's address on the Wi-Fi:

```bash
hostname -I
```

The first number is usually it (like `192.168.0.10`). Then, **on the phone's
browser**, open `http://192.168.0.10:3002/health` (your number).

- [ ] The phone's browser shows `{"ok":true,…}` too. If it doesn't load: the
      phone and laptop must be on the same Wi-Fi, and your laptop's firewall
      must allow port 3002. With `ufw`: `sudo ufw allow 3002/tcp`.

## 3. Install the app

```bash
cd mealbook/android
```

```bash
./gradlew :app:assembleRelease
```

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

It installs over the Phase 0 app (same key, newer version 0.2.0). Do the same
on the second phone. **Only one phone?** Use the Android Studio emulator as
the second: its default server address, `http://10.0.2.2:3002`, already
points at your laptop.

## 4. Two phones, one mess

Use made-up names and emails (they don't need to exist).

**Phone A**
1. On the sign-in screen, under **Server address**, tap **Change**, type
   `http://192.168.0.10:3002` (your laptop's number) and **Save**.
2. Test sign-in: name `Sajib`, email `sajib@example.com`, **Sign in for testing**.
3. **Create a mess**: a name, 3 meals, English or Bangla names, **Create mess**.
- [ ] Home shows the mess, today's date, **Owner**, and Breakfast, Lunch and
      Dinner with their times ("Can change until…" or "Locked for today").
4. **Invite someone** → **Share** → send it to phone B (WhatsApp, Messenger,
   SMS), or **Copy** and send it any way.

**Phone B**
5. The same server address, then test sign-in with **another** email:
   name `Karim`, email `karim@example.com`.
6. **Join a mess**, paste the whole message you got.
- [ ] It says `Code found: XXXX-XXXX`. **Join** opens Home with the same mess,
      and **Member**.

**Both**
- [ ] On A, **See all** (Members) shows Karim within 2 seconds, without
      touching anything.
7. On A, Members → **+** → `Rahim` → **Add**.
- [ ] Rahim shows on A at once, with **No app**, and on B within 2 seconds.
8. On B, try to rename Rahim: there's no name field, because Members can't
   rename. On A, open Karim → **Make Manager**.
- [ ] On B, Home now says **Manager** (within 2 seconds), and Rahim has a name
      field. Rename him `Rahim Uddin` on B.
- [ ] A shows `Rahim Uddin` within 2 seconds.

## 5. Airplane mode

1. On A, turn on **airplane mode**.
- [ ] A yellow **Offline** strip shows under the title.
2. On A: add `Jamal`, and rename Rahim to `Rahim A`.
- [ ] Both show at once on A, with **Not sent yet**; the strip says
      `2 changes saved on this phone…`.
3. On B (still online): rename Rahim to `Rahim B`, and add `Babul`.
4. On A, turn airplane mode **off**.
- [ ] Within a few seconds both phones show the same 5 people (Sajib, Karim,
      Rahim A, Jamal, Babul). `Rahim A` wins because A's rename reached the
      server last.
5. Optional, the background send: on A, airplane mode on, add `Test`, **close
   the app** (swipe it away), airplane mode off, wait a minute.
- [ ] B shows `Test` without A's app being opened.

Also worth a look: Menu → **Sync now**, **Settings** (theme, text size),
**Sign out** (it warns if changes aren't sent yet), and the phone in Bangla.

## 6. Tests on your laptop (optional)

From `server/`, with Docker running:

```bash
npm ci
```

```bash
npm test
```

- [ ] `Tests  365 passed (365)`

```bash
npm run test:e2e
```

- [ ] `Tests  213 passed (213)`

From `android/`:

```bash
./gradlew :core:test :app:testDebugUnitTest
```

- [ ] `BUILD SUCCESSFUL`.

The two-phone test against your Docker server (it signs in 4 times and joins
twice; the server allows 10 a minute, so wait a minute before running it again):

```bash
MEALBOOK_SERVER=http://127.0.0.1:3002 ./gradlew :app:testDebugUnitTest --tests '*TwoPhones*'
```

- [ ] `BUILD SUCCESSFUL`.

## 7. Choices I made that you may want to change

| Choice | Now |
| --- | --- |
| How fast others' changes arrive | While the app is open: about 1 second (long poll). While it's closed: when it's opened next. |
| How soon a change is sent | 0.3 s after the last tap (so a few quick taps go as one) |
| After the server refuses a change | The phone undoes it, downloads the mess again and shows a short message |
| Sign out | Deletes this phone's copy. If changes aren't sent yet, it warns first. |
| Sharing an invite | A text message with the code (`K7Q2-M9XA`) and how to use it. A tappable link comes with the live server (Phase 7). |
| Home | The mess, today's meal types with cutoffs (read-only), members, invite. Meals in Phase 3, money in Phase 4. |
| Plain http to your laptop | Allowed until Phase 7, when the server gets https. `mealbook.allowHttp=false` in `local.properties` turns it off now. |

## 8. What I need before Phase 3 (meals)

1. **The Web client ID** from Google Cloud (`docs/GOOGLE-SIGN-IN.md`), so the
   phones can use real Google sign-in. Send only the ID, **never the client
   secret**. Until then, test sign-in works.
2. How your mess counts meals, if it's different from the presets:
   - when lunch and dinner must be turned off (now 9 AM and 4 PM the same day;
     breakfast 10 PM the day before);
   - whether breakfast is half a meal;
   - how guest meals are counted.
3. The Phase 0 phone results (S1–S3) and khata photos, whenever you have them.
