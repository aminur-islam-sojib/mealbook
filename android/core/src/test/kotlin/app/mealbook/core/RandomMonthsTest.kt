package app.mealbook.core

import app.mealbook.core.model.*
import app.mealbook.core.rules.*
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 10,000 random months of our own (not the shared ones): the hisab must always balance. */
class RandomMonthsTest {
    private fun Random.status() =
        if (nextDouble() < 0.8) EntryStatus.APPROVED else if (nextBoolean()) EntryStatus.PENDING else EntryStatus.REJECTED

    private fun Random.month(): MonthIn {
        val s = nextInt(20_000, 21_500)
        val e = s + nextInt(27, 31)
        val ids = mutableSetOf<String>()
        val count = nextInt(1, 8)
        while (ids.size < count) ids += "m${nextInt(1, 41)}"
        val members = ids.map { id ->
            val joined = when {
                nextDouble() < 0.7 -> s - nextInt(1, 201)
                nextDouble() < 0.9 -> nextInt(s, e + 1)
                else -> e + nextInt(1, 21)
            }
            val left = if (nextDouble() < 0.8) null else maxOf(joined, nextInt(s - 10, e + 11))
            MemberIn(id, "Member $id", joined, left)
        }
        fun someone() = members.random(this).id
        val meals = List(if (nextDouble() < 0.1) 0 else nextInt(1, 61)) {
            MealIn(
                someone(), nextInt(s - 2, e + 3), listOf(0, 1, 1, 1, 1, 2, 3).random(this),
                if (nextDouble() < 0.85) 0 else nextInt(1, 4), listOf(50, 100, 100, 100, 125, 150).random(this),
                nextDouble() < 0.9,
            )
        }
        val costs = List(nextInt(0, 9)) { i ->
            val kind = if (nextBoolean()) CostKind.BAZAR else if (nextDouble() < 0.6) CostKind.SHARED else CostKind.PERSONAL
            CostIn(
                "c$i", nextInt(s - 3, e + 4), kind,
                if (nextDouble() < 0.9) nextLong(1, 500_001) else nextLong(1, 5_000_001),
                if (nextDouble() < 0.7) null else someone(),
                if (kind == CostKind.PERSONAL) someone() else null,
                status(),
            )
        }
        val deposits = List(nextInt(0, 9)) { i ->
            val amount = nextLong(1, 1_000_001)
            DepositIn("d$i", someone(), nextInt(s - 3, e + 4), if (nextDouble() < 0.1) -amount else amount, status())
        }
        val carry = members.filter { nextDouble() < 0.4 }.associate { it.id to nextLong(-200_000, 200_001) }
        return MonthIn(
            DayRange(s, e), if (nextBoolean()) SharedSplit.EQUAL else SharedSplit.BY_DAYS,
            members, meals, costs, deposits, carry,
        )
    }

    @Test fun tenThousandMonthsAlwaysBalance() {
        val random = Random(7)
        repeat(10_000) {
            val input = random.month()
            val out = MealMath.calculate(input)
            val lines = out.lines
            assertEquals(input.members.map { it.id }.sorted(), lines.map { it.memberId })
            assertEquals(out.totalBazar, lines.sumOf { it.mealCost })
            assertEquals(out.totalShared, lines.sumOf { it.sharedCost })
            assertEquals(out.cashInHand, lines.sumOf { it.balance })
            for (l in lines) {
                assertEquals(l.carryIn + l.credits - l.mealCost - l.sharedCost - l.personalCost, l.balance)
                if (out.totalUnits > 0) {
                    val exact = out.totalBazar.toDouble() * l.mealUnits / out.totalUnits
                    assertTrue(abs(l.mealCost - exact) < 1.0)
                }
            }
            assertEquals(
                out.totalUnits == 0L && out.totalBazar > 0,
                HisabWarning.BAZAR_WITHOUT_MEALS in out.warnings,
            )
        }
    }

    @Test fun randomSplitsAddUp() {
        val random = Random(11)
        repeat(10_000) {
            val weights = MutableList(random.nextInt(1, 13)) { random.nextLong(0, 5_001) }
            if (weights.sum() == 0L) weights[0] = 1
            val total = random.nextLong(0, 50_000_001)
            val parts = split(total, weights)
            assertEquals(total, parts.sum())
            val w = weights.sum()
            parts.forEachIndexed { k, p ->
                val floor = total * weights[k] / w
                assertTrue(p == floor || p == floor + 1)
            }
        }
    }
}
