package app.mealbook.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.R
import app.mealbook.data.Messes
import app.mealbook.data.rememberQuery
import app.mealbook.sync.SyncNotice
import app.mealbook.ui.screens.CreateMessScreen
import app.mealbook.ui.screens.HomeScreen
import app.mealbook.ui.screens.InviteScreen
import app.mealbook.ui.screens.JoinScreen
import app.mealbook.ui.screens.MemberScreen
import app.mealbook.ui.screens.MembersScreen
import app.mealbook.ui.screens.MenuScreen
import app.mealbook.ui.screens.SettingsScreen
import app.mealbook.ui.screens.SignInScreen
import app.mealbook.ui.screens.StartScreen
import app.mealbook.ui.theme.LocalTheme
import java.net.URLDecoder
import java.net.URLEncoder

/** A screen and its arguments, written as "name?key=value&…" so the back stack can be saved as strings. */
data class Route(val name: String, val args: Map<String, String> = emptyMap()) {
    fun encode(): String = if (args.isEmpty()) name
    else name + "?" + args.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    companion object {
        fun decode(s: String): Route {
            val name = s.substringBefore('?')
            val query = s.substringAfter('?', "")
            val args = if (query.isEmpty()) emptyMap() else query.split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            return Route(name, args)
        }
    }
}

/**
 * Which screens show depends on where the person is: not signed in → sign-in; signed in but in
 * no mess → start (create or join); otherwise Home, with a back stack on top as in DayBook.
 * The stack starts again when that changes (signing out, leaving the last mess, switching mess).
 */
@Composable
fun AppNavigation() {
    val app = rememberApp()
    val t = LocalTheme.current
    val context = LocalContext.current
    val signedIn by app.session.state.collectAsStateWithLifecycle()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val current = rememberQuery(app.db, settings.currentMessId) { app.db.read { Messes.current(it, settings.currentMessId) } }
    val root = when {
        signedIn == null -> "signin"
        current == null -> "start"
        else -> "home"
    }
    var stack by rememberSaveable(root, current?.id) { mutableStateOf(listOf(root)) }
    fun push(route: String) { stack = stack + route }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun toRoot() { stack = listOf(root) }
    BackHandler(enabled = stack.size > 1) { pop() }

    LaunchedEffect(Unit) {
        app.engine.notices.collect { SnackbarBus.show(noticeText(context, it)) }
    }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        AnimatedContent(
            targetState = stack,
            transitionSpec = {
                when {
                    targetState.first() != initialState.first() -> fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                    targetState.size >= initialState.size ->
                        slideInHorizontally(tween(250)) { it } togetherWith slideOutHorizontally(tween(250)) { -it / 4 }
                    else -> slideInHorizontally(tween(250)) { -it / 4 } togetherWith slideOutHorizontally(tween(250)) { it }
                }
            },
            contentKey = { it.size.toString() + it.first() + it.last() },
            label = "screens",
        ) { s ->
            val route = Route.decode(s.last())
            val messId = current?.id
            when (route.name) {
                "signin" -> SignInScreen()
                "start" -> StartScreen(onCreate = { push("create") }, onJoin = { push("join") }, onMenu = { push("menu") })
                "create" -> CreateMessScreen(onBack = ::pop, onDone = ::toRoot)
                "join" -> JoinScreen(onBack = ::pop, onDone = ::toRoot)
                "menu" -> MenuScreen(messId, onBack = ::pop, onOpen = ::push)
                "settings" -> SettingsScreen(onBack = ::pop)
                "home" -> if (messId != null) HomeScreen(messId, onOpen = ::push)
                "members" -> if (messId != null) MembersScreen(messId, onBack = ::pop, onOpen = ::push)
                "member" -> if (messId != null) MemberScreen(messId, route.args["id"].orEmpty(), onBack = ::pop, onOpen = ::push)
                "invite" -> if (messId != null) InviteScreen(messId, route.args["claim"], onBack = ::pop)
            }
        }
        SnackbarHost()
    }
}

/** A sync notice in the phone's language. */
private fun noticeText(context: Context, n: SyncNotice): String = when (n) {
    is SyncNotice.Refused -> context.getString(R.string.change_refused, context.getString(errorRes(n.error)))
    is SyncNotice.LeftMess -> context.getString(R.string.no_longer_in_mess, n.messName)
}
