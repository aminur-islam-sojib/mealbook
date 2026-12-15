package app.mealbook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.mealbook.ui.check.CheckScreen
import app.mealbook.ui.check.GalleryScreen
import app.mealbook.ui.spikes.MealSheetSpike
import app.mealbook.ui.spikes.PingSpike
import app.mealbook.ui.spikes.SignInSpike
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
 * The screens as a simple back stack, as in DayBook. The Phase 0 check screen is always at
 * the bottom; Back pops one screen. New screens slide in from the right.
 */
@Composable
fun AppNavigation() {
    val t = LocalTheme.current
    var stack by rememberSaveable { mutableStateOf(listOf("check")) }
    fun push(name: String) { stack = stack + Route(name).encode() }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        AnimatedContent(
            targetState = stack,
            transitionSpec = {
                if (targetState.size >= initialState.size) {
                    slideInHorizontally(tween(250)) { it } togetherWith slideOutHorizontally(tween(250)) { -it / 4 }
                } else {
                    slideInHorizontally(tween(250)) { -it / 4 } togetherWith slideOutHorizontally(tween(250)) { it }
                }
            },
            contentKey = { it.size.toString() + it.last() },
            label = "screens",
        ) { s ->
            when (Route.decode(s.last()).name) {
                "signin" -> SignInSpike(onBack = ::pop)
                "ping" -> PingSpike(onBack = ::pop)
                "sheet" -> MealSheetSpike(onBack = ::pop)
                "gallery" -> GalleryScreen(onBack = ::pop)
                else -> CheckScreen(onOpen = ::push)
            }
        }
        SnackbarHost()
    }
}
