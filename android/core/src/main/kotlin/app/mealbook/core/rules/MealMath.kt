package app.mealbook.core.rules

import app.mealbook.core.model.CostKind
import app.mealbook.core.model.EntryStatus
import app.mealbook.core.model.HisabWarning
import app.mealbook.core.model.MemberIn
import app.mealbook.core.model.MemberLine
import app.mealbook.core.model.MonthIn
import app.mealbook.core.model.MonthResult
import app.mealbook.core.model.SharedSplit
import java.math.BigInteger

/**
 * The month's hisab (PRD section 6). Must give exactly what server/src/rules/meal-math.ts gives.
 *
 * Only locked meals and APPROVED costs and deposits inside the period count.
 * balance = carryIn + credits - mealCost - sharedCost - personalCost, and the balances
 * always add up to cashInHand.
 */
object MealMath {
    fun calculate(input: MonthIn): MonthResult {
        val s = input.period.startDay
        val e = input.period.endDay
        require(e >= s) { "period ends before it starts" }
        require(input.members.isNotEmpty()) { "a month needs at least one member" }

        val members = input.members.sortedBy { it.id }
        val index = HashMap<String, Int>()
        members.forEachIndexed { i, m -> require(index.put(m.id, i) == null) { "duplicate member ${m.id}" } }
        fun at(id: String): Int = index[id] ?: throw IllegalArgumentException("unknown member $id")
        val n = members.size
        fun inPeriod(day: Int) = day in s..e
        fun active(m: MemberIn) = m.joinedDay <= e && (m.leftDay == null || m.leftDay >= s)
        fun daysPresent(m: MemberIn) = maxOf(0, minOf(e, m.leftDay ?: e) - maxOf(s, m.joinedDay) + 1)

        val units = LongArray(n)
        for (meal in input.meals) {
            val i = at(meal.memberId)
            if (meal.locked && inPeriod(meal.day)) units[i] += (meal.qty + meal.guestQty).toLong() * meal.weight
        }

        val costs = input.costs.filter { it.status == EntryStatus.APPROVED && inPeriod(it.day) }
        val deposits = input.deposits.filter { it.status == EntryStatus.APPROVED && inPeriod(it.day) }
        val bazar = costs.filter { it.kind == CostKind.BAZAR }.sumOf { it.amount }
        val shared = costs.filter { it.kind == CostKind.SHARED }.sumOf { it.amount }
        val totalUnits = units.sum()
        val warnings = mutableListOf<HisabWarning>()

        val mealCost: List<Long> = when {
            bazar == 0L -> List(n) { 0L }
            totalUnits == 0L -> {
                warnings += HisabWarning.BAZAR_WITHOUT_MEALS
                var w = members.map { if (active(it)) 1L else 0L }
                if (w.all { it == 0L }) w = List(n) { 1L }
                split(bazar, w)
            }
            else -> split(bazar, units.toList())
        }

        val sharedCost: List<Long> = if (shared == 0L) {
            List(n) { 0L }
        } else {
            var w = members.map {
                if (!active(it)) 0L else if (input.sharedSplit == SharedSplit.EQUAL) 1L else daysPresent(it).toLong()
            }
            if (w.all { it == 0L }) {
                warnings += HisabWarning.SHARED_WITHOUT_MEMBERS
                w = List(n) { 1L }
            }
            split(shared, w)
        }

        val personal = LongArray(n)
        val credits = LongArray(n)
        var paidFromFund = 0L
        for (c in costs) {
            if (c.kind == CostKind.PERSONAL) {
                val to = c.chargedTo ?: throw IllegalArgumentException("personal cost ${c.id} has no member")
                personal[at(to)] += c.amount
            }
            if (c.paidBy == null) paidFromFund += c.amount else credits[at(c.paidBy)] += c.amount
        }
        var depositTotal = 0L
        for (d in deposits) {
            credits[at(d.memberId)] += d.amount
            depositTotal += d.amount
        }
        var carryTotal = 0L
        for ((id, amount) in input.carryIn) {
            at(id)
            carryTotal += amount
        }

        val lines = members.mapIndexed { i, m ->
            val carry = input.carryIn[m.id] ?: 0L
            MemberLine(
                memberId = m.id,
                mealUnits = units[i],
                mealCost = mealCost[i],
                sharedCost = sharedCost[i],
                personalCost = personal[i],
                credits = credits[i],
                carryIn = carry,
                balance = carry + credits[i] - mealCost[i] - sharedCost[i] - personal[i],
            )
        }

        return MonthResult(
            totalBazar = bazar,
            totalUnits = totalUnits,
            totalShared = shared,
            cashInHand = carryTotal + depositTotal - paidFromFund,
            mealRatePaisa = if (totalUnits == 0L) null else mealRate(bazar, totalUnits),
            warnings = warnings.sortedBy { it.name },
            lines = lines,
        )
    }

    /** Paisa per full meal: bazar * 100 / units, rounded half up. */
    fun mealRate(bazar: Long, units: Long): Long {
        val u = BigInteger.valueOf(units)
        return BigInteger.valueOf(bazar).multiply(BigInteger.valueOf(200)).add(u)
            .divide(u.shiftLeft(1)).toLong()
    }
}
