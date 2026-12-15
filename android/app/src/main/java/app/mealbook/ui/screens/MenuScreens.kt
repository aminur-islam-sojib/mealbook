package app.mealbook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.R
import app.mealbook.data.Messes
import app.mealbook.data.Settings
import app.mealbook.data.rememberQuery
import app.mealbook.sync.ApiResult
import app.mealbook.sync.SyncResult
import app.mealbook.ui.AppText
import app.mealbook.ui.Card
import app.mealbook.ui.ChoiceChips
import app.mealbook.ui.KeyValueRow
import app.mealbook.ui.NavRow
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.ScreenScaffold
import app.mealbook.ui.SnackbarBus
import app.mealbook.ui.TextButton
import app.mealbook.ui.TextInput
import app.mealbook.ui.agoText
import app.mealbook.ui.failureText
import app.mealbook.ui.num
import app.mealbook.ui.rememberApp
import app.mealbook.ui.roleName
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import kotlinx.coroutines.launch

/** Me, my messes, sync and settings, and signing out. */
@Composable
fun MenuScreen(messId: String?, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val scope = rememberCoroutineScope()
    val me by app.session.state.collectAsStateWithLifecycle()
    val status by app.engine.status.collectAsStateWithLifecycle()
    val mine = rememberQuery(app.db) { app.db.read { Messes.mine(it) } }
    val view = messId?.let { id -> rememberQuery(app.db, id) { app.db.read { Messes.view(it, id) } } }
    val waiting = rememberQuery(app.db) { app.outbox.count() }
    var editName by rememberSaveable { mutableStateOf(false) }
    val name = rememberTextFieldState(me?.user?.name.orEmpty())
    var failure by remember { mutableStateOf<ApiResult<*>?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    val done = stringResource(R.string.done)
    val offlineText = stringResource(R.string.err_offline)

    ScreenScaffold(stringResource(R.string.menu), onBack) {
        Card {
            AppText(me?.user?.name.orEmpty(), variant = TypeVariant.Title)
            me?.user?.email?.let { AppText(it, variant = TypeVariant.Secondary, color = t.c.muted) }
            if (editName) {
                TextInput(stringResource(R.string.your_name), name, capitalize = true)
                AppText(stringResource(R.string.your_name_note), variant = TypeVariant.Secondary, color = t.c.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PillButton(stringResource(R.string.save), {
                        scope.launch {
                            val r = app.account.renameMe(name.text.toString())
                            if (r is ApiResult.Ok) editName = false else failure = r
                        }
                    }, Modifier.weight(1f), enabled = name.text.isNotBlank())
                    PillButton(stringResource(R.string.cancel), { editName = false }, Modifier.weight(1f), tone = PillTone.Outline)
                }
            } else {
                TextButton(stringResource(R.string.change_name), { editName = true })
            }
            failure?.let { AppText(failureText(it), color = t.c.negative) }
        }
        if (view != null) {
            Card {
                AppText(view.name, variant = TypeVariant.CardTitle)
                AppText(stringResource(R.string.you_are, roleName(view.role)), variant = TypeVariant.Secondary, color = t.c.muted)
                NavRow(AppIcons.Users, stringResource(R.string.members), stringResource(R.string.members_note), { onOpen("members") })
                NavRow(AppIcons.User, stringResource(R.string.my_membership), stringResource(R.string.my_membership_note), { onOpen("member?id=${view.memberId}") })
            }
        }
        Card {
            AppText(stringResource(R.string.my_messes), variant = TypeVariant.CardTitle)
            if (mine.size > 1) {
                ChoiceChips(mine.map { it.id to it.name }, messId.orEmpty()) {
                    app.account.setCurrent(it)
                    onBack()
                }
            }
            NavRow(AppIcons.Home, stringResource(R.string.create_mess), stringResource(R.string.create_another_note), { onOpen("create") })
            NavRow(AppIcons.Plus, stringResource(R.string.join_mess), stringResource(R.string.join_mess_note), { onOpen("join") })
        }
        Card {
            AppText(stringResource(R.string.sync), variant = TypeVariant.CardTitle)
            KeyValueRow(stringResource(R.string.last_synced), status.lastSyncAt?.let { agoText(it, System.currentTimeMillis()) } ?: "—")
            KeyValueRow(stringResource(R.string.waiting_to_send), num(waiting))
            if (messId != null) {
                PillButton(stringResource(if (syncing) R.string.syncing else R.string.sync_now), {
                    syncing = true
                    scope.launch {
                        val r = app.engine.syncOnce(messId)
                        syncing = false
                        SnackbarBus.show(if (r == SyncResult.OFFLINE) offlineText else done)
                    }
                }, Modifier.fillMaxWidth(), icon = AppIcons.Cloud, tone = PillTone.Outline, enabled = !syncing)
            }
            NavRow(AppIcons.Sun, stringResource(R.string.settings), stringResource(R.string.settings_note), { onOpen("settings") })
        }
        if (confirmSignOut) {
            Card {
                AppText(
                    if (waiting > 0) pluralStringResource(R.plurals.signout_unsent, waiting, num(waiting)) else stringResource(R.string.signout_confirm),
                    color = t.c.negative,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PillButton(stringResource(R.string.signout), { scope.launch { app.account.signOut() } }, Modifier.weight(1f))
                    PillButton(stringResource(R.string.cancel), { confirmSignOut = false }, Modifier.weight(1f), tone = PillTone.Outline)
                }
            }
        } else {
            TextButton(stringResource(R.string.signout), { confirmSignOut = true }, Modifier.fillMaxWidth(), danger = true)
        }
        AppText(stringResource(R.string.version_note), variant = TypeVariant.Tiny, color = t.c.muted)
    }
}

/** Theme, text size and the server address. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val server = rememberTextFieldState(settings.serverUrl)
    val saved = stringResource(R.string.saved)

    ScreenScaffold(stringResource(R.string.settings), onBack) {
        Card {
            AppText(stringResource(R.string.theme), variant = TypeVariant.CardTitle)
            ChoiceChips(
                listOf("system" to stringResource(R.string.theme_system), "light" to stringResource(R.string.theme_light), "dark" to stringResource(R.string.theme_dark)),
                settings.themeMode,
            ) { mode -> app.settings.update { it.copy(themeMode = mode) } }
            AppText(stringResource(R.string.text_size), variant = TypeVariant.CardTitle)
            ChoiceChips(
                Settings.TEXT_SCALES.zip(listOf(R.string.text_small, R.string.text_normal, R.string.text_large, R.string.text_largest)).map { (s, r) -> s to stringResource(r) },
                settings.textScale,
            ) { scale -> app.settings.update { it.copy(textScale = scale) } }
        }
        Card {
            TextInput(stringResource(R.string.server_url), server, keyboard = KeyboardType.Uri)
            AppText(stringResource(R.string.server_help), variant = TypeVariant.Secondary, color = t.c.muted)
            PillButton(stringResource(R.string.save), {
                app.settings.update { it.copy(serverUrl = server.text.toString().trim()) }
                app.engine.restartLive(now = true)
                SnackbarBus.show(saved)
            }, Modifier.fillMaxWidth(), tone = PillTone.Outline, enabled = server.text.isNotBlank() && server.text.toString().trim() != settings.serverUrl)
        }
    }
}
