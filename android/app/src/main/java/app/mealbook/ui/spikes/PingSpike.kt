package app.mealbook.ui.spikes

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.mealbook.MealBookApp
import app.mealbook.R
import app.mealbook.core.rules.Cutoff
import app.mealbook.ui.AppText
import app.mealbook.ui.Card
import app.mealbook.ui.PillButton
import app.mealbook.ui.ScreenHeader
import app.mealbook.ui.digits
import app.mealbook.ui.num
import app.mealbook.ui.theme.AppIcons
import app.mealbook.ui.theme.LocalTheme
import app.mealbook.ui.theme.Radius
import app.mealbook.ui.theme.Space
import app.mealbook.ui.theme.TypeVariant
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private sealed interface Try {
    data class Ok(val millis: Long, val serverDay: Int) : Try
    data class Failed(val reason: String) : Try
}

/** One GET /health, timed. Runs on the IO thread. */
private suspend fun ping(base: String): Try = withContext(Dispatchers.IO) {
    val started = System.nanoTime()
    try {
        val conn = URL(base.trimEnd('/') + "/health").openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        try {
            if (conn.responseCode != 200) return@withContext Try.Failed("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = Json.parseToJsonElement(body).jsonObject
            Try.Ok((System.nanoTime() - started) / 1_000_000, json["dhakaToday"]!!.jsonPrimitive.int)
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Try.Failed(e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
    }
}

/** Spike S2: how long a round trip to the server takes from the test phone. */
@Composable
fun PingSpike(onBack: () -> Unit) {
    val t = LocalTheme.current
    val app = LocalContext.current.applicationContext as MealBookApp
    val scope = rememberCoroutineScope()
    val urlState = rememberTextFieldState(app.settings.values.value.serverUrl)
    val url = urlState.text.toString()
    var working by remember { mutableStateOf(false) }
    val tries = remember { mutableStateListOf<Try>() }
    val urlLabel = stringResource(R.string.server_url)

    fun run() {
        app.settings.update { it.copy(serverUrl = url.trim()) }
        tries.clear()
        working = true
        scope.launch {
            repeat(5) { tries += ping(url.trim()) }
            working = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.ping_title), onBack, stringResource(R.string.back))
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.screen)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card {
                AppText(urlLabel, variant = TypeVariant.Label, color = t.c.muted)
                BasicTextField(
                    state = urlState,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = t.type(TypeVariant.Body),
                    cursorBrush = SolidColor(t.c.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .border(1.5.dp, t.c.line, RoundedCornerShape(Radius.cell))
                        .padding(horizontal = Space.md, vertical = 14.dp)
                        .semantics { contentDescription = urlLabel },
                )
                AppText(stringResource(R.string.ping_help), variant = TypeVariant.Secondary, color = t.c.muted)
            }
            PillButton(
                label = stringResource(if (working) R.string.ping_working else R.string.ping_button),
                onClick = ::run,
                modifier = Modifier.fillMaxWidth(),
                icon = AppIcons.Signal,
                enabled = !working && url.isNotBlank(),
            )
            if (tries.isNotEmpty()) {
                Card {
                    tries.forEachIndexed { i, r ->
                        when (r) {
                            is Try.Ok -> AppText(stringResource(R.string.ping_try, num(i + 1), num(r.millis)))
                            is Try.Failed -> AppText(stringResource(R.string.ping_failed, num(i + 1), r.reason), color = t.c.negative)
                        }
                    }
                    val ok = tries.filterIsInstance<Try.Ok>()
                    if (!working && ok.isNotEmpty()) {
                        val median = ok.map { it.millis }.sorted()[ok.size / 2]
                        AppText(
                            stringResource(R.string.ping_median, num(median)),
                            variant = TypeVariant.CardTitle,
                            color = if (median < 2_000) t.c.primary else t.c.negative,
                        )
                        AppText(stringResource(R.string.ping_target), variant = TypeVariant.Secondary, color = t.c.muted)
                        val phoneDay = Cutoff.dhakaDay(System.currentTimeMillis())
                        val serverDay = ok.last().serverDay
                        AppText(
                            if (serverDay == phoneDay) stringResource(R.string.ping_day_match)
                            else stringResource(R.string.ping_day_mismatch, digits(serverDay.toString()), digits(phoneDay.toString())),
                            variant = TypeVariant.Secondary,
                            color = if (serverDay == phoneDay) t.c.primary else t.c.negative,
                        )
                    }
                }
            }
        }
    }
}
