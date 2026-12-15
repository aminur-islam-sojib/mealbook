package app.mealbook.core

import app.mealbook.core.model.DayRange

// Calendar days as epoch days (days since 1970-01-01), in Dhaka local time.
// Must match server/src/rules/dates.ts (checked by shared/fixtures/dates.json).

data class Ymd(val year: Int, val month: Int, val day: Int)

object Dates {
    /** Epoch day from a calendar date (proleptic Gregorian). */
    fun epochDay(year: Int, month: Int, day: Int): Int {
        val y = if (month <= 2) year - 1 else year
        val era = Math.floorDiv(y, 400)
        val yoe = y - era * 400
        val mp = (month + 9) % 12
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /** Calendar date from an epoch day. */
    fun ymd(epoch: Int): Ymd {
        val z = epoch + 719468
        val era = Math.floorDiv(z, 146097)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val day = doy - (153 * mp + 2) / 5 + 1
        val month = if (mp < 10) mp + 3 else mp - 9
        return Ymd(yoe + era * 400 + if (month <= 2) 1 else 0, month, day)
    }

    fun isoDate(epoch: Int): String {
        val (y, m, d) = ymd(epoch)
        return "%04d-%02d-%02d".format(y, m, d)
    }

    fun parseIsoDate(text: String): Int {
        val match = Regex("""^(\d{4})-(\d{2})-(\d{2})$""").matchEntire(text)
            ?: throw IllegalArgumentException("not a date: $text")
        val (y, m, d) = match.destructured.toList().map { it.toInt() }
        require(m in 1..12 && d in 1..daysInMonth(y, m)) { "not a date: $text" }
        return epochDay(y, m, d)
    }

    fun isLeapYear(year: Int) = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        2 -> if (isLeapYear(year)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    /** 0 = Saturday ... 6 = Friday (Bangladesh weeks start on Saturday). */
    fun weekdayFromSaturday(epoch: Int): Int = Math.floorMod(epoch + 5, 7)

    /** The billing month that contains [day], for a mess whose month starts on [monthStartDay] (1..28). */
    fun periodFor(day: Int, monthStartDay: Int): DayRange {
        require(monthStartDay in 1..28) { "monthStartDay must be 1..28, got $monthStartDay" }
        val d = ymd(day)
        var year = d.year
        var month = d.month
        if (d.day < monthStartDay) {
            month -= 1
            if (month == 0) {
                month = 12
                year -= 1
            }
        }
        val start = epochDay(year, month, monthStartDay)
        val next = if (month == 12) epochDay(year + 1, 1, monthStartDay) else epochDay(year, month + 1, monthStartDay)
        return DayRange(start, next - 1)
    }
}
