# MealBook — Product Requirements (PRD)

Status: **Draft for review** (14 Dec 2026). Name: **MealBook**.
Platform: Android, native Kotlin + Jetpack Compose. Built the same way as DayBook.
Related: `ARCHITECTURE.md` (how it's built), `DESIGN.md` (the green look), `PLAN.md` (phases, dates, decisions).

---

## 1. What we are building

A small, fast Android app that runs a Bangladeshi mess the way the paper
khata does (meals, bazar, deposits and the month-end hisab), except the app
does the maths and every member can see every entry.

There is only one kind of group: a **mess**. A family home and a bachelor
mess work the same way in MealBook: members eat meals and share the costs.

## 2. The problem

Most messes keep a notebook or an Excel sheet.

| Problem today | What MealBook does |
| --- | --- |
| The manager does all the counting and maths by hand at month end, and mistakes start arguments | The meal rate and every balance are worked out live, to the paisa |
| Members can't see the khata, so they don't fully trust it | Every member sees every meal, bazar and deposit, and who changed what |
| People turn meals off after the bazar is already done | Each meal locks at a cutoff time. After that, only the Owner or Manager can change it |
| Someone forgets to tell the manager about a guest or a meal off | Members change their own meals from their phone |
| Nobody remembers who paid for a bazar out of their own pocket | Each bazar records who paid. Money paid from a member's own pocket counts as their deposit |
| Changing months is messy: who gets money back, who owes, what carries over | One "Close month" step locks the month and carries each balance forward |
| Not every member has a smartphone or wants the app | The Owner or Manager can add a member without the app |

Existing apps (Mess Hisab, BD Mess, Mess Mate, HostelShilpo) cover the
basics: meals, bazar, deposits and the meal rate. We win on trust (an
activity log and everything visible to everyone), meal locks at the cutoff,
members without the app, speed and small size on cheap phones, and Bangla.

## 3. Who uses it

There are three roles. A role belongs to a person's membership in one mess,
so the same person can be the Owner of one mess and a Member of another.

| Role | Who | How many per mess |
| --- | --- | --- |
| **Owner** | The person who made the mess. The super admin of this mess. | Exactly 1. Can hand ownership to someone else. |
| **Manager** | Runs the month: meals, bazar, deposits, month close. Often changes every month. | 0 or 1. If there is none, the Owner does the Manager's work. |
| **Member** | Eats meals, pays deposits, checks the hisab. | Any number (designed for up to 30, hard limit 50) |

A **member without the app** is a member with no account, added by the Owner
or Manager. Their meals and deposits are entered by the Owner or Manager.
Later they can claim the membership with an invite code and keep their
history.

## 4. Goals and non-goals

Goals for v1.0 (the targets are numbers, in section 10):

1. A real mess runs a full month in MealBook and gets the **same month-end
   numbers as its paper khata**.
2. A member turns off a meal in **2 taps**. The Manager adds a bazar in
   **3 taps + the amount**.
3. Light and fast on a cheap phone: APK **under 3 MB**, opens in
   **under 1 second**, **works offline**.
4. Every number can be explained: tap a balance to see how it was worked out.

Not in v1.0 (maybe later):

- iOS or a web dashboard
- Paying through bKash or Nagad inside the app (v1 only records how a deposit was paid)
- Push notifications from the server (v1 uses reminders scheduled on the phone)
- Sign-in with a phone number and OTP (v1 uses Google sign-in)
- A separate "Home" mode, or Bazar-duty and Cook roles
- Menu planning, grocery lists, chat, notices
- More than one currency (Taka only)
- Tracking rice (চাল) in kg

## 5. Words we use

| Word | Bangla | Meaning in the app |
| --- | --- | --- |
| Mess | মেস | A group of people who eat together and share costs. A home is a mess too. |
| Meal type | | A meal the mess cooks (Breakfast, Lunch, Dinner, Sehri, Iftar…), with a weight and a cutoff time |
| Meal | মিল | One serving of a meal type, for one member, on one day |
| Weight | | How much one meal of a type counts. Breakfast is often 0.5. |
| Meal units | | Meals × weight. The bazar is shared by meal units. |
| Guest meal | গেস্ট মিল | A meal for a guest, counted to the member who brought the guest |
| Bazar | বাজার | Food shopping. Shared by meal units. |
| Shared cost | | Rent, electricity, gas, wifi, water, the bua's salary… Split between members, not by meals. |
| Personal charge | | A cost for one member only, e.g. a fine, or something bought for one person with mess money |
| Deposit | জমা | Money a member gives to the mess fund. A refund is a deposit with a minus sign. |
| Fund / cash in hand | হাতে নগদ | The money the manager is holding right now |
| Meal rate | মিল রেট | Total bazar ÷ total meal units |
| Balance | ব্যালেন্স | Plus: the member gets money back (পাবে). Minus: the member must pay (দিবে). |
| Month | মাস | The billing period. The calendar month by default. |
| Close month | হিসাব ক্লোজ | Lock the month and carry the balances into the next one |
| Cutoff | | The time after which a member can't change a meal |

## 6. How the hisab works

These rules are the heart of the app. They are written in Kotlin for the
phone and in TypeScript for the server, and both copies must pass the same
test files (`shared/fixtures/`), so every screen shows the same numbers as
the server.

### 6.1 Meals

- Each mess sets its own meal types. The default is **Breakfast** (weight
  0.5, cutoff 10 PM the day before), **Lunch** (1, cutoff 9 AM) and
  **Dinner** (1, cutoff 4 PM). There are presets for "2 meals" and
  "Ramadan" (Sehri, Iftar, Dinner).
- Each member has a **default** for each meal type: on or off, and how many.
  In most messes everything is on by default.
- Before the cutoff, a member can turn their own meal on or off, change the
  number, add guest meals, or turn meals off for several days ("off from 10
  to 15 March", for a trip home or Eid).
- At the cutoff the meal **locks**. The member's choice (or their default)
  is written into the khata, along with the meal type's weight at that
  moment. After that, only the Owner or Manager can change it, and the
  change shows in the activity log.
- Only locked meals count in the hisab. Upcoming meals show as "expected",
  which gives the count for the cook.
- A member's meal units = sum of (meals + guest meals) × weight.

### 6.2 Costs

Every cost is one of three kinds:

| Kind | Examples | How it's split |
| --- | --- | --- |
| **Bazar** | Fish, rice, vegetables, oil, spices | By meal units |
| **Shared** | Rent, electricity, gas, wifi, water, bua, garbage | Equally between members, or by days in the mess (a mess setting) |
| **Personal** | A fine, an item for one member | All of it to that one member |

Every cost also records who paid for it:

- **From the fund:** the manager paid from the money collected. This lowers the cash in hand.
- **From a member's own pocket:** that member gets the same amount as a credit, like a deposit.

### 6.3 Formulas (for one month)

- **Meal rate** = total bazar ÷ total meal units
- **Meal cost** of a member = their share of the total bazar, by meal units
- **Shared cost** of a member = their share of all shared costs
- **Personal charges** of a member = the sum of their personal costs
- **Credits** of a member = deposits − refunds + costs they paid from their own pocket
- **Balance** of a member = carried in from last month + credits − meal cost − shared cost − personal charges
- **Cash in hand** = everything carried in + all deposits − refunds − every cost paid from the fund

This check must always be true: **all balances added together = cash in
hand.** The code is tested against it with thousands of random months.

### 6.4 Rounding

Money is kept in paisa, as whole numbers. When a total is shared, each
person's share is not rounded on its own. Instead the total is split so the
shares add up exactly (the largest remainder method).

Example: a ৳10,000 bazar shared by 3 members with the same meals gives
৳3,333.34, ৳3,333.33 and ৳3,333.33. The meal rate is shown with 2 decimals,
for display only.

### 6.5 Special cases

| Case | Rule |
| --- | --- |
| A member joins or leaves mid-month | They have meals only on days they are in the mess. Shared costs are split equally (default) or by days present (setting). |
| There is bazar but no meals in the month | The bazar is shared equally, and the app warns the manager. |
| A member submits a bazar or deposit | It counts only after the Owner or Manager approves it. |
| A mistake in a closed month | The Owner can reopen the latest closed month. Older months are fixed with an adjustment in the current month: a personal charge or a refund. |
| A member leaves while owing or being owed money | Their balance stays in the next month until a deposit or refund settles it. |
| The phone is offline at the cutoff | The server's clock decides. A change that reaches the server after the cutoff is refused, and the member sees why. |
| A meal type's weight is changed mid-month | Only meals that lock after the change use the new weight. Locked meals keep their weight. |

### 6.6 Worked example

The month has ৳12,000 of bazar and 240 meal units, so the meal rate is ৳50.
Shared costs are ৳20,000 (rent, gas, bua), so each of the 4 members pays ৳5,000.

| Member | Meal units | Meal cost | Shared | Total | Deposit | Balance |
| --- | --- | --- | --- | --- | --- | --- |
| Rahim | 75 | 3,750 | 5,000 | 8,750 | 9,000 | **+250 gets back** |
| Karim | 60 | 3,000 | 5,000 | 8,000 | 7,000 | **−1,000 must pay** |
| Sajib | 55 | 2,750 | 5,000 | 7,750 | 8,000 | +250 |
| Tanvir | 50 | 2,500 | 5,000 | 7,500 | 8,000 | +500 |

Deposits were ৳32,000 and costs paid from the fund were ৳32,000, so the cash in
hand is ৳0. The balances add up to 250 − 1,000 + 250 + 500 = **0**. ✓

## 7. Features

**Must** = in v1.0. **Should** = in v1.0 if there is time, otherwise v1.1. **Later** = after launch.

### F1. Sign in and account

| # | Requirement | Priority |
| --- | --- | --- |
| F1.1 | Sign in with Google in one tap | Must |
| F1.2 | Profile: name and photo come from Google; the name can be changed | Must |
| F1.3 | Sign out. Delete my account and data (a Play Store rule). | Must |
| F1.4 | Sign in with a phone number (OTP) | Later |

Done when: a new user signs in on the test phone in under 10 seconds and lands on "Create or join a mess".

### F2. Mess and members

| # | Requirement | Priority |
| --- | --- | --- |
| F2.1 | Create a mess: a name, and meal types from a preset. The creator becomes the Owner. | Must |
| F2.2 | Invite with a code or link, shared on WhatsApp or Messenger. Joining with it makes you a Member. Codes expire after 7 days. | Must |
| F2.3 | Add a member without the app. Later they claim it with an invite made for that member. | Must |
| F2.4 | The Owner sets or changes the Manager, and can hand over ownership | Must |
| F2.5 | The Owner removes a member from a date (their history stays). A member can leave a mess. | Must |
| F2.6 | Be in more than one mess and switch between them | Should |
| F2.7 | Join by scanning a QR code | Later |

### F3. Mess settings (Owner and Manager)

| # | Requirement | Priority |
| --- | --- | --- |
| F3.1 | Meal types: name, weight (0.5, 1, 1.5…), cutoff time, order, on/off. Presets: "3 meals", "2 meals", "Ramadan". | Must |
| F3.2 | How shared costs are split: equally, or by days present | Must |
| F3.3 | Meal defaults for new members | Must |
| F3.4 | The day the month starts (the 1st by default) | Should |

### F4. Meals

| # | Requirement | Priority |
| --- | --- | --- |
| F4.1 | A Today / Tomorrow card on Home: switch my meals on or off, and see the time left before the cutoff | Must |
| F4.2 | My meals calendar: month view, change future days, set my defaults, turn meals off from one day to another | Must |
| F4.3 | Guest meals | Must |
| F4.4 | Meals lock at the cutoff, and locked meals show a lock | Must |
| F4.5 | Meal sheet (Owner and Manager): a grid of members × days; tap a cell to change it; totals per day and per member | Must |
| F4.6 | Today's count for the cook: meals per meal type, guests included | Must |
| F4.7 | Share today's count as text with the cook | Should |

Done when: turning off tomorrow's lunch takes 2 taps; after the cutoff, a
member can't change their meal on the phone and the server refuses the
change; the meal sheet for 30 members scrolls smoothly on the test phone.

### F5. Bazar and costs

| # | Requirement | Priority |
| --- | --- | --- |
| F5.1 | Add a cost: amount, kind (Bazar / Shared / Personal), title with suggestions (Bazar, Rent, Electricity, Gas, Wifi, Bua), date, paid from the fund or by a member, note | Must |
| F5.2 | A member submits a bazar they did; the Owner or Manager approves or rejects it | Must |
| F5.3 | List costs by month, filter by kind, edit and delete with Undo | Must |
| F5.4 | Bazar duty roster: who does bazar on which day, with a reminder on the duty day | Should |
| F5.5 | Receipt photo | Later |

### F6. Deposits

| # | Requirement | Priority |
| --- | --- | --- |
| F6.1 | Record a deposit: member, amount, method (Cash, bKash, Nagad, Rocket, Bank), date, note | Must |
| F6.2 | Record a refund (money given back) | Must |
| F6.3 | A member submits "I paid ৳X by bKash"; the Owner or Manager approves it | Must |
| F6.4 | Pay through bKash or Nagad inside the app | Later |

### F7. Dashboard and balances

| # | Requirement | Priority |
| --- | --- | --- |
| F7.1 | Home, for everyone: meal rate, my meal units, my meal cost, my shared cost, my deposits, my balance (gets back / must pay) | Must |
| F7.2 | Tap my balance to see "How this was worked out", with every line | Must |
| F7.3 | Manager card: total bazar, total meal units, cash in hand, waiting approvals, today's count | Must |
| F7.4 | Every member's balance in one table, visible to everyone | Must |
| F7.5 | A list of who should pay how much right now | Should |

### F8. Month close

| # | Requirement | Priority |
| --- | --- | --- |
| F8.1 | Close month (Owner or Manager). First it shows a summary and warns about waiting approvals. Then it locks the month and starts the next one with the balances carried over. | Must |
| F8.2 | A closed month can't be changed | Must |
| F8.3 | The Owner can reopen the latest closed month | Must |
| F8.4 | A list of past months, each with its report | Must |
| F8.5 | Choose next month's Manager while closing; the summary shows how much cash the old manager hands over | Should |

### F9. History and trust

| # | Requirement | Priority |
| --- | --- | --- |
| F9.1 | Activity log: every change, with who, what, when, and before → after. Everyone can see it. | Must |
| F9.2 | Each entry shows who added it and who changed it last | Must |

### F10. Reports and sharing

| # | Requirement | Priority |
| --- | --- | --- |
| F10.1 | Month report screen: meal rate, totals, a line for every member | Must |
| F10.2 | Share the report as an image or PDF (WhatsApp, Messenger) | Should |
| F10.3 | Export to CSV | Later |

### F11. Reminders

| # | Requirement | Priority |
| --- | --- | --- |
| F11.1 | A reminder on the phone before each cutoff (can be turned off) | Should |
| F11.2 | Push notifications from the server: new deposit, approval needed, month closed | Later |

### F12. App settings

| # | Requirement | Priority |
| --- | --- | --- |
| F12.1 | Theme (System / Light / Dark) and text size, as in DayBook | Must |
| F12.2 | Language: English or বাংলা | Must |
| F12.3 | Bangla digits (১২৩) | Should |

## 8. Who can do what

| Action | Owner | Manager | Member |
| --- | --- | --- | --- |
| Delete the mess, hand over ownership | ✅ | ❌ | ❌ |
| Set or change the Manager | ✅ | ❌ | ❌ |
| Remove a member | ✅ | ❌ | ❌ |
| Reopen the latest closed month | ✅ | ❌ | ❌ |
| Invite members, add a member without the app | ✅ | ✅ | ❌ |
| Change mess settings and meal types | ✅ | ✅ | ❌ |
| Change anyone's meals, before or after the cutoff (open month only) | ✅ | ✅ | ❌ |
| Change own meals and defaults before the cutoff | ✅ | ✅ | ✅ |
| Add a cost or deposit (counts at once) | ✅ | ✅ | ❌ |
| Submit a cost or deposit (counts after approval) | — | — | ✅ |
| Approve or reject submissions | ✅ | ✅ | ❌ |
| Edit or delete any cost or deposit | ✅ | ✅ | Only their own entries still waiting for approval |
| Set the bazar duty roster | ✅ | ✅ | ❌ |
| Close the month | ✅ | ✅ | ❌ |
| See everything: meals, costs, deposits, balances, activity, reports | ✅ | ✅ | ✅ |
| Leave the mess | Hand over ownership first | ✅ | ✅ |

These rules are one table in `shared/fixtures/permissions.json`. The app
(`Permissions.kt`) uses it to hide buttons, the server (`permissions.ts`)
uses it to refuse changes, and both are tested against the table.

## 9. Screens

```
Sign in (Google)
└── No mess yet → Create a mess | Join with a code
Home  (the current mess; tap its name to switch mess)
├── Today / Tomorrow card: my meals with on/off, time left to cutoff
├── This month: meal rate · my units · my cost · my balance → How this was worked out
├── Manager card (Owner/Manager): today's count · cash in hand · waiting approvals
├── Recent activity
└── + button: Add bazar / cost · Add deposit · Guest meal
Menu
├── My meals (calendar, defaults, off from…to…)
├── Meal sheet (members × days)          Owner/Manager can edit, Members can view
├── Bazar & costs
├── Deposits
├── Balances (everyone)
├── Members (roles, invite, add without the app)
├── Bazar duty
├── Month: report · Close month · Past months
├── Activity
├── Mess settings (meal types, cutoffs, split, month start)
└── App settings (theme, text size, language, Bangla digits, sign out, delete account)
```

## 10. Quality targets (numbers we can check)

These are measured on a release build on the test phone: **Vivo Y11**
(Android 9, 3 GB RAM, 360×760 dp), the same phone used for DayBook.

| Metric | Target | How we measure |
| --- | --- | --- |
| Cold start to a usable Home (data already on the phone) | under 1.0 s | `adb shell am start -W` |
| Tap a meal on/off → screen updated | under 100 ms | Timestamp log |
| Change reaches the server (on 4G) | under 2 s | Timestamp log on the server |
| Work out a month: 30 members × 31 days × 4 meal types | under 20 ms | Unit test timing |
| Meal sheet scroll (30 × 31) | 60 fps, no blank cells | Profiler / screen recording |
| First sync of a busy month | under 100 KB of data | Server log |
| Release APK | under 3 MB | File size |
| Memory while idle | under 150 MB | Android Studio profiler |
| Turn off tomorrow's lunch | 2 taps | Count it |
| Add a bazar | 3 taps + amount | Count it |
| Server response time (p95, from Dhaka) | under 300 ms | Server log |
| Crash-free sessions | 99.5% or more | Play Console |

Other requirements:

- **Local first, uploaded later:**
  - Accounts are stored in the server's PostgreSQL database, so the first
    sign-in needs internet.
  - After that, every change is saved on the phone first and uploaded to
    PostgreSQL in the background. Nothing is lost if the phone is offline
    for days.
  - Everything works without internet except sign-in, create or join,
    invites, role changes, removing members, closing or reopening a month,
    and deleting the account.
- **Privacy:** only members of a mess see its data. Nothing is sold or used
  for ads. Account deletion removes the account. The mess keeps the
  member's name in its past months, so its numbers still add up, and the
  privacy policy says so.
- **Accessibility:** text size up to 1.3×, touch targets of at least 48 dp,
  labels for screen readers, enough contrast in both themes.
- **Language:** every screen in English and Bangla. Amounts shown as ৳1,234.50.

## 11. How we measure success

| When | Measure | Target |
| --- | --- | --- |
| End of beta (Feb 2027) | Messes that finish the whole month in MealBook | 10 or more |
| End of beta | Month-end numbers that match the paper khata | All of them (or the difference is a mistake on paper) |
| End of beta | Data lost | None |
| 3 months after launch | Messes that have closed at least one month | 300 (first guess, to be revised after the beta) |
| 3 months after launch | Messes that close their first month and then their second | 60% or more |
| 3 months after launch | Play Store rating | 4.5 or more |
| Always | Time the manager spends per day | under 2 minutes |

## 12. Release scope

| Version | What's in it |
| --- | --- |
| **v1.0** | Every **Must** above |
| v1.1 | The **Should** items not done in time, push notifications, receipt photos |
| v1.2 | Phone number sign-in, QR join, notices |
| v2 | Paying through bKash or Nagad in the app, a web dashboard for managers, maybe iOS |
