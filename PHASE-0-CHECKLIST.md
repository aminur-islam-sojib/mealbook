# Phase 0 checklist

Phase 0 is the foundation: the hisab rules in Kotlin **and** TypeScript,
checked against the same test files, the green theme, and four small
experiments (spikes) on the real phone. There are no real screens yet; the
app opens on a **Phase 0 check** screen.

Reply with **"Everything is fine, start phase 1"**, or send what's wrong
(screenshots help), plus the numbers asked for in section 3.

---

## 0. Unzip

1. **Delete any old `mealbook` folder first**, then unzip `mealbook-phase0.zip`.
   (Old leftover files broke DayBook's build once.)
2. Install `MealBook-phase0.apk` on the Vivo Y11. It is signed with the
   shared debug key, so it installs next to DayBook without touching it.

## 1. What Claude already checked in the cloud

| Check | Result |
| --- | --- |
| Server rules vs every shared fixture (7 hisab months, 200 random months, permissions, cutoffs, dates, limits) | ✅ |
| Server: 10,000 random months add up (balances = cash in hand) and 10,000 random splits | ✅ |
| Server `GET /health` (test + a real run) | ✅ |
| Server: 353 tests | ✅ all pass |
| Kotlin core: the same shared fixtures, its own 10,000 random months and 10,000 splits, money and Bangla digits | ✅ 16 tests, all pass |
| The 200 random months checked by a third, independent calculation | ✅ 0 differences |
| App screens at 360 × 760 dp (the Y11's size): light, dark, Bangla, every spike opens | ✅ 4 tests, all pass |
| Release APK size | **1.62 MB** (target: under 2 MB) |

## 2. On your computer (optional, 10 minutes)

Server (Node.js 24):

```bash
cd mealbook/server
```

```bash
npm ci
```

```bash
npm test
```

- [ ] Ends with `Tests  353 passed (353)`.

App: open the `mealbook/android` folder in Android Studio and let it sync.

- [ ] Gradle sync finishes without errors.
- [ ] In the Terminal tab: `./gradlew :core:test :app:testDebugUnitTest` → `BUILD SUCCESSFUL`.

## 3. On the Vivo Y11

### A. The check screen (English)

- [ ] The green card says **Meal rate ৳50.00** and **Bazar ৳12,000 ÷ 240 meals**.
- [ ] Tiles: **Bazar ৳12,000** (dark green), **Shared ৳20,000** (mint), **Cash in hand ৳0** (gold).
- [ ] Balances: **Rahim +৳250 gets back**, **Karim −৳1,000 must pay** (orange),
      **Sajib +৳250**, **Tanvir +৳500**, and a tick: *Balances add up to cash in hand*.
      These are the PRD's worked example, worked out live by the shared rules.
- [ ] The sun/moon button switches System → Light → Dark. Dark looks right
      (dark green background, nothing hard to read).
- [ ] The status bar and the gesture bar don't cover anything.

### B. Bangla

Phone Settings → Language → বাংলা, then open MealBook again.

- [ ] Everything is in Bangla, with Bangla digits: **মিল রেট ৳৫০.০০**, **দিবে** for Karim.
- [ ] The three tiles show their full amounts (they shrink to fit; nothing is cut off with "…").
- [ ] Any word that reads wrong? Tell me the better word.

Switch the language back if you like.

### C. Theme and parts

Tap **Theme and parts**.

- [ ] Try **Largest** text size, then go back to the check screen: nothing overlaps or is cut off.
- [ ] Buttons, chips and toggles look like the mockup. (Toggles move; buttons do nothing yet.)

### D. S3 · Meal sheet 30 × 31

- [ ] Scroll up and down fast, and sideways, for about 10 seconds. The names stay put,
      and the header days move with the cells.
- [ ] Tap a few cells: 0 → 1 → 2 → 0, and the row's total changes.
- [ ] **Write down the chip at the top:** `__ fps · __ slow frames`
      (target: close to 60 fps; slow frames should stay low).

### E. S4 · App size

- [ ] **Write down the size on the S4 row:** `____ MB` (expected about 1.55 MB as the phone counts it).

### F. S2 · Server ping (needs your laptop)

1. On the laptop, start the server:

   ```bash
   cd mealbook/server
   ```

   ```bash
   npm ci
   ```

   ```bash
   npm run build
   ```

   ```bash
   npm start
   ```

   It prints `MealBook server on port 3000`. If Windows asks about the
   firewall, allow Node.js on **private** networks.
2. Find the laptop's address. Windows: `ipconfig`, the IPv4 address
   (like `192.168.0.10`). Mac: `ipconfig getifaddr en0`.
3. Phone and laptop on the **same Wi-Fi**. In MealBook: **S2 · Server ping**,
   type `http://192.168.0.10:3000` (your address), tap **Ping 5 times**.

- [ ] **Write down:** `Middle time: ___ ms` (target: under 2,000 ms).
- [ ] It says *Server and phone agree on today's Dhaka date*.

If every try fails: check the address, that both are on the same Wi-Fi,
and the firewall. `http://localhost:3000/health` in the laptop's browser
should show `{"ok":true,…}`.

### G. S1 · Google sign-in (needs the Google Cloud setup)

This needs the two OAuth clients from `docs/GOOGLE-SIGN-IN.md` (about 15
minutes in the Google Cloud console). Then either:

- put the web client ID in `android/local.properties` and build the APK
  yourself (`./gradlew :app:assembleRelease`), **or**
- send me the **web client ID** (it is not a secret; never send the
  client secret) and I'll send a new APK.

Until then, the S1 screen says *No sign-in client ID yet*. That is expected.

- [ ] With the client ID: **Sign in with Google** shows your accounts,
      and after picking one the screen shows your name, email and **Signed in, ___ ms**.
- [ ] **Write down** the time.

## 4. Send back

| Item | Your result |
| --- | --- |
| A–C look right? | |
| S1 sign-in time (or "not set up yet") | |
| S2 middle time | |
| S3 fps · slow frames | |
| S4 size on the phone | |
| Anything wrong (with screenshots) | |
