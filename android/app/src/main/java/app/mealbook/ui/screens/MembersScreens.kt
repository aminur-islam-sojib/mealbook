package app.mealbook.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.mealbook.R
import app.mealbook.core.Ids
import app.mealbook.core.InviteCodes
import app.mealbook.core.api.AddMemberWithoutApp
import app.mealbook.core.api.Invite
import app.mealbook.core.api.RenameMember
import app.mealbook.core.model.Role
import app.mealbook.core.rules.Action
import app.mealbook.core.rules.Cutoff
import app.mealbook.core.rules.can
import app.mealbook.data.MemberRow
import app.mealbook.data.Members
import app.mealbook.data.Messes
import app.mealbook.data.rememberQuery
import app.mealbook.sync.ApiResult
import app.mealbook.ui.AppText
import app.mealbook.ui.Avatar
import app.mealbook.ui.Card
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.HeroCard
import app.mealbook.ui.Icon
import app.mealbook.ui.IconButton
import app.mealbook.ui.KeyValueRow
import app.mealbook.ui.NoteLine
import app.mealbook.ui.PillButton
import app.mealbook.ui.PillTone
import app.mealbook.ui.ScreenScaffold
import app.mealbook.ui.SnackbarBus
import app.mealbook.ui.Stepper
import app.mealbook.ui.TextButton
import app.mealbook.ui.TextInput
import app.mealbook.ui.dayLabel
import app.mealbook.ui.failureText
import app.mealbook.ui.num
import app.mealbook.ui.rememberApp
import app.mealbook.ui.roleName
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import kotlinx.coroutines.launch

/** Everyone in the mess, with their role. Managers add people without the app and invite. */
@Composable
fun MembersScreen(messId: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val today = Cutoff.dhakaDay(app.engine.now())
    val view = rememberQuery(app.db, messId) { app.db.read { Messes.view(it, messId) } } ?: return
    val pending = rememberQuery(app.db, messId) { app.outbox.pendingEntities(messId) }
    val all = rememberQuery(app.db, messId, pending) { app.db.read { Members.list(it, messId, pending) } }
    val (current, left) = all.partition { it.leftDay == null || it.leftDay >= today }
    var adding by rememberSaveable { mutableStateOf(false) }
    val newName = rememberTextFieldState()
    val manager = view.role.can(Action.ADD_MEMBER_WITHOUT_APP)

    ScreenScaffold(stringResource(R.string.members_count, num(current.size)), onBack, trailing = {
        if (manager) IconButton(AppIcons.Plus, stringResource(R.string.add_without_app), { adding = true })
    }) {
        if (adding) {
            Card {
                AppText(stringResource(R.string.add_without_app), variant = TypeVariant.CardTitle)
                AppText(stringResource(R.string.add_without_app_note), variant = TypeVariant.Secondary, color = t.c.muted)
                TextInput(stringResource(R.string.their_name), newName, capitalize = true)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    PillButton(stringResource(R.string.add), {
                        app.outbox.send(messId, AddMemberWithoutApp(Ids.newId(), newName.text.toString().trim()))
                        newName.edit { replace(0, length, "") }
                        adding = false
                    }, Modifier.weight(1f), icon = AppIcons.Check, enabled = newName.text.isNotBlank())
                    PillButton(stringResource(R.string.cancel), { adding = false }, Modifier.weight(1f), tone = PillTone.Outline)
                }
            }
        }
        if (view.role.can(Action.INVITE)) {
            PillButton(stringResource(R.string.invite_someone), { onOpen("invite") }, Modifier.fillMaxWidth(), icon = AppIcons.Users)
        }
        Card {
            current.forEach { m -> MemberLine(m, isMe = m.id == view.memberId, today) { onOpen("member?id=${m.id}") } }
        }
        if (left.isNotEmpty()) {
            AppText(stringResource(R.string.members_left), variant = TypeVariant.CardTitle, color = t.c.muted)
            Card { left.forEach { m -> MemberLine(m, isMe = false, today) { onOpen("member?id=${m.id}") } } }
        }
    }
}

@Composable
private fun MemberLine(m: MemberRow, isMe: Boolean, today: Int, onClick: () -> Unit) {
    val t = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(Radius.tile))
            .clickable(role = SemanticsRole.Button, onClick = onClick)
            .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Avatar(m.name, dim = m.leftDay != null && m.leftDay < today)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AppText(m.name, variant = TypeVariant.CardTitle, maxLines = 1)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (m.role != Role.MEMBER) Chip(roleName(m.role), ChipLook.Filled)
                if (isMe) Chip(stringResource(R.string.you), ChipLook.Mint)
                if (!m.hasApp) Chip(stringResource(R.string.no_app), ChipLook.Mint)
                if (m.pending) Chip(stringResource(R.string.not_sent_yet), ChipLook.Gold)
                if (m.leftDay != null) Chip(stringResource(if (m.leftDay < today) R.string.left_on else R.string.leaves_on, dayLabel(m.leftDay)), ChipLook.Mint)
                if (m.joinedDay > today) Chip(stringResource(R.string.joins_on, dayLabel(m.joinedDay)), ChipLook.Mint)
            }
        }
        Icon(AppIcons.Forward, 18.dp, t.c.muted)
    }
}

/** One member: details, and what my role lets me do with them. */
@Composable
fun MemberScreen(messId: String, memberId: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val scope = rememberCoroutineScope()
    val today = Cutoff.dhakaDay(app.engine.now())
    val view = rememberQuery(app.db, messId) { app.db.read { Messes.view(it, messId) } } ?: return
    val pending = rememberQuery(app.db, messId) { app.outbox.pendingEntities(messId) }
    val m = rememberQuery(app.db, messId, memberId, pending) { app.db.read { Members.get(it, messId, memberId, pending) } }
    if (m == null) {
        ScreenScaffold(stringResource(R.string.member), onBack) { AppText(stringResource(R.string.member_gone), color = t.c.muted) }
        return
    }
    val isMe = m.id == view.memberId
    val current = m.leftDay == null || m.leftDay >= today
    val rename = rememberTextFieldState(m.name)
    var working by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ApiResult<*>?>(null) }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) } // "owner" | "remove" | "leave"
    var lastDay by rememberSaveable { mutableIntStateOf(today) }
    val doneText = stringResource(R.string.done)

    fun online(action: suspend () -> ApiResult<*>, after: () -> Unit = {}) {
        working = true
        failure = null
        scope.launch {
            val r = action()
            working = false
            confirm = null
            if (r is ApiResult.Ok) {
                SnackbarBus.show(doneText)
                after()
            } else {
                failure = r
            }
        }
    }

    ScreenScaffold(m.name, onBack) {
        HeroCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Avatar(m.name)
                Column(Modifier.weight(1f)) {
                    AppText(m.name, variant = TypeVariant.Title, color = t.c.primaryDark)
                    AppText(roleName(m.role) + if (isMe) " · " + stringResource(R.string.you) else "", color = t.c.primaryDark)
                }
            }
        }
        Card {
            KeyValueRow(stringResource(R.string.joined), dayLabel(m.joinedDay, withYear = true))
            m.leftDay?.let { KeyValueRow(stringResource(R.string.last_day), dayLabel(it, withYear = true)) }
            KeyValueRow(stringResource(R.string.uses_app), stringResource(if (m.hasApp) R.string.yes else R.string.no))
            if (m.pending) NoteLine(AppIcons.Cloud, stringResource(R.string.member_pending))
        }
        failure?.let { Card { AppText(failureText(it), color = t.c.negative) } }

        if (current && view.role.can(Action.RENAME_MEMBER)) {
            Card {
                TextInput(stringResource(R.string.name), rename, capitalize = true)
                PillButton(stringResource(R.string.save_name), {
                    app.outbox.send(messId, RenameMember(m.id, rename.text.toString().trim()))
                    SnackbarBus.show(doneText)
                }, Modifier.fillMaxWidth(), tone = PillTone.Outline, enabled = rename.text.isNotBlank() && rename.text.toString().trim() != m.name)
            }
        }
        if (current && !m.hasApp && view.role.can(Action.INVITE)) {
            Card {
                AppText(stringResource(R.string.claim_title, m.name), variant = TypeVariant.CardTitle)
                AppText(stringResource(R.string.claim_note, m.name), variant = TypeVariant.Secondary, color = t.c.muted)
                PillButton(stringResource(R.string.claim_button), { onOpen("invite?claim=${m.id}") }, Modifier.fillMaxWidth(), icon = AppIcons.Users, tone = PillTone.Outline)
            }
        }
        if (current && !isMe && view.role == Role.OWNER && m.role != Role.OWNER) {
            Card {
                AppText(stringResource(R.string.owner_actions), variant = TypeVariant.CardTitle)
                if (m.hasApp) {
                    val to = if (m.role == Role.MANAGER) Role.MEMBER else Role.MANAGER
                    PillButton(
                        stringResource(if (to == Role.MANAGER) R.string.make_manager else R.string.make_member),
                        { online({ app.account.setRole(messId, m.id, to) }) },
                        Modifier.fillMaxWidth(), tone = PillTone.Outline, enabled = !working,
                    )
                    if (confirm == "owner") {
                        AppText(stringResource(R.string.owner_confirm, m.name), color = t.c.negative)
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            PillButton(stringResource(R.string.hand_over), { online({ app.account.transferOwnership(messId, m.id) }) }, Modifier.weight(1f), enabled = !working)
                            PillButton(stringResource(R.string.cancel), { confirm = null }, Modifier.weight(1f), tone = PillTone.Outline)
                        }
                    } else {
                        TextButton(stringResource(R.string.hand_over_owner), { confirm = "owner" })
                    }
                } else {
                    AppText(stringResource(R.string.roles_need_app), variant = TypeVariant.Secondary, color = t.c.muted)
                }
                if (confirm == "remove") {
                    Stepper(
                        stringResource(R.string.last_day_label), dayLabel(lastDay, withYear = true),
                        onMinus = if (lastDay > maxOf(m.joinedDay - 1, today - 62)) ({ lastDay-- }) else null,
                        onPlus = if (lastDay < today + 62) ({ lastDay++ }) else null,
                        minusLabel = stringResource(R.string.day_before), plusLabel = stringResource(R.string.day_after),
                    )
                    AppText(stringResource(R.string.remove_note, m.name), variant = TypeVariant.Secondary, color = t.c.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        PillButton(stringResource(R.string.remove), { online({ app.account.removeMember(messId, m.id, lastDay) }) }, Modifier.weight(1f), enabled = !working)
                        PillButton(stringResource(R.string.cancel), { confirm = null }, Modifier.weight(1f), tone = PillTone.Outline)
                    }
                } else {
                    TextButton(stringResource(R.string.remove_from_mess), { confirm = "remove" }, danger = true)
                }
            }
        }
        if (isMe && current && view.role != Role.OWNER) {
            if (confirm == "leave") {
                Card {
                    AppText(stringResource(R.string.leave_confirm, view.name), color = t.c.negative)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        PillButton(stringResource(R.string.leave), { online({ app.account.leave(messId) }) }, Modifier.weight(1f), enabled = !working)
                        PillButton(stringResource(R.string.cancel), { confirm = null }, Modifier.weight(1f), tone = PillTone.Outline)
                    }
                }
            } else {
                TextButton(stringResource(R.string.leave_mess), { confirm = "leave" }, danger = true)
            }
        }
        if (isMe && view.role == Role.OWNER) NoteLine(AppIcons.User, stringResource(R.string.owner_cannot_leave))
    }
}

/**
 * A new invite code, to share. A claim code ([claimMemberId]) lets one person take over a member
 * who was added without the app, with their meals and money so far.
 */
@Composable
fun InviteScreen(messId: String, claimMemberId: String?, onBack: () -> Unit) {
    val app = rememberApp()
    val t = LocalTheme.current
    val context = LocalContext.current
    val view = rememberQuery(app.db, messId) { app.db.read { Messes.view(it, messId) } } ?: return
    val claim = claimMemberId?.let { id -> rememberQuery(app.db, id) { app.db.read { Members.get(it, messId, id) } } }
    var result by remember { mutableStateOf<ApiResult<Invite>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        result = null
        result = app.account.invite(messId, claimMemberId)
    }
    val copied = stringResource(R.string.copied)

    ScreenScaffold(stringResource(if (claimMemberId != null) R.string.claim_title_short else R.string.invite_title), onBack) {
        when (val r = result) {
            null -> Card { AppText(stringResource(R.string.invite_making), color = t.c.muted) }
            is ApiResult.Ok -> {
                val code = InviteCodes.display(r.value.code)
                val until = dayLabel(Cutoff.dhakaDay(r.value.expiresAt))
                val message = if (claim != null) stringResource(R.string.share_claim_text, view.name, claim.name, code, until)
                else stringResource(R.string.share_text, view.name, code, until)
                HeroCard {
                    AppText(stringResource(R.string.invite_code), color = t.c.primaryDark)
                    AppText(code, Modifier.fillMaxWidth(), TypeVariant.Hero, t.c.primaryDark, align = TextAlign.Center)
                    AppText(
                        stringResource(R.string.invite_until, until) + " · " +
                            if (claim != null) stringResource(R.string.invite_one_use) else stringResource(R.string.invite_uses, num(r.value.usesLeft)),
                        color = t.c.primaryDark, variant = TypeVariant.Secondary,
                    )
                }
                if (claim != null) Card { AppText(stringResource(R.string.claim_note, claim.name), color = t.c.muted) }
                PillButton(stringResource(R.string.share), {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
                    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }, Modifier.fillMaxWidth(), icon = AppIcons.Forward)
                PillButton(stringResource(R.string.copy), {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("MealBook", message))
                    SnackbarBus.show(copied)
                }, Modifier.fillMaxWidth(), tone = PillTone.Outline)
                Card {
                    AppText(stringResource(R.string.share_preview), variant = TypeVariant.Label, color = t.c.muted)
                    AppText(message, variant = TypeVariant.Secondary)
                }
                NoteLine(AppIcons.Lock, stringResource(R.string.invite_safety))
            }
            else -> {
                Card { AppText(failureText(r), color = t.c.negative) }
                PillButton(stringResource(R.string.try_again), { attempt++ }, Modifier.fillMaxWidth(), tone = PillTone.Outline)
            }
        }
    }
}
