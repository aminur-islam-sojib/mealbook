package app.mealbook.ui.check

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.MealBookApp
import app.mealbook.R
import app.mealbook.ui.AppText
import app.mealbook.ui.BalanceAmount
import app.mealbook.ui.Card
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.ScreenHeader
import app.mealbook.ui.StatTile
import app.mealbook.ui.TileLook
import app.mealbook.ui.ToggleRow
import app.mealbook.ui.banglaDigits
import app.mealbook.ui.digits
import app.mealbook.ui.taka
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant

/** Every colour and part of the green theme on one screen, with the theme and text-size choices. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(onBack: () -> Unit) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as MealBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    var lunch by remember { mutableStateOf(true) }
    var dinner by remember { mutableStateOf(false) }
    val bangla = banglaDigits()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.theme_and_parts), onBack, stringResource(R.string.back))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .navigationBarsPadding()
                .padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card {
                Heading(stringResource(R.string.theme))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark).forEach { (mode, label) ->
                        Chip(stringResource(label), if (settings.themeMode == mode) ChipLook.Filled else ChipLook.Pale) {
                            app.settings.update { it.copy(themeMode = mode) }
                        }
                    }
                }
                Heading(stringResource(R.string.text_size))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    listOf(0.9 to R.string.text_small, 1.0 to R.string.text_normal, 1.15 to R.string.text_large, 1.3 to R.string.text_largest)
                        .forEach { (scale, label) ->
                            Chip(stringResource(label), if (settings.textScale == scale) ChipLook.Filled else ChipLook.Pale) {
                                app.settings.update { it.copy(textScale = scale) }
                            }
                        }
                }
            }
            Card {
                Heading(stringResource(R.string.tiles))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    StatTile(stringResource(R.string.my_meals), digits("26"), TileLook.Green, Modifier.weight(1f), progress = 26 / 35f)
                    StatTile(stringResource(R.string.my_cost), taka(630_000), TileLook.Mint, Modifier.weight(1f))
                    StatTile(stringResource(R.string.my_deposit), taka(750_000), TileLook.Gold, Modifier.weight(1f))
                }
                BalanceAmount(120_000, stringResource(R.string.gets_back), stringResource(R.string.must_pay), bangla, TypeVariant.Stat)
                BalanceAmount(-157_500, stringResource(R.string.gets_back), stringResource(R.string.must_pay), bangla, TypeVariant.Stat)
            }
            Card {
                Heading(stringResource(R.string.buttons))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PillButton(stringResource(R.string.save), {}, Modifier.weight(1f), icon = AppIcons.Check)
                    PillButton(stringResource(R.string.cancel), {}, Modifier.weight(1f), tone = PillTone.Outline)
                }
                Heading(stringResource(R.string.chips))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Chip(stringResource(R.string.december), ChipLook.Filled)
                    Chip(stringResource(R.string.waiting_approval), ChipLook.Gold)
                }
                Heading(stringResource(R.string.toggles))
                ToggleRow(stringResource(R.string.lunch_tomorrow), lunch) { lunch = it }
                ToggleRow(stringResource(R.string.dinner_tomorrow), dinner) { dinner = it }
            }
            Card {
                Heading(stringResource(R.string.colours))
                val c = t.c
                listOf(
                    "primary" to c.primary, "primaryDark" to c.primaryDark, "greenCard" to c.greenCard,
                    "mint" to c.mint, "mintLight" to c.mintLight, "mintPale" to c.mintPale,
                    "heroFrom" to c.heroFrom, "heroTo" to c.heroTo, "bg" to c.bg, "card" to c.card,
                    "line" to c.line, "ink" to c.ink, "muted" to c.muted, "gold" to c.gold,
                    "guestDot" to c.guestDot, "negative" to c.negative, "off" to c.off,
                ).forEach { (name, color) -> Swatch(name, color) }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    AppText(text, Modifier.semantics { heading() }, TypeVariant.CardTitle)
}

@Composable
private fun Swatch(name: String, color: Color) {
    val t = LocalTheme.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Box(
            Modifier
                .size(36.dp, 24.dp)
                .border(1.dp, t.c.line, RoundedCornerShape(Radius.chip / 2))
                .background(color, RoundedCornerShape(Radius.chip / 2)),
        )
        AppText(name, Modifier.width(110.dp), TypeVariant.Secondary)
        AppText(hex(color), variant = TypeVariant.Secondary, color = t.c.muted)
    }
}

private fun hex(c: Color): String {
    val argb = (c.alpha * 255).toInt() shl 24 or ((c.red * 255).toInt() shl 16) or ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt()
    return "#%06X".format(argb and 0xFFFFFF)
}
