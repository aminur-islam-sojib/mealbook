package app.mealbook.ui.theme

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * MealBook's few icons: 24 × 24 line drawings with a 2 dp round stroke, written as SVG
 * path strings. No icon font and no icon library, so they cost almost nothing in the APK.
 */
object AppIcons {
    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in paths) {
                addPath(
                    pathData = PathParser().parsePathString(d).toNodes(),
                    stroke = SolidColor(androidx.compose.ui.graphics.Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Home by lazy { icon("home", "M3 10.5L12 3l9 7.5", "M5 9.5V20h5v-6h4v6h5V9.5") }
    val Meals by lazy { icon("meals", "M12 5a7 7 0 1 1 0 14a7 7 0 1 1 0-14z", "M12 9a3 3 0 1 1 0 6a3 3 0 1 1 0-6z", "M2 4v5", "M4 4v16", "M22 4c-1.5 1-2 3-2 5h2v11") }
    val Calendar by lazy { icon("calendar", "M4 6h16v14H4z", "M4 10h16", "M8 3v4", "M16 3v4") }
    val Wallet by lazy { icon("wallet", "M3 7h16a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z", "M3 7l12-4v4", "M16 13h2") }
    val Users by lazy { icon("users", "M9 4a3.5 3.5 0 1 1 0 7a3.5 3.5 0 1 1 0-7z", "M2.5 20c0-3.5 3-6 6.5-6s6.5 2.5 6.5 6", "M16 4.5a3.5 3.5 0 0 1 0 6.5", "M18 14.5c2 .7 3.5 2.8 3.5 5.5") }
    val Plus by lazy { icon("plus", "M12 5v14", "M5 12h14") }
    val Check by lazy { icon("check", "M5 12.5l4.5 4.5L19 7.5") }
    val Close by lazy { icon("close", "M6 6l12 12", "M18 6L6 18") }
    val Back by lazy { icon("back", "M15 5l-7 7l7 7") }
    val Forward by lazy { icon("forward", "M9 5l7 7l-7 7") }
    val Lock by lazy { icon("lock", "M6 11h12v9H6z", "M8.5 11V8a3.5 3.5 0 0 1 7 0v3") }
    val Cloud by lazy { icon("cloud", "M7 18a4.5 4.5 0 0 1-.5-9A6 6 0 0 1 18 8.5a4.75 4.75 0 0 1-.5 9.5z") }
    val Signal by lazy { icon("signal", "M4 20v-3", "M9 20v-7", "M14 20V9", "M19 20V5") }
    val Grid by lazy { icon("grid", "M4 4h16v16H4z", "M4 9.33h16", "M4 14.67h16", "M9.33 4v16", "M14.67 4v16") }
    val Box by lazy { icon("box", "M12 3l8 4.5v9L12 21l-8-4.5v-9z", "M4 7.5l8 4.5l8-4.5", "M12 12v9") }
    val Sun by lazy { icon("sun", "M12 8a4 4 0 1 1 0 8a4 4 0 1 1 0-8z", "M12 2v2", "M12 20v2", "M4.9 4.9l1.4 1.4", "M17.7 17.7l1.4 1.4", "M2 12h2", "M20 12h2", "M4.9 19.1l1.4-1.4", "M17.7 6.3l1.4-1.4") }
    val Moon by lazy { icon("moon", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z") }
    val User by lazy { icon("user", "M12 4a4 4 0 1 1 0 8a4 4 0 1 1 0-8z", "M4 21c0-4 3.5-7 8-7s8 3 8 7") }
}
