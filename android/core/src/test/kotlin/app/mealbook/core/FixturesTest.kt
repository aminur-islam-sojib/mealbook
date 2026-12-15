package app.mealbook.core

import app.mealbook.core.model.*
import app.mealbook.core.rules.*
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The same answers as the server, from the same JSON files. */
class FixturesTest {
    @Test fun hisabCases() {
        val files = Fixtures.files("hisab")
        check(files.size >= 7) { "expected the hisab fixtures, found $files" }
        for (file in files) {
            val case = Fixtures.read(file)
            assertEquals(file, Fixtures.result(case.obj("expected")), MealMath.calculate(Fixtures.month(case.obj("input"))))
        }
    }

    @Test fun randomCases() {
        val cases = Fixtures.read("random/random-200.json").list("cases")
        assertEquals(200, cases.size)
        for (case in cases) {
            assertEquals(case.str("name"), Fixtures.result(case.obj("expected")), MealMath.calculate(Fixtures.month(case.obj("input"))))
        }
    }

    @Test fun permissions() {
        val table = Fixtures.read("permissions.json")
        val actions = table.obj("actions")
        assertEquals(Action.entries.map { it.name }.sorted(), actions.keys.sorted())
        for ((name, allowed) in actions) {
            val roles = allowed.jsonArray.map { Role.valueOf(it.jsonPrimitive.content) }.toSet()
            for (role in Role.entries) {
                assertEquals("$role $name", role in roles, Permissions.can(role, Action.valueOf(name)))
            }
        }
    }

    @Test fun cutoffs() {
        val f = Fixtures.read("cutoffs.json")
        for (c in f.list("cutoffs")) {
            assertEquals(c.str("name"), c.long("cutoffMillis"), Cutoff.cutoffMillis(c.int("day"), c.int("cutoffDayOffset"), c.int("cutoffMinute")))
        }
        for (c in f.list("locked")) assertEquals(c.bool("locked"), Cutoff.isLocked(c.long("cutoffMillis"), c.long("nowMillis")))
        for (c in f.list("dhakaDay")) assertEquals(c.int("day"), Cutoff.dhakaDay(c.long("nowMillis")))
        for (c in f.list("dhakaMinute")) assertEquals(c.int("minute"), Cutoff.dhakaMinute(c.long("nowMillis")))
    }

    @Test fun dates() {
        val f = Fixtures.read("dates.json")
        for (c in f.list("epochDays")) {
            assertEquals(c.int("epochDay"), Dates.parseIsoDate(c.str("date")))
            assertEquals(c.str("date"), Dates.isoDate(c.int("epochDay")))
        }
        for (c in f.list("periods")) {
            assertEquals(DayRange(c.int("startDay"), c.int("endDay")), Dates.periodFor(c.int("day"), c.int("monthStartDay")))
        }
    }

    @Test fun validation() {
        for (c in Fixtures.read("validate.json").list("cases")) {
            val v = c["value"]!!.jsonPrimitive
            val ok = when (val rule = c.str("rule")) {
                "mealQty" -> Validate.mealQty(v.int)
                "guestQty" -> Validate.guestQty(v.int)
                "costAmount" -> Validate.costAmount(v.content.toLong())
                "depositAmount" -> Validate.depositAmount(v.content.toLong())
                "weight" -> Validate.weight(v.int)
                "cutoffMinute" -> Validate.cutoffMinute(v.int)
                "cutoffDayOffset" -> Validate.cutoffDayOffset(v.int)
                "monthStartDay" -> Validate.monthStartDay(v.int)
                "name" -> Validate.name(v.content)
                "title" -> Validate.title(v.content)
                "note" -> Validate.note(v.content)
                else -> error("unknown rule $rule")
            }
            assertEquals("${c.str("rule")} ${v.content.take(12)}", c.bool("ok"), ok)
        }
    }
}

class RulesTest {
    @Test fun splitGivesExtraPaisaToBiggestRemainder() {
        assertEquals(listOf(333_334L, 333_333L, 333_333L), split(1_000_000, listOf(1, 1, 1)))
        assertEquals(listOf(200L, 300L, 501L), split(1001, listOf(100, 150, 250)))
        assertEquals(listOf(1L, 1L, 0L), split(2, listOf(1, 1, 1)))
        assertEquals(listOf(0L, 0L), split(0, listOf(0, 0)))
        assertThrows(IllegalArgumentException::class.java) { split(5, listOf(0, 0)) }
    }

    @Test fun splitHandlesBigNumbers() {
        val parts = split(9_000_000_000_000_000L, listOf(1_000_003, 999_999, 7))
        assertEquals(9_000_000_000_000_000L, parts.sum())
    }

    @Test fun mealMathRejectsBadInput() {
        val base = MonthIn(
            DayRange(20788, 20818), SharedSplit.EQUAL, listOf(MemberIn("m1", "Rahim", 20788, null)),
            emptyList(), emptyList(), emptyList(), emptyMap(),
        )
        assertThrows(IllegalArgumentException::class.java) { MealMath.calculate(base.copy(members = emptyList())) }
        assertThrows(IllegalArgumentException::class.java) {
            MealMath.calculate(base.copy(deposits = listOf(DepositIn("d", "x", 20788, 5, EntryStatus.APPROVED))))
        }
        assertThrows(IllegalArgumentException::class.java) { MealMath.calculate(base.copy(carryIn = mapOf("x" to 5L))) }
    }

    @Test fun datesRoundTripFrom1900To2200() {
        for (d in Dates.epochDay(1900, 1, 1)..Dates.epochDay(2200, 12, 31)) {
            val (y, m, day) = Dates.ymd(d)
            assertEquals(d, Dates.epochDay(y, m, day))
        }
        assertThrows(IllegalArgumentException::class.java) { Dates.parseIsoDate("2027-02-29") }
        assertThrows(IllegalArgumentException::class.java) { Dates.periodFor(20801, 29) }
    }

    @Test fun weeksStartOnSaturday() {
        assertEquals(0, Dates.weekdayFromSaturday(Dates.parseIsoDate("2026-12-12")))
        assertEquals(3, Dates.weekdayFromSaturday(Dates.parseIsoDate("2026-12-01")))
        assertEquals(4, Dates.weekdayFromSaturday(-1))
    }

    @Test fun moneyUsesLakhGrouping() {
        assertEquals("৳0", Money.format(0))
        assertEquals("৳999", Money.format(99_900))
        assertEquals("৳12,000", Money.format(1_200_000))
        assertEquals("৳1,20,000.50", Money.format(12_000_050))
        assertEquals("৳1,23,45,678", Money.format(1_234_567_800))
        assertEquals("−৳1,575", Money.format(-157_500))
        assertEquals("+৳1,200", Money.formatSigned(120_000))
        assertEquals("৳১২,০০০", Money.format(1_200_000, bangla = true))
        assertEquals("৳50.00", Money.format(5_000, alwaysPaisa = true))
        assertEquals("12,34,567", Money.group(1_234_567))
    }

    @Test fun moneyReadsWhatPeopleType() {
        assertEquals(120_000L, Money.parse("1200"))
        assertEquals(120_000L, Money.parse("১২০০"))
        assertEquals(120_050L, Money.parse("1,200.5"))
        assertEquals(12_000_050L, Money.parse("৳ 1,20,000.50"))
        assertEquals(5L, Money.parse("0.05"))
        assertEquals(null, Money.parse("12.345"))
        assertEquals(null, Money.parse("-5"))
        assertEquals(null, Money.parse("abc"))
        assertEquals(null, Money.parse(""))
    }

    @Test fun banglaDigits() {
        assertEquals("১৪ ডিসেম্বর ২০২৬", BanglaDigits.toBangla("14 ডিসেম্বর 2026"))
        assertEquals("0123456789", BanglaDigits.toLatin("০১২৩৪৫৬৭৮৯"))
    }
}
