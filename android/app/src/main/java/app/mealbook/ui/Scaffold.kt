package app.mealbook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.MealBookApp
import app.mealbook.R
import app.mealbook.data.rememberQuery
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant

/** The app object, for screens: database, session, sync and account actions. */
@Composable
fun rememberApp(): MealBookApp = LocalContext.current.applicationContext as MealBookApp

/** A screen: title row, the offline strip, then a scrolling column of cards. */
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack, stringResource(R.string.back), trailing)
        OfflineStrip()
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .navigationBarsPadding()
                .padding(top = Space.xs, bottom = 96.dp), // room above the snackbar
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

/**
 * Shown while the phone has no network, or the server doesn't answer. Changes still work:
 * they wait in the outbox, and the strip says how many.
 */
@Composable
fun OfflineStrip() {
    val app = rememberApp()
    val t = LocalTheme.current
    val online by app.network.online.collectAsStateWithLifecycle()
    val status by app.engine.status.collectAsStateWithLifecycle()
    val signedIn by app.session.state.collectAsStateWithLifecycle()
    val waiting = rememberQuery(app.db) { app.outbox.count() }
    if (signedIn == null || (online && status.reachable)) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.screen, vertical = Space.xs)
            .clip(RoundedCornerShape(Radius.tile))
            .background(t.c.gold)
            .padding(horizontal = Space.md, vertical = Space.sm)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(AppIcons.Cloud, 18.dp, t.c.onGold)
        Column(Modifier.weight(1f)) {
            AppText(
                stringResource(if (!online) R.string.offline_title else R.string.unreachable_title),
                variant = TypeVariant.Label, color = t.c.onGold, bold = true,
            )
            AppText(
                if (waiting > 0) pluralStringResource(R.plurals.offline_waiting, waiting, num(waiting)) else stringResource(R.string.offline_note),
                variant = TypeVariant.Tiny, color = t.c.onGold,
            )
        }
    }
}
