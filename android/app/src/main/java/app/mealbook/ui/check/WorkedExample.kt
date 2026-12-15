package app.mealbook.ui.check

import app.mealbook.core.model.CostIn
import app.mealbook.core.model.CostKind
import app.mealbook.core.model.DayRange
import app.mealbook.core.model.DepositIn
import app.mealbook.core.model.EntryStatus
import app.mealbook.core.model.MealIn
import app.mealbook.core.model.MemberIn
import app.mealbook.core.model.MonthIn
import app.mealbook.core.model.SharedSplit

/**
 * The PRD's worked example (section 6.6), the same month as shared/fixtures/hisab/01-worked-example.json.
 * Made-up people. Each member's month of meals is one row, which gives the same totals.
 */
object WorkedExample {
    private const val NOV1 = 20758
    private const val NOV30 = 20787

    val names = mapOf("m1" to "Rahim", "m2" to "Karim", "m3" to "Sajib", "m4" to "Tanvir")

    val month = MonthIn(
        period = DayRange(NOV1, NOV30),
        sharedSplit = SharedSplit.EQUAL,
        members = names.map { (id, name) -> MemberIn(id, name, NOV1, null) },
        meals = listOf("m1" to 75, "m2" to 60, "m3" to 55, "m4" to 50).map { (id, n) -> MealIn(id, NOV1, n, 0, 100, true) },
        costs = listOf(
            CostIn("c1", NOV1 + 2, CostKind.BAZAR, 1_200_000, null, null, EntryStatus.APPROVED, "Bazar"),
            CostIn("c2", NOV1, CostKind.SHARED, 1_600_000, null, null, EntryStatus.APPROVED, "Rent"),
            CostIn("c3", NOV1, CostKind.SHARED, 400_000, null, null, EntryStatus.APPROVED, "Gas and bua"),
        ),
        deposits = listOf("m1" to 900_000L, "m2" to 700_000L, "m3" to 800_000L, "m4" to 800_000L)
            .mapIndexed { i, (id, amount) -> DepositIn("d$i", id, NOV1, amount, EntryStatus.APPROVED) },
        carryIn = emptyMap(),
    )
}
