package app.mealbook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.R
import app.mealbook.core.model.Role
import app.mealbook.core.rules.Action
import app.mealbook.core.rules.Cutoff
import app.mealbook.core.rules.can
import app.mealbook.data.Members
import app.mealbook.data.Messes
import app.mealbook.data.rememberQuery
import app.mealbook.ui.AppText
import app.mealbook.ui.Avatar
import app.mealbook.ui.Card
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.HeroCard
import app.mealbook.ui.Icon
import app.mealbook.ui.IconButton
import app.mealbook.ui.NoteLine
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.ScreenScaffold
import app.mealbook.ui.TextButton
import app.mealbook.ui.agoText
import app.mealbook.ui.cutoffText
import app.mealbook.ui.dayLabel
import app.mealbook.ui.digits
import app.mealbook.ui.mealUnitsText
import app.mealbook.ui.num
import app.mealbook.ui.rememberApp
import app.mealbook.ui.roleName
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import kotlinx.coroutines.delay

/**
 * Home, Phase 2: the mess, my role, today's meal types with their cutoffs, and the members.
 * Meals and money join in Phases 3 to 5.
 */
@Composable
fun HomeScreen(messId: String, onOpen: (String) -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val now by produceState(app.engine.now()) {
        while (true) {
            delay(30_000)
            value = app.engine.now()
        }
    }
    val today = Cutoff.dhakaDay(now)
    val status by app.engine.status.collectAsStateWithLifecycle()
    val view = rememberQuery(app.db, messId) { app.db.read { Messes.view(it, messId) } } ?: return
    val mine = rememberQuery(app.db) { app.db.read { Messes.mine(it) } }
    val mealTypes = rememberQuery(app.db, messId) { app.db.read { Messes.mealTypes(it, messId) } }
    val locked = rememberQuery(app.db, messId, today) { app.db.read { Messes.lockedOn(it, messId, today) } }
    val members = rememberQuery(app.db, messId, today) { app.db.read { Members.list(it, messId) }.filter { it.isActiveOn(today) || it.joinedDay > today } }
    val waiting = rememberQuery(app.db, messId) { app.outbox.count(messId) }

    ScreenScaffold(view.name, onBack = null, trailing = {
        IconButton(AppIcons.Grid, stringResource(R.string.menu), { onOpen("menu") })
    }) {
        if (mine.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                mine.forEach { m -> Chip(m.name, if (m.id == messId) ChipLook.Filled else ChipLook.Pale) { app.account.setCurrent(m.id) } }
            }
        }
        HeroCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                AppText(dayLabel(today), Modifier.weight(1f), TypeVariant.CardTitle, t.c.primaryDark)
                Chip(roleName(view.role), ChipLook.Filled)
            }
            AppText(stringResource(R.string.home_welcome, view.name), variant = TypeVariant.Title, color = t.c.primaryDark)
            AppText(
                when {
                    waiting > 0 -> pluralStringResource(R.plurals.changes_waiting, waiting, num(waiting))
                    status.lastSyncAt != null -> stringResource(R.string.synced_ago, agoText(status.lastSyncAt!!, System.currentTimeMillis()))
                    else -> stringResource(R.string.syncing)
                },
                variant = TypeVariant.Secondary, color = t.c.primaryDark,
            )
        }
        if (!view.synced) {
            Card { AppText(stringResource(R.string.getting_mess), color = t.c.muted) }
        }
        if (mealTypes.isNotEmpty()) {
            Card {
                AppText(stringResource(R.string.todays_meals), variant = TypeVariant.CardTitle)
                mealTypes.forEach { mt ->
                    val isLocked = mt.id in locked || Cutoff.isLocked(Cutoff.cutoffMillis(today, mt.cutoffDayOffset, mt.cutoffMinute), now)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        Icon(if (isLocked) AppIcons.Lock else AppIcons.Meals, 20.dp, if (isLocked) t.c.muted else t.c.primary)
                        Column(Modifier.weight(1f)) {
                            AppText(mt.name, variant = TypeVariant.Body, bold = true)
                            AppText(
                                if (isLocked) stringResource(R.string.meal_locked)
                                else stringResource(R.string.meal_open_until, cutoffText(mt.cutoffDayOffset, mt.cutoffMinute)),
                                variant = TypeVariant.Secondary, color = t.c.muted,
                            )
                        }
                        if (mt.weight != 100) Chip(stringResource(R.string.meal_weight, digits(mealUnitsText(mt.weight.toLong()))), ChipLook.Mint)
                    }
                }
                NoteLine(AppIcons.Calendar, stringResource(R.string.meals_next_phase))
            }
        }
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText(stringResource(R.string.members_count, num(members.size)), Modifier.weight(1f), TypeVariant.CardTitle)
                TextButton(stringResource(R.string.see_all), { onOpen("members") })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                members.take(8).forEach { m -> Avatar(m.name) }
            }
            AppText(members.take(8).joinToString(", ") { it.name }, variant = TypeVariant.Secondary, color = t.c.muted, maxLines = 2)
            if (view.role.can(Action.INVITE)) {
                PillButton(stringResource(R.string.invite_someone), { onOpen("invite") }, Modifier.fillMaxWidth(), icon = AppIcons.Plus, tone = PillTone.Outline)
            }
        }
        if (view.role == Role.MEMBER) {
            NoteLine(AppIcons.User, stringResource(R.string.member_note))
        }
        NoteLine(AppIcons.Wallet, stringResource(R.string.money_next_phase))
    }
}
