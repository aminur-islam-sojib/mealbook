# shared

Files both halves of MealBook read, so the Kotlin app and the TypeScript
server can never quietly disagree about money.

## fixtures/

Every file here is run by **both** test suites:
`android/core` (`./gradlew :core:test`) and `server` (`npm test`). A rule
change that makes one side differ from the other fails both builds.

| File | What it checks |
| --- | --- |
| `hisab/*.json` | Whole months: input → the expected hisab, to the paisa. `01-worked-example` is PRD section 6.6. |
| `random/random-200.json` | 200 seeded random months with the expected hisab. Made by `npm run fixtures:random` in `server/` (seed 20261214) and checked against a third, independent calculation when it was made. |
| `permissions.json` | Role × action → allowed (PRD section 8) |
| `cutoffs.json` | Meal cutoff moments, the locked/unlocked boundary, today's Dhaka date and minute |
| `dates.json` | Dates ↔ epoch days, and the billing month for each month-start day |
| `validate.json` | Input limits (quantities, amounts, names, notes) |

### Units

- Money: whole **paisa** (৳1 = 100).
- Days: **epoch days**, days since 1970-01-01 in Dhaka. 2026-12-01 = 20788.
- Meal weights: **hundredths** (50 = half a meal, 100 = one meal). Meal
  units = (qty + guests) × weight, so 240 meals = 24000 units.
- Time: milliseconds since 1970 (UTC). Dhaka is UTC+6 all year.

### Hisab case format

```json
{
  "name": "01-worked-example",
  "description": "…",
  "input": {
    "period": { "startDay": 20758, "endDay": 20787 },
    "sharedSplit": "EQUAL",
    "members":  [{ "id": "m1", "name": "Rahim", "joinedDay": 20758, "leftDay": null }],
    "meals":    [{ "memberId": "m1", "day": 20758, "qty": 1, "guestQty": 0, "weight": 100, "locked": true }],
    "costs":    [{ "id": "c1", "day": 20760, "kind": "BAZAR", "amount": 1200000,
                   "paidBy": null, "chargedTo": null, "status": "APPROVED" }],
    "deposits": [{ "id": "d1", "memberId": "m1", "day": 20758, "amount": 900000, "status": "APPROVED" }],
    "carryIn":  { "m1": 0 }
  },
  "expected": {
    "totalBazar": 1200000, "totalUnits": 24000, "totalShared": 2000000,
    "cashInHand": 0, "mealRatePaisa": 5000, "warnings": [],
    "lines": [{ "memberId": "m1", "mealUnits": 7500, "mealCost": 375000, "sharedCost": 500000,
                "personalCost": 0, "credits": 900000, "carryIn": 0, "balance": 25000 }]
  }
}
```

### Adding a real khata page

1. Write the month as a new `hisab/NN-short-name.json`, with made-up names.
2. Put the khata's own totals in `expected`.
3. Run both test suites. If MealMath disagrees with the khata, find out
   which is right before changing anything: the khata may have a mistake.

Never put real names, phone numbers or other real data here.

## api/examples/

A request and its response for every server endpoint and every op (one file
each, e.g. `ops-SetMeal.json`, `sync.json`, `error-forbidden.json`). They are
recorded from one scenario by `server/test/e2e/api-examples.e2e-spec.ts`, so
they are real answers, not hand-written:

- the server's e2e tests fail if any response changes;
- from Phase 2, the Kotlin tests check that the app's API types read them.

Ids, session tokens and invite codes are replaced by stand-ins
(`00000000-0000-4000-8000-000000000001`, `example-session-token-rahim`,
`K7Q2M9XA`), so the files only change when the API does. After an intended API
change, run `WRITE_EXAMPLES=1 npm run test:e2e` in `server/` and read the diff.

Format:

```json
{
  "title": "Turn my lunch tomorrow off",
  "request": { "method": "POST", "path": "/v1/messes/…/ops", "headers": { "Authorization": "Bearer …" }, "body": { "ops": [ … ] } },
  "response": { "status": 200, "body": { "results": [ { "opId": "…", "status": "ok", "version": 41 } ] } }
}
```
