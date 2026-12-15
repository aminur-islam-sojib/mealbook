package app.mealbook.core.rules

// Input limits, shared with server/src/rules/validate.ts (checked by shared/fixtures/validate.json).

object Validate {
    const val MEAL_QTY_MAX = 5
    const val GUEST_QTY_MAX = 10
    const val AMOUNT_MAX = 10_000_000_000L // ৳10 crore, in paisa
    const val WEIGHT_MAX = 500
    const val NAME_MAX = 40
    const val TITLE_MAX = 60
    const val NOTE_MAX = 200

    fun mealQty(v: Int) = v in 0..MEAL_QTY_MAX
    fun guestQty(v: Int) = v in 0..GUEST_QTY_MAX
    fun costAmount(v: Long) = v in 1..AMOUNT_MAX
    fun depositAmount(v: Long) = v != 0L && v in -AMOUNT_MAX..AMOUNT_MAX
    fun weight(v: Int) = v in 1..WEIGHT_MAX
    fun cutoffMinute(v: Int) = v in 0..1439
    fun cutoffDayOffset(v: Int) = v == 0 || v == -1
    fun monthStartDay(v: Int) = v in 1..28
    fun name(v: String) = v.trim().length in 1..NAME_MAX
    fun title(v: String) = v.trim().length in 1..TITLE_MAX
    fun note(v: String) = v.length <= NOTE_MAX
}
