package app.mealbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The green theme tokens from docs/DESIGN.md section 2. */
@Immutable
data class Colors(
    val primary: Color,
    val primaryDark: Color,
    val onPrimary: Color,
    val greenCard: Color,
    val mint: Color,
    val mintLight: Color,
    val mintPale: Color,
    val heroFrom: Color,
    val heroTo: Color,
    val bg: Color,
    val card: Color,
    val line: Color,
    val ink: Color,
    val muted: Color,
    val gold: Color,
    val onGold: Color,
    val guestDot: Color,
    val negative: Color,
    val off: Color,
    val offTrack: Color,
    val scrim: Color,
)

val LightColors = Colors(
    primary = Color(0xFF04765F),
    primaryDark = Color(0xFF035948),
    onPrimary = Color(0xFFFFFFFF),
    greenCard = Color(0xFF04765F),
    mint = Color(0xFF67BFB1),
    mintLight = Color(0xFFA6E3D7),
    mintPale = Color(0xFFDDF5EF),
    heroFrom = Color(0xFFC3F4EC),
    heroTo = Color(0xFFE8FDF9),
    bg = Color(0xFFF2FBF8),
    card = Color(0xFFFFFFFF),
    line = Color(0xFFE3EFEB),
    ink = Color(0xFF0F1F1B),
    muted = Color(0xFF4A6A66),
    gold = Color(0xFFF6DD82),
    onGold = Color(0xFF4A3700),
    guestDot = Color(0xFFE0A91B),
    negative = Color(0xFFA85808),
    off = Color(0xFFD3DDDA),
    offTrack = Color(0xFFC9D6D2),
    scrim = Color(0x730F1F1B),
)

val DarkColors = Colors(
    primary = Color(0xFF3CC4A6),
    primaryDark = Color(0xFFA6E3D7),
    onPrimary = Color(0xFF0C1A17),
    greenCard = Color(0xFF0F5A4A),
    mint = Color(0xFF3E8F82),
    mintLight = Color(0xFF1E4A41),
    mintPale = Color(0xFF183129),
    heroFrom = Color(0xFF123D35),
    heroTo = Color(0xFF13261F),
    bg = Color(0xFF0C1A17),
    card = Color(0xFF13261F),
    line = Color(0xFF22392F),
    ink = Color(0xFFE6F4F0),
    muted = Color(0xFF93B3AC),
    gold = Color(0xFFF6DD82),
    onGold = Color(0xFF4A3700),
    guestDot = Color(0xFFE0A91B),
    negative = Color(0xFFF0A060),
    off = Color(0xFF2C403A),
    offTrack = Color(0xFF2C403A),
    scrim = Color(0x99000000),
)

object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 22.dp
    /** Left and right padding of every screen. */
    val screen = 18.dp
}

object Radius {
    val chip = 12.dp
    val cell = 12.dp
    val tile = 16.dp
    val card = 20.dp
    val hero = 22.dp
    val pill = 23.dp
}

enum class TypeVariant(val size: Int, val weight: Int, val lineHeight: Int) {
    Hero(34, 700, 40),
    Ring(30, 700, 36),
    Stat(20, 700, 26),
    Title(19, 700, 25),
    CardTitle(15, 700, 20),
    Body(14, 400, 20),
    Secondary(13, 400, 18),
    Label(12, 500, 16),
    Tiny(11, 500, 14),
}

@Immutable
class MealBookTheme(val dark: Boolean, val c: Colors, private val scale: Float) {
    private val styles = TypeVariant.entries.associateWith { v ->
        TextStyle(
            color = c.ink,
            fontSize = Math.round(v.size * scale).sp,
            lineHeight = Math.round(v.lineHeight * scale).sp,
            fontWeight = FontWeight(v.weight),
            // Equal-width digits so amounts line up in columns.
            fontFeatureSettings = "tnum",
        )
    }

    /** Text style for a variant, scaled by the user's text-size setting. */
    fun type(v: TypeVariant): TextStyle = styles.getValue(v)
}

val LocalTheme = staticCompositionLocalOf { MealBookTheme(false, LightColors, 1f) }

/** themeMode: "system" | "light" | "dark" */
@Composable
fun MealBookTheme(themeMode: String, textScale: Float, content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val dark = themeMode == "dark" || (themeMode == "system" && system)
    val theme = remember(dark, textScale) { MealBookTheme(dark, if (dark) DarkColors else LightColors, textScale) }
    CompositionLocalProvider(LocalTheme provides theme, content = content)
}
