package app.mealbook.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import app.mealbook.core.BanglaDigits
import app.mealbook.core.Money

/** True when the phone is in Bangla: numbers are then shown with Bangla digits. */
@Composable
@ReadOnlyComposable
fun banglaDigits(): Boolean = LocalConfiguration.current.locales[0].language == "bn"

/** A number in the phone's digits, with lakh grouping for big ones. */
@Composable
@ReadOnlyComposable
fun num(n: Long): String {
    val text = if (n < 0) "−" + Money.group(-n) else Money.group(n)
    return if (banglaDigits()) BanglaDigits.toBangla(text) else text
}

@Composable
@ReadOnlyComposable
fun num(n: Int): String = num(n.toLong())

/** Any text with its Latin digits swapped when the phone is in Bangla. */
@Composable
@ReadOnlyComposable
fun digits(text: String): String = if (banglaDigits()) BanglaDigits.toBangla(text) else text

/** Taka from paisa in the phone's digits. */
@Composable
@ReadOnlyComposable
fun taka(paisa: Long, alwaysPaisa: Boolean = false): String = Money.format(paisa, banglaDigits(), alwaysPaisa)

/** Meal units are hundredths: 7550 → "75.5". */
fun mealUnitsText(units: Long): String {
    val whole = units / 100
    val rest = units % 100
    return if (rest == 0L) whole.toString() else "$whole." + rest.toString().padStart(2, '0').trimEnd('0')
}
