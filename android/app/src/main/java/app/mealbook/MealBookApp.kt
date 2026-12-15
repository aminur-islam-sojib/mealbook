package app.mealbook

import android.app.Application
import app.mealbook.data.Settings

/** Holds what the whole app shares. The local database joins in Phase 1. */
class MealBookApp : Application() {
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this, getString(R.string.default_server_url))
    }
}
