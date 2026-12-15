package app.mealbook.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.mealbook.core.api.ColumnType
import app.mealbook.core.api.SyncTable
import app.mealbook.core.api.SyncTables
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The phone's copy of my messes (ARCHITECTURE section 6), in Android's own SQLite, plus the
 * outbox of changes not sent yet. The copied tables are made from [SyncTables], column by
 * column, so they match the server's sync rows exactly.
 *
 * Screens read with [rememberQuery]; every write goes through [write], which raises [changes]
 * so the screens read again.
 */
class MealDb(context: Context, name: String? = "mealbook.db") : SQLiteOpenHelper(context, name, null, VERSION) {
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        for (t in SyncTables.all) {
            val cols = t.columns.joinToString(", ") { c ->
                val type = if (c.type == ColumnType.INTEGER || c.type == ColumnType.BOOLEAN) "INTEGER" else "TEXT"
                if (c.field == "id") "id TEXT PRIMARY KEY" else "${c.sql} $type"
            }
            val unique = t.unique.joinToString("") { ", UNIQUE (${it.joinToString(", ")})" }
            db.execSQL("CREATE TABLE ${t.sql} ($cols$unique)")
            if (t.messColumn != "id") db.execSQL("CREATE INDEX ${t.sql}_mess ON ${t.sql} (${t.messColumn})")
            t.indexes.forEachIndexed { i, cols2 -> db.execSQL("CREATE INDEX ${t.sql}_i$i ON ${t.sql} (${cols2.joinToString(", ")})") }
        }
        // Changes made on this phone that the server hasn't answered yet, oldest first.
        db.execSQL(
            """CREATE TABLE outbox (
                seq INTEGER PRIMARY KEY AUTOINCREMENT,
                op_id TEXT NOT NULL UNIQUE,
                mess_id TEXT NOT NULL,
                type TEXT NOT NULL,
                payload TEXT NOT NULL,
                entity_id TEXT,
                created_at INTEGER NOT NULL)""",
        )
        db.execSQL("CREATE INDEX outbox_mess ON outbox (mess_id, seq)")
        // How far each mess is synced: the `since` to send next.
        db.execSQL("CREATE TABLE sync_state (mess_id TEXT PRIMARY KEY, since INTEGER NOT NULL, synced_at INTEGER)")
        // My memberships, from GET /v1/me.
        db.execSQL("CREATE TABLE my_messes (id TEXT PRIMARY KEY, name TEXT NOT NULL, member_id TEXT NOT NULL, role TEXT NOT NULL, sort INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first. Later versions add their steps here (never drop the outbox).
    }

    /** Runs [block] in one transaction, then tells the screens to read again. */
    fun <T> write(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        val result = try {
            block(db).also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        _changes.update { it + 1 }
        return result
    }

    fun <T> read(block: (SQLiteDatabase) -> T): T = block(readableDatabase)

    /** Deletes everything (signing out, or another account signing in). */
    fun wipe() = write { db ->
        for (t in SyncTables.all) db.delete(t.sql, null, null)
        for (t in listOf("outbox", "sync_state", "my_messes")) db.delete(t, null, null)
    }

    companion object {
        const val VERSION = 1

        /**
         * Writes one sync row: inserts or replaces it, or deletes it when the server deleted it.
         * A row older than the copy already here is skipped: two pulls can overlap (the long
         * poll and "Sync now"), so an older page can arrive after a newer one.
         */
        fun applyRow(db: SQLiteDatabase, table: SyncTable, row: JsonObject) {
            val id = (row["id"] as? JsonPrimitive)?.content ?: return
            val version = (row["version"] as? JsonPrimitive)?.longOrNull ?: 0L
            val have = db.longValue("SELECT version FROM ${table.sql} WHERE id = ?", id)
            if (have != null && have > version) return
            if ((row["deleted"] as? JsonPrimitive)?.booleanOrNull == true) {
                db.delete(table.sql, "id = ?", arrayOf(id))
                return
            }
            val values = ContentValues(table.columns.size)
            for (c in table.columns) {
                val v = row[c.field]
                when {
                    v == null || v is JsonNull -> values.putNull(c.sql)
                    c.type == ColumnType.INTEGER -> values.put(c.sql, (v as JsonPrimitive).longOrNull)
                    c.type == ColumnType.BOOLEAN -> values.put(c.sql, if ((v as JsonPrimitive).booleanOrNull == true) 1 else 0)
                    c.type == ColumnType.JSON -> values.put(c.sql, v.toString())
                    else -> values.put(c.sql, (v as JsonPrimitive).content)
                }
            }
            // REPLACE also drops a row that clashes on a unique key (say, a meal this phone made
            // for the same member, day and meal type): the server's row wins.
            db.insertWithOnConflict(table.sql, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }

        /** Deletes every copied row of one mess (before a full re-sync, or when I'm no longer in it). */
        fun deleteMess(db: SQLiteDatabase, messId: String) {
            for (t in SyncTables.all) db.delete(t.sql, "${t.messColumn} = ?", arrayOf(messId))
            db.delete("sync_state", "mess_id = ?", arrayOf(messId))
        }
    }
}

// Small cursor helpers, as in DayBook.
fun Cursor.str(col: String): String = getString(getColumnIndexOrThrow(col))
fun Cursor.strOrNull(col: String): String? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getString(it) }
fun Cursor.int(col: String): Int = getInt(getColumnIndexOrThrow(col))
fun Cursor.intOrNull(col: String): Int? = getColumnIndexOrThrow(col).let { if (isNull(it)) null else getInt(it) }
fun Cursor.long(col: String): Long = getLong(getColumnIndexOrThrow(col))
fun Cursor.bool(col: String): Boolean = getInt(getColumnIndexOrThrow(col)) != 0

inline fun <T> SQLiteDatabase.query(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
    rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

fun SQLiteDatabase.longValue(sql: String, vararg args: String): Long? =
    rawQuery(sql, args).use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
