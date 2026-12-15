# MealBook — Design

Status: **Draft for review** (14 Dec 2026).
Look: taken from the reference image you chose (green, mint and white).
Mockup: [MealBook green theme mockup](https://claude.ai/artifact/3SEcHk6vRfYmoNt4vPMVSd)
(Home, My meals, Month, and a board of colours and parts).
Related: `PRD.md` section 9 (screens), `ARCHITECTURE.md` section 11 (inside the app).

---

## 1. The look in one line

Deep green and mint on a very light mint background, with white cards,
soft green shadows, big rounded corners and pill buttons. Gold and orange
are kept for the few things that need attention.

Taken from the reference:
- the dark green, mint and gold **stat tiles in a row**;
- the **mint hero card** with a small drawn picture;
- the **progress ring**;
- the **dot grid**, which becomes our meal calendar;
- **filled and outline pill buttons** side by side;
- the **bottom bar with a raised + button**.

## 2. Colours

| Token | Light | Dark | Used for |
| --- | --- | --- | --- |
| `primary` | `#04765F` | `#3CC4A6` | Buttons, active tab, ring, toggles on, + balance, eaten-meal dots |
| `primaryDark` | `#035948` | `#A6E3D7` | Big numbers on mint, pressed buttons |
| `onPrimary` | `#FFFFFF` | `#0C1A17` | Text on `primary` |
| `greenCard` | `#04765F` | `#0F5A4A` | The dark green stat tile |
| `mint` | `#67BFB1` | `#3E8F82` | Drawn pictures, progress bars |
| `mintLight` | `#A6E3D7` | `#1E4A41` | Stat tile, "coming" meal dots |
| `mintPale` | `#DDF5EF` | `#183129` | Meal tiles, ring track, today's cell, avatars |
| `heroFrom` → `heroTo` | `#C3F4EC` → `#E8FDF9` | `#123D35` → `#13261F` | The hero card's soft gradient (the only gradient) |
| `background` | `#F2FBF8` | `#0C1A17` | Screen background |
| `card` | `#FFFFFF` | `#13261F` | Cards, bottom bar |
| `line` | `#E3EFEB` | `#22392F` | Dividers, cell borders |
| `ink` | `#0F1F1B` | `#E6F4F0` | Main text |
| `muted` | `#4A6A66` | `#93B3AC` | Labels, hints, inactive tabs |
| `gold` | `#F6DD82` | `#F6DD82` | Deposit tile, "waiting approval" chip (text on it: `#4A3700`) |
| `guestDot` | `#E0A91B` | `#E0A91B` | Guest meals on the calendar |
| `negative` | `#A85808` | `#F0A060` | Must pay (দিবে), refused changes |
| `off` | `#D3DDDA` | `#2C403A` | Meals off, toggle track when off (`#C9D6D2` in light) |

`muted` is a little darker than the grey in the reference (`#557571`). That
grey drops just below 4.5:1 contrast on the mint cards; `#4A6A66` passes
on all of them.

## 3. Shape and spacing

| Thing | Value |
| --- | --- |
| Spacing steps | 4 dp (4, 8, 12, 14, 16, 18, 22) |
| Screen side padding | 18 dp |
| Card padding | 14–16 dp |
| Gap between cards | 12–14 dp |
| Radius: card | 20 |
| Radius: hero card, ring card | 22 |
| Radius: stat tile | 16 |
| Radius: meal tile, calendar cell | 12–14 |
| Pill button | 46 dp tall, fully round (23) |
| Chip | 24 dp tall, radius 12 |
| Bottom bar | 78 dp tall, top corners 24, raised + button 58 dp |
| Shadow | Soft and green-tinted: y 6, blur 18, `primary` at 8% |

## 4. Type

- **The system font** (Roboto), as in DayBook: no font file to ship.
  Bangla uses the phone's own Bangla font (Noto Sans Bengali on most
  phones). Amounts use tabular digits so columns line up.
- The reference uses a rounder font. Shipping one weight of a font like
  that adds size to the APK, so we decide after Phase 6 whether it's
  worth it.

| Use | Size / weight |
| --- | --- |
| Hero amount (my balance) | 34, bold |
| Ring centre | 30, bold |
| Stat numbers | 18–22, bold |
| Screen title | 18–20, bold |
| Card title | 15, bold |
| Body | 14 |
| Secondary | 13 |
| Labels | 12 |
| Bottom bar, tiny notes | 11 |

Text size setting: Small 0.9 / Normal / Large 1.15 / Largest 1.3, as in DayBook.

## 5. Parts (our own Compose components, no Material 3)

| Part | Notes |
| --- | --- |
| `Card` | White, radius 20, soft green shadow |
| `HeroCard` | Mint gradient, two chips, big amount, a small drawn picture in the corner |
| `StatTile` | Three looks: `green` (white text), `mint` (`primaryDark` text), `gold` (`#4A3700` text); label, number, thin progress bar, note |
| `PillButton` | Filled (`primary`) or outline (1.5 dp `primary` border); 46 dp tall |
| `Chip` | Filled, pale or gold |
| `Toggle` | 34 × 20, white knob; `primary` on, `off` track off |
| `MealTile` | Today's meals: on / off / locked (lock icon) / guest (+1) |
| `DayCell` | Day number + three dots (breakfast · lunch · dinner); today has a 2 dp `primary` border |
| `Ring` | 14 dp stroke, `mintPale` track, `primary` progress, rounded ends |
| `BalanceAmount` | Sign + ৳ amount + a word: "gets back · পাবে" (`primary`) or "must pay · দিবে" (`negative`) |
| `BottomBar` | Home · Meals · **+** · Month · Members; active item in `primary` |
| `Snackbar`, `PickDate`, back stack | From DayBook, recoloured |

## 6. What colours mean

| Meaning | How it shows |
| --- | --- |
| Meal eaten (locked) | `primary` dot |
| Meal with a guest | `guestDot` dot |
| Coming meal (on) | `mintLight` dot |
| Meal off | `off` dot |
| Planned off (future) | White dot with an `off` ring |
| Locked | A lock icon (never colour alone) |
| Gets back / must pay | Green / orange **plus** a sign and a word |
| Waiting approval | Gold chip with the words "Waiting approval" |
| Refused change | Orange snackbar with the reason |

## 7. Pictures

The reference has big illustrations. We draw a few **small, simple
pictures** in the same colours with Compose Canvas or vector drawables:
- a cooking pot (হাঁড়ি) on the Home hero card;
- a bag on "Going home?";
- a few empty-state pictures.

There are no photos and no illustration library, so the APK stays small.

## 8. Accessibility

- Contrast:
  - `primary` on white: 5.6:1;
  - white on `primary`: 5.6:1;
  - `muted` on white: 5.9:1, and at least 4.9:1 on every mint surface;
  - `negative` on white: 5.2:1;
  - every pair in the dark theme: 7:1 or more.
- Green and orange are close in lightness, so **plus and minus always have a
  sign and a word**.
- Touch targets are at least 48 dp. The tomorrow toggles are whole-row
  buttons, not the small switch alone.
- Every icon-only button has a label for screen readers.
