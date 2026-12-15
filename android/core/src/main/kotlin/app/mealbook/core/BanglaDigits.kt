package app.mealbook.core

/** Swaps Latin digits for Bangla digits (০-৯) and back. Other characters are kept. */
object BanglaDigits {
    private const val ZERO = '০' // U+09E6

    fun toBangla(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in '0'..'9') ZERO + (c - '0') else c)
    }

    fun toLatin(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in ZERO..ZERO + 9) '0' + (c - ZERO) else c)
    }
}
