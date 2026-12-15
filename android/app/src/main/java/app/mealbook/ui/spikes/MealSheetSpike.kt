package app.mealbook.ui.spikes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mealbook.R
import app.mealbook.ui.AppText
import app.mealbook.ui.Chip
import app.mealbook.ui.ChipLook
import app.mealbook.ui.ScreenHeader
import app.mealbook.ui.digits
import app.mealbook.ui.num
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import kotlin.random.Random

private const val MEMBERS = 30
private const val DAYS = 31
private val NameWidth = 92.dp
private val CellSize = 40.dp

/**
 * Spike S3: the manager's month sheet at its biggest, 30 members × 31 days, on the test phone.
 * The names stay put; the day columns of every row scroll together. The chip at the top
 * counts frames while you scroll: on a 60 Hz screen we want close to 60 fps and few slow frames.
 */
@Composable
fun MealSheetSpike(onBack: () -> Unit) {
    val t = LocalTheme.current
    // Made-up meals: mostly 2 a day, some days off.
    val meals = remember {
        val r = Random(30)
        mutableStateListOf<Int>().apply { repeat(MEMBERS * DAYS) { add(if (r.nextInt(10) == 0) 0 else if (r.nextInt(4) == 0) 1 else 2) } }
    }
    val hScroll = rememberScrollState()
    var fps by remember { mutableIntStateOf(0) }
    var slow by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val scrolling = listState.isScrollInProgress || hScroll.isScrollInProgress

    // Count frames only while a scroll is moving (no extra frames when the sheet is still):
    // every half second show the frame rate, and keep a running count of slow frames
    // (over 25 ms, about one and a half frames at 60 Hz).
    LaunchedEffect(scrolling) {
        if (!scrolling) return@LaunchedEffect
        var last = 0L
        var windowStart = 0L
        var frames = 0
        while (true) {
            withFrameNanos { now ->
                if (last != 0L && now - last > 25_000_000L) slow++
                if (windowStart == 0L) windowStart = now
                frames++
                if (now - windowStart >= 500_000_000L) {
                    fps = (frames * 1_000_000_000L / (now - windowStart)).toInt()
                    frames = 0
                    windowStart = now
                }
                last = now
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.sheet_title), onBack, stringResource(R.string.back)) {
            Chip(if (fps == 0) stringResource(R.string.sheet_fps_idle) else stringResource(R.string.sheet_fps, num(fps), num(slow)), ChipLook.Filled)
        }
        AppText(
            stringResource(R.string.sheet_hint),
            Modifier.padding(horizontal = Space.screen, vertical = Space.xs),
            TypeVariant.Secondary,
            t.c.muted,
        )
        Header(hScroll)
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), state = listState) {
            items((1..MEMBERS).toList(), key = { it }) { member ->
                MemberRow(member, meals, hScroll)
            }
        }
    }
}

@Composable
private fun Header(hScroll: ScrollState) {
    val t = LocalTheme.current
    Row(Modifier.fillMaxWidth().background(t.c.bg).padding(vertical = Space.xs).clearAndSetSemantics {}) {
        Box(Modifier.width(NameWidth))
        Row(Modifier.horizontalScroll(hScroll)) {
            for (day in 1..DAYS) {
                Box(Modifier.size(CellSize, 24.dp), contentAlignment = Alignment.Center) {
                    AppText(num(day), variant = TypeVariant.Label, color = t.c.muted)
                }
            }
            Box(Modifier.size(56.dp, 24.dp), contentAlignment = Alignment.Center) {
                AppText(stringResource(R.string.sheet_total), variant = TypeVariant.Label, color = t.c.muted)
            }
        }
    }
}

@Composable
private fun MemberRow(member: Int, meals: SnapshotStateList<Int>, hScroll: ScrollState) {
    val t = LocalTheme.current
    val name = stringResource(R.string.sheet_member, digits(member.toString()))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AppText(name, Modifier.width(NameWidth).padding(start = Space.screen), TypeVariant.Secondary, maxLines = 1)
        Row(Modifier.horizontalScroll(hScroll), verticalAlignment = Alignment.CenterVertically) {
            var total = 0
            for (day in 1..DAYS) {
                val i = (member - 1) * DAYS + (day - 1)
                val qty = meals[i]
                total += qty
                MealCell(qty, stringResource(R.string.sheet_cell, name, digits(day.toString()), digits(qty.toString()))) {
                    meals[i] = (qty + 1) % 3
                }
            }
            Box(Modifier.size(56.dp, CellSize), contentAlignment = Alignment.Center) {
                AppText(num(total), variant = TypeVariant.Body, bold = true, color = t.c.primaryDark)
            }
        }
    }
}

@Composable
private fun MealCell(qty: Int, description: String, onTap: () -> Unit) {
    val t = LocalTheme.current
    val shape = RoundedCornerShape(10.dp)
    val bg = when (qty) {
        0 -> t.c.card
        1 -> t.c.mintPale
        else -> t.c.mintLight
    }
    Box(
        Modifier
            .size(CellSize)
            .padding(3.dp)
            .background(bg, shape)
            .border(1.dp, if (qty == 0) t.c.off else bg, shape)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (qty > 0) AppText(digits(qty.toString()), variant = TypeVariant.Secondary, color = t.c.primaryDark, bold = qty == 2)
    }
}
