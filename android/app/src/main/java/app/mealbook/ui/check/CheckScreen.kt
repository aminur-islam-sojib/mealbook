package app.mealbook.ui.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.MealBookApp
import app.mealbook.R
import app.mealbook.core.rules.MealMath
import app.mealbook.ui.AppText
import app.mealbook.ui.BalanceAmount
import app.mealbook.ui.Card
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.HeroCard
import app.mealbook.ui.Icon
import app.mealbook.ui.IconButton
import app.mealbook.ui.NavRow
import app.mealbook.ui.ScreenHeader
import app.mealbook.ui.StatTile
import app.mealbook.ui.TileLook
import app.mealbook.ui.banglaDigits
import app.mealbook.ui.digits
import app.mealbook.ui.mealUnitsText
import app.mealbook.ui.taka
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import java.io.File
import java.util.Locale

/**
 * Phase 0's home: the worked example worked out live by the shared rules (core module),
 * the four spikes, and the theme. Replaced by the real Home in Phase 2.
 */
@Composable
fun CheckScreen(onOpen: (String) -> Unit) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as MealBookApp
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val result = remember { MealMath.calculate(WorkedExample.month) }
    val apkMb = remember { File(app.applicationInfo.sourceDir).length() / 1_048_576.0 }
    val bangla = banglaDigits()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.app_name), onBack = null, backLabel = stringResource(R.string.back)) {
            Chip(stringResource(R.string.phase0_chip), ChipLook.Filled)
            Spacer(Modifier.padding(start = Space.sm))
            IconButton(
                icon = if (t.dark) AppIcons.Moon else AppIcons.Sun,
                label = stringResource(R.string.change_theme),
                onClick = {
                    app.settings.update {
                        it.copy(themeMode = when (it.themeMode) { "system" -> "light"; "light" -> "dark"; else -> "system" })
                    }
                },
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .navigationBarsPadding()
                .padding(bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HeroCard {
                Chip(stringResource(R.string.worked_example))
                AppText(stringResource(R.string.meal_rate), variant = TypeVariant.Secondary, color = t.c.muted)
                AppText(taka(result.mealRatePaisa ?: 0, alwaysPaisa = true), variant = TypeVariant.Hero, color = t.c.primaryDark)
                AppText(
                    stringResource(R.string.meal_rate_note, taka(result.totalBazar), digits(mealUnitsText(result.totalUnits))),
                    variant = TypeVariant.Secondary,
                    color = t.c.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StatTile(stringResource(R.string.bazar), taka(result.totalBazar), TileLook.Green, Modifier.weight(1f))
                StatTile(stringResource(R.string.shared_costs), taka(result.totalShared), TileLook.Mint, Modifier.weight(1f))
                StatTile(stringResource(R.string.cash_in_hand), taka(result.cashInHand), TileLook.Gold, Modifier.weight(1f))
            }
            Card {
                AppText(stringResource(R.string.balances), Modifier.semantics { heading() }, TypeVariant.CardTitle)
                for (line in result.lines) {
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AppText(WorkedExample.names.getValue(line.memberId), variant = TypeVariant.Body, bold = true)
                            AppText(
                                stringResource(R.string.meals_count, digits(mealUnitsText(line.mealUnits))),
                                variant = TypeVariant.Label,
                                color = t.c.muted,
                            )
                        }
                        BalanceAmount(line.balance, stringResource(R.string.gets_back), stringResource(R.string.must_pay), bangla)
                    }
                }
                val adds = result.lines.sumOf { it.balance } == result.cashInHand
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Icon(if (adds) AppIcons.Check else AppIcons.Close, 18.dp, if (adds) t.c.primary else t.c.negative)
                    AppText(
                        stringResource(if (adds) R.string.balances_add_up else R.string.balances_dont_add_up),
                        variant = TypeVariant.Secondary,
                        color = if (adds) t.c.primary else t.c.negative,
                    )
                }
            }
            Card {
                AppText(stringResource(R.string.spikes), Modifier.semantics { heading() }, TypeVariant.CardTitle)
                NavRow(AppIcons.User, stringResource(R.string.s1_title), stringResource(R.string.s1_note), { onOpen("signin") })
                NavRow(AppIcons.Signal, stringResource(R.string.s2_title), stringResource(R.string.s2_note), { onOpen("ping") })
                NavRow(AppIcons.Grid, stringResource(R.string.s3_title), stringResource(R.string.s3_note), { onOpen("sheet") })
                NavRow(
                    AppIcons.Box, stringResource(R.string.s4_title), stringResource(R.string.s4_note), null,
                    badge = stringResource(R.string.size_value, digits(String.format(Locale.US, "%.2f", apkMb))),
                )
            }
            Card {
                NavRow(
                    AppIcons.Sun, stringResource(R.string.theme_and_parts), stringResource(R.string.theme_and_parts_note),
                    { onOpen("gallery") },
                    badge = stringResource(
                        when (settings.themeMode) { "light" -> R.string.theme_light; "dark" -> R.string.theme_dark; else -> R.string.theme_system },
                    ),
                )
            }
            Spacer(Modifier.height(Space.sm))
        }
    }
}
