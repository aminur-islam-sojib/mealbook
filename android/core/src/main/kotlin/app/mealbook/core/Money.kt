package app.mealbook.core

/**
 * Taka amounts, kept as whole paisa (Long). Shown the Bangladeshi way with lakh grouping:
 * 1,20,000 rather than 120,000.
 */
object Money {
    const val SIGN = "৳"
    private const val MINUS = "−" // a real minus sign, easier to read than a hyphen

    /**
     * ৳12,000 or ৳1,20,000.50. Paisa are shown only when there are some, unless [alwaysPaisa].
     * With [bangla], the digits are Bangla: ৳১২,০০০.
     */
    fun format(paisa: Long, bangla: Boolean = false, alwaysPaisa: Boolean = false, sign: Boolean = true): String {
        val negative = paisa < 0
        val abs = if (paisa == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(paisa)
        val taka = abs / 100
        val rest = abs % 100
        val sb = StringBuilder()
        if (negative) sb.append(MINUS)
        if (sign) sb.append(SIGN)
        sb.append(group(taka))
        if (rest != 0L || alwaysPaisa) sb.append('.').append(rest.toString().padStart(2, '0'))
        val text = sb.toString()
        return if (bangla) BanglaDigits.toBangla(text) else text
    }

    /** "+৳1,200" for credit, "−৳1,575" for due: for balances. */
    fun formatSigned(paisa: Long, bangla: Boolean = false): String =
        if (paisa > 0) "+" + format(paisa, bangla) else format(paisa, bangla)

    /** 1234567 → "12,34,567": the last three digits, then pairs. */
    fun group(taka: Long): String {
        val digits = taka.toString()
        if (digits.length <= 3) return digits
        val head = digits.substring(0, digits.length - 3)
        val tail = digits.substring(digits.length - 3)
        val sb = StringBuilder()
        val start = head.length % 2
        if (start == 1) sb.append(head[0])
        var i = start
        while (i < head.length) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(head, i, i + 2)
            i += 2
        }
        return sb.append(',').append(tail).toString()
    }

    /**
     * Reads what a person typed: "1200", "১২০০", "1,200.5", "৳ 1,20,000.50". Returns paisa,
     * or null if it is not a plain non-negative amount with at most two decimals.
     */
    fun parse(text: String): Long? {
        val t = BanglaDigits.toLatin(text).replace(SIGN, "").replace(",", "").replace(" ", "").trim()
        val match = Regex("""^(\d{1,12})(?:\.(\d{0,2}))?$""").matchEntire(t) ?: return null
        val taka = match.groupValues[1].toLong()
        val p = match.groupValues[2].padEnd(2, '0').ifEmpty { "00" }.toLong()
        return taka * 100 + p
    }
}
