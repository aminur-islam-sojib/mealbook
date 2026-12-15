package app.mealbook.core.rules

// Meal cutoffs in Dhaka time. Asia/Dhaka is UTC+6 all year (no daylight saving).
// Must match server/src/rules/cutoff.ts (checked by shared/fixtures/cutoffs.json).

object Cutoff {
    const val DHAKA_OFFSET_MS = 6L * 60 * 60 * 1000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * The moment a meal on [day] stops being editable by members. [cutoffDayOffset] is 0 (same day)
     * or -1 (the day before); [cutoffMinute] is minutes after midnight.
     */
    fun cutoffMillis(day: Int, cutoffDayOffset: Int, cutoffMinute: Int): Long =
        (day + cutoffDayOffset) * DAY_MS + cutoffMinute * 60_000L - DHAKA_OFFSET_MS

    fun isLocked(cutoffMillis: Long, nowMillis: Long): Boolean = nowMillis >= cutoffMillis

    /** Today's epoch day in Dhaka. */
    fun dhakaDay(nowMillis: Long): Int = Math.floorDiv(nowMillis + DHAKA_OFFSET_MS, DAY_MS).toInt()

    /** Minutes since Dhaka midnight, 0..1439. */
    fun dhakaMinute(nowMillis: Long): Int =
        (Math.floorMod(nowMillis + DHAKA_OFFSET_MS, DAY_MS) / 60_000L).toInt()
}
