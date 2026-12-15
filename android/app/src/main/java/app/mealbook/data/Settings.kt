package app.mealbook.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small settings, read at startup so there is no wrong-theme flash. Real data lives in SQLite. */
data class SettingsValues(
    /** "system" | "light" | "dark" */
    val themeMode: String = "system",
    /** Multiplies every font size: 0.9 / 1 / 1.15 / 1.3 */
    val textScale: Double = 1.0,
    /** Phase 0 spike S2: where the phone looks for the server. */
    val serverUrl: String = "",
)

class Settings(context: Context, private val defaultServerUrl: String) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _values = MutableStateFlow(load())
    val values: StateFlow<SettingsValues> = _values.asStateFlow()

    private fun load() = SettingsValues(
        themeMode = prefs.getString("themeMode", null)?.takeIf { it in THEME_MODES } ?: "system",
        textScale = prefs.getFloat("textScale", 1f).toDouble().let { s -> TEXT_SCALES.minBy { Math.abs(it - s) } },
        serverUrl = prefs.getString("serverUrl", null) ?: defaultServerUrl,
    )

    fun update(change: (SettingsValues) -> SettingsValues) {
        val v = change(_values.value)
        prefs.edit {
            putString("themeMode", v.themeMode)
            putFloat("textScale", v.textScale.toFloat())
            putString("serverUrl", v.serverUrl)
        }
        _values.value = v
    }

    companion object {
        val THEME_MODES = listOf("system", "light", "dark")
        val TEXT_SCALES = listOf(0.9, 1.0, 1.15, 1.3)
    }
}
