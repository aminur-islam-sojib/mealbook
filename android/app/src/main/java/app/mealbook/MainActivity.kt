package app.mealbook

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.mealbook.ui.AppNavigation
import app.mealbook.ui.theme.MealBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MealBookApp
        setContent {
            val settings by app.settings.values.collectAsStateWithLifecycle()
            val dark = settings.themeMode == "dark" || (settings.themeMode == "system" && isSystemInDarkTheme())
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            MealBookTheme(settings.themeMode, settings.textScale.toFloat()) {
                AppNavigation()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as MealBookApp).setForeground(true)
    }

    override fun onStop() {
        super.onStop()
        (application as MealBookApp).setForeground(false)
    }
}
