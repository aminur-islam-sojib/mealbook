package app.mealbook.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.R
import app.mealbook.core.InviteCodes
import app.mealbook.core.api.Preset
import app.mealbook.core.model.SharedSplit
import app.mealbook.sync.ApiResult
import app.mealbook.ui.AppText
import app.mealbook.ui.Card
import app.mealbook.ui.ChoiceChips
import app.mealbook.ui.HeroCard
import app.mealbook.ui.IconButton
import app.mealbook.ui.NavRow
import app.mealbook.ui.PillButton
import app.mealbook.ui.ScreenScaffold
import app.mealbook.ui.TextButton
import app.mealbook.ui.TextInput
import app.mealbook.ui.banglaDigits
import app.mealbook.ui.failureText
import app.mealbook.ui.rememberApp
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.TypeVariant
import kotlinx.coroutines.launch

/** Signed in, but in no mess yet: make one, or join one with a code. */
@Composable
fun StartScreen(onCreate: () -> Unit, onJoin: () -> Unit, onMenu: () -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val me by app.session.state.collectAsStateWithLifecycle()
    ScreenScaffold(stringResource(R.string.app_name), onBack = null, trailing = {
        IconButton(AppIcons.Grid, stringResource(R.string.menu), onMenu)
    }) {
        HeroCard {
            AppText(stringResource(R.string.start_hello, me?.user?.name.orEmpty()), variant = TypeVariant.Title, color = t.c.primaryDark)
            AppText(stringResource(R.string.start_note), color = t.c.primaryDark)
        }
        Card {
            NavRow(AppIcons.Home, stringResource(R.string.create_mess), stringResource(R.string.create_mess_note), onCreate)
            NavRow(AppIcons.Users, stringResource(R.string.join_mess), stringResource(R.string.join_mess_note), onJoin)
        }
    }
}

/** A new mess: its name, the meals it has, the meal names' language, and how shared costs split. */
@Composable
fun CreateMessScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val scope = rememberCoroutineScope()
    val name = rememberTextFieldState()
    var preset by rememberSaveable { mutableStateOf(Preset.THREE_MEALS) }
    val phoneInBangla = banglaDigits()
    var lang by rememberSaveable { mutableStateOf(if (phoneInBangla) "bn" else "en") }
    var split by rememberSaveable { mutableStateOf(SharedSplit.EQUAL) }
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ApiResult<*>?>(null) }

    ScreenScaffold(stringResource(R.string.create_mess), onBack) {
        Card {
            TextInput(stringResource(R.string.mess_name), name, hint = stringResource(R.string.mess_name_hint), capitalize = true)
        }
        Card {
            AppText(stringResource(R.string.meals_a_day), variant = TypeVariant.CardTitle)
            ChoiceChips(
                listOf(
                    Preset.THREE_MEALS to stringResource(R.string.preset_three),
                    Preset.TWO_MEALS to stringResource(R.string.preset_two),
                    Preset.RAMADAN to stringResource(R.string.preset_ramadan),
                ),
                preset,
            ) { preset = it }
            AppText(
                stringResource(
                    when (preset) {
                        Preset.THREE_MEALS -> R.string.preset_three_note
                        Preset.TWO_MEALS -> R.string.preset_two_note
                        Preset.RAMADAN -> R.string.preset_ramadan_note
                    },
                ),
                variant = TypeVariant.Secondary, color = t.c.muted,
            )
            AppText(stringResource(R.string.meal_names), variant = TypeVariant.CardTitle)
            ChoiceChips(listOf("en" to "Breakfast, Lunch…", "bn" to "সকাল, দুপুর…"), lang) { lang = it }
        }
        Card {
            AppText(stringResource(R.string.shared_split), variant = TypeVariant.CardTitle)
            ChoiceChips(
                listOf(SharedSplit.EQUAL to stringResource(R.string.split_equal), SharedSplit.BY_DAYS to stringResource(R.string.split_by_days)),
                split,
            ) { split = it }
            AppText(
                stringResource(if (split == SharedSplit.EQUAL) R.string.split_equal_note else R.string.split_by_days_note),
                variant = TypeVariant.Secondary, color = t.c.muted,
            )
            AppText(stringResource(R.string.settings_later), variant = TypeVariant.Secondary, color = t.c.muted)
        }
        failure?.let { AppText(failureText(it), color = t.c.negative) }
        PillButton(
            stringResource(if (working) R.string.working else R.string.create_mess_button),
            {
                working = true
                failure = null
                scope.launch {
                    val r = app.account.createMess(name.text.toString(), preset, lang, split)
                    working = false
                    if (r is ApiResult.Ok) onDone() else failure = r
                }
            },
            Modifier.fillMaxWidth(), icon = AppIcons.Check, enabled = !working && name.text.isNotBlank(),
        )
    }
}

/** Join with a code. The person can paste the whole message they were sent; the code is found in it. */
@Composable
fun JoinScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val scope = rememberCoroutineScope()
    val text = rememberTextFieldState()
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ApiResult<*>?>(null) }
    val code = InviteCodes.find(text.text.toString())

    ScreenScaffold(stringResource(R.string.join_mess), onBack) {
        Card {
            TextInput(stringResource(R.string.join_paste), text, hint = "K7Q2-M9XA", lines = 3)
            AppText(
                if (code != null) stringResource(R.string.join_found, InviteCodes.display(code))
                else stringResource(R.string.join_help),
                variant = TypeVariant.Secondary, color = if (code != null) t.c.primary else t.c.muted,
            )
        }
        failure?.let { r ->
            val f = r as? ApiResult.Failed
            AppText(
                if (f?.error == "NOT_FOUND" || f?.error == "INVALID") stringResource(R.string.join_bad_code) else failureText(r),
                color = t.c.negative,
            )
        }
        PillButton(
            stringResource(if (working) R.string.working else R.string.join_button),
            {
                working = true
                failure = null
                scope.launch {
                    val r = app.account.join(code!!)
                    working = false
                    if (r is ApiResult.Ok) onDone() else failure = r
                }
            },
            Modifier.fillMaxWidth(), icon = AppIcons.Check, enabled = !working && code != null,
        )
        TextButton(stringResource(R.string.cancel), onBack, Modifier.fillMaxWidth())
    }
}
