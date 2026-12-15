package app.mealbook.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.mealbook.core.api.ApiJson
import app.mealbook.core.api.ColumnType
import app.mealbook.core.api.SyncPage
import app.mealbook.core.api.SyncTables
import java.io.File
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The phone's tables against the server's recorded sync pages (shared/api/examples). */
@RunWith(RobolectricTestRunner::class)
class MealDbTest {
    private val db = MealDb(ApplicationProvider.getApplicationContext<Context>(), null)

    @After fun close() = db.close()

    private val pages: List<SyncPage> = File(System.getProperty("apiExamples")!!)
        .listFiles { f -> f.name.startsWith("sync") }!!
        .map { ApiJson.parseToJsonElement(it.readText()).jsonObject }
        .sortedBy { it["request"]!!.jsonObject["path"]!!.jsonPrimitive.content.substringAfter("since=").takeWhile(Char::isDigit).toLong() }
        .map { ApiJson.decodeFromJsonElement(SyncPage.serializer(), it["response"]!!.jsonObject["body"]!!) }

    @Test fun everyColumnOfEverySyncedRowIsStoredAndReadBack() {
        // What the phone should hold: the newest copy of each row, minus deleted ones.
        val expected = mutableMapOf<String, MutableMap<String, JsonObject>>()
        for (p in pages) for ((key, rows) in p.changes) for (row in rows) {
            val id = row["id"]!!.jsonPrimitive.content
            val byId = expected.getOrPut(key) { mutableMapOf() }
            if ((row["deleted"] as? JsonPrimitive)?.booleanOrNull == true) byId.remove(id) else byId[id] = row
        }
        for (p in pages) db.write { tx ->
            for ((key, rows) in p.changes) rows.forEach { MealDb.applyRow(tx, SyncTables.byKey.getValue(key), it) }
        }
        assertTrue("the examples cover at least 10 tables", expected.size >= 10)

        for (t in SyncTables.all) {
            val want = expected[t.key].orEmpty()
            val have = db.read { tx ->
                tx.query("SELECT * FROM ${t.sql}") { c ->
                    val values = t.columns.associate { col ->
                        val i = c.getColumnIndexOrThrow(col.sql)
                        col.field to when {
                            c.isNull(i) -> JsonNull
                            col.type == ColumnType.INTEGER -> JsonPrimitive(c.getLong(i))
                            col.type == ColumnType.BOOLEAN -> JsonPrimitive(c.getInt(i) != 0)
                            col.type == ColumnType.JSON -> ApiJson.parseToJsonElement(c.getString(i))
                            else -> JsonPrimitive(c.getString(i))
                        }
                    }
                    values.getValue("id").jsonPrimitive.content to values
                }.toMap()
            }
            assertEquals("${t.key}: ids", want.keys, have.keys)
            for ((id, row) in want) {
                val stored = have.getValue(id)
                for (col in t.columns) {
                    assertEquals("${t.key}.${col.field} of $id", norm(row[col.field]), norm(stored[col.field]))
                }
            }
        }
    }

    @Test fun aDeletedRowIsRemovedAndAUniqueClashKeepsTheServersRow() {
        val meals = SyncTables.byKey.getValue("meals")
        fun meal(id: String, qty: Int, version: Long, deleted: Boolean = false) = ApiJson.parseToJsonElement(
            """{"id":"$id","messId":"x","memberId":"m1","day":20800,"mealTypeId":"lunch","qty":$qty,"guestQty":0,
               "weight":100,"locked":false,"version":$version,"updatedAt":0,"updatedBy":"m1","deleted":$deleted}""",
        ).jsonObject
        // A meal made on this phone (version 0), then the server's own row for the same slot.
        db.write { MealDb.applyRow(it, meals, meal("phone-made", 1, 0)) }
        db.write { MealDb.applyRow(it, meals, meal("server-made", 2, 5)) }
        assertEquals(listOf("server-made" to 2), db.read { it.query("SELECT id, qty FROM meals") { c -> c.str("id") to c.int("qty") } })
        db.write { MealDb.applyRow(it, meals, meal("server-made", 2, 6, deleted = true)) }
        assertEquals(0L, db.read { it.longValue("SELECT count(*) FROM meals") })
    }

    @Test fun deletingAMessLeavesTheOthersAlone() {
        val members = SyncTables.byKey.getValue("members")
        fun member(id: String, mess: String) = ApiJson.parseToJsonElement(
            """{"id":"$id","messId":"$mess","name":"A","role":"MEMBER","joinedDay":1,"leftDay":null,"hasApp":true,
               "version":1,"updatedAt":0,"updatedBy":null,"deleted":false}""",
        ).jsonObject
        db.write {
            MealDb.applyRow(it, members, member("a", "mess-1"))
            MealDb.applyRow(it, members, member("b", "mess-2"))
            MealDb.deleteMess(it, "mess-1")
        }
        assertEquals(listOf("b"), db.read { it.query("SELECT id FROM members") { c -> c.str("id") } })
    }

    /** Booleans from JSON and from SQLite compare the same way; JSON values by their text. */
    private fun norm(e: JsonElement?): String = when {
        e == null || e is JsonNull -> "null"
        e is JsonPrimitive && !e.isString -> e.content
        e is JsonPrimitive -> "\"${e.content}\""
        else -> e.toString()
    }
}
