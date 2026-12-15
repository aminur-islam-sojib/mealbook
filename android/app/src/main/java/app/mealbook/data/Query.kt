package app.mealbook.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

/**
 * Reads from SQLite and reads again whenever the database changes (a local write or a sync),
 * as DayBook's rememberQuery. The queries are small and run on the main thread, which is fast
 * enough at this size (ARCHITECTURE section 12).
 */
@Composable
fun <T> rememberQuery(db: MealDb, vararg keys: Any?, query: () -> T): T {
    val changes by db.changes.collectAsState()
    return remember(changes, *keys) { query() }
}
