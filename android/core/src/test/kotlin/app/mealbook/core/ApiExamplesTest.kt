package app.mealbook.core

import app.mealbook.core.api.ApiError
import app.mealbook.core.api.ApiJson
import app.mealbook.core.api.ColumnType
import app.mealbook.core.api.CreateMessRequest
import app.mealbook.core.api.Health
import app.mealbook.core.api.Invite
import app.mealbook.core.api.InviteRequest
import app.mealbook.core.api.JoinRequest
import app.mealbook.core.api.LastDayResponse
import app.mealbook.core.api.MeResponse
import app.mealbook.core.api.MyMess
import app.mealbook.core.api.OkResponse
import app.mealbook.core.api.Ops
import app.mealbook.core.api.OpsRequest
import app.mealbook.core.api.OpsResponse
import app.mealbook.core.api.OwnerRequest
import app.mealbook.core.api.OwnerResponse
import app.mealbook.core.api.RenameMeRequest
import app.mealbook.core.api.RoleRequest
import app.mealbook.core.api.RoleResponse
import app.mealbook.core.api.SignInRequest
import app.mealbook.core.api.SignInResponse
import app.mealbook.core.api.SyncPage
import app.mealbook.core.api.SyncTables
import app.mealbook.core.api.User
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Reads ../shared/api/examples: the requests and responses the server's e2e tests recorded. */
object ApiExamples {
    private val root = File(System.getProperty("apiExamples") ?: error("run through Gradle: the examples path is not set"))

    data class Example(val name: String, val method: String, val path: String, val body: JsonElement?, val status: Int, val response: JsonElement?)

    val all: List<Example> by lazy {
        root.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.map { f ->
            val o = Json.parseToJsonElement(f.readText()).jsonObject
            val req = o.getValue("request").jsonObject
            val res = o.getValue("response").jsonObject
            Example(
                name = f.name.removeSuffix(".json"),
                method = req.getValue("method").jsonPrimitive.content,
                path = req.getValue("path").jsonPrimitive.content,
                body = req["body"],
                status = res.getValue("status").jsonPrimitive.content.toInt(),
                response = res["body"],
            )
        }
    }

    fun get(name: String): Example = all.first { it.name == name }
}

class ApiExamplesTest {
    /** Strict: a field the server sends that a Kotlin type lacks fails the test. */
    private val strict = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = true
    }

    private class Types(val request: KSerializer<*>?, val response: KSerializer<*>?)

    private fun typesFor(method: String, path: String): Types {
        val p = path.substringBefore('?')
        return when {
            p == "/health" -> Types(null, Health.serializer())
            p == "/v1/auth/google" -> Types(SignInRequest.serializer(), SignInResponse.serializer())
            p == "/v1/auth/logout" -> Types(null, OkResponse.serializer())
            p == "/v1/me" && method == "GET" -> Types(null, MeResponse.serializer())
            p == "/v1/me" && method == "PATCH" -> Types(RenameMeRequest.serializer(), User.serializer())
            p == "/v1/me" && method == "DELETE" -> Types(null, OkResponse.serializer())
            p == "/v1/messes" -> Types(CreateMessRequest.serializer(), MyMess.serializer())
            p == "/v1/join" -> Types(JoinRequest.serializer(), MyMess.serializer())
            p.endsWith("/invites") -> Types(InviteRequest.serializer(), Invite.serializer())
            p.endsWith("/role") -> Types(RoleRequest.serializer(), RoleResponse.serializer())
            p.endsWith("/owner") -> Types(OwnerRequest.serializer(), OwnerResponse.serializer())
            p.endsWith("/leave") -> Types(null, LastDayResponse.serializer())
            p.endsWith("/sync") -> Types(null, SyncPage.serializer())
            p.endsWith("/ops") -> Types(OpsRequest.serializer(), OpsResponse.serializer())
            method == "DELETE" && p.contains("/members/") -> Types(null, LastDayResponse.serializer())
            else -> error("no Kotlin type for $method $path: add one to core/api")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> roundTrip(s: KSerializer<T>, json: JsonElement): Pair<T, JsonElement> {
        val value = strict.decodeFromJsonElement(s, json)
        return value to ApiJson.encodeToJsonElement(s, value)
    }

    @Test fun everyExampleReadsIntoItsKotlinType() {
        assertTrue("expected the server's examples", ApiExamples.all.size >= 40)
        for (ex in ApiExamples.all) {
            val types = typesFor(ex.method, ex.path)
            try {
                // (A 400 example sends a bad body on purpose.)
                if (ex.body != null && types.request != null && ex.status != 400) {
                    // What the app would send is exactly what the server's test sent.
                    val (_, again) = roundTrip(types.request, ex.body)
                    assertEquals("${ex.name}: request", ex.body, again)
                }
                val res = ex.response ?: continue
                if (ex.status >= 400) {
                    val err = strict.decodeFromJsonElement(ApiError.serializer(), res)
                    assertTrue(ex.name, err.error.isNotEmpty())
                    continue
                }
                val s = types.response ?: continue
                val (value, again) = roundTrip(s, res)
                assertEquals("${ex.name}: response reads back the same", value, strict.decodeFromJsonElement(s, again))
            } catch (e: AssertionError) {
                throw e
            } catch (e: Exception) {
                fail("${ex.name}: ${e.message}")
            }
        }
    }

    @Test fun everyOpPayloadIsSentExactlyAsTheServerExpects() {
        val seen = mutableSetOf<String>()
        for (ex in ApiExamples.all.filter { it.path.endsWith("/ops") }) {
            val req = strict.decodeFromJsonElement(OpsRequest.serializer(), ex.body!!)
            for (env in req.ops) {
                val op = Ops.decode(env.type, env.payload) ?: error("${ex.name}: unknown op ${env.type}")
                assertEquals(ex.name, env.type, Ops.typeOf(op))
                assertEquals("${ex.name}: payload", env.payload, Ops.encode(op))
                assertEquals(env, Ops.envelope(env.opId, op))
                seen += env.type
            }
        }
        assertEquals("one example per op type", Ops.TYPES.toSet(), seen)
        assertEquals(18, Ops.TYPES.size)
    }

    @Test fun refusedResultsCarryTheReason() {
        val res = strict.decodeFromJsonElement(OpsResponse.serializer(), ApiExamples.get("ops-refused").response!!)
        val r = res.results.single()
        assertEquals(false, r.ok)
        assertEquals("AFTER_CUTOFF", r.error)
    }
}

/** The phone's copy of each table has exactly the server's columns. */
class SyncTablesTest {
    private fun pages(): List<Pair<String, SyncPage>> = ApiExamples.all
        .filter { it.path.substringBefore('?').endsWith("/sync") && it.status == 200 }
        .map { it.name to ApiJson.decodeFromJsonElement(SyncPage.serializer(), it.response!!) }

    @Test fun everySyncedRowHasExactlyTheSpecColumns() {
        val covered = mutableSetOf<String>()
        for ((name, page) in pages()) {
            for ((key, rows) in page.changes) {
                val table = SyncTables.byKey[key] ?: error("$name: the phone has no table for \"$key\"")
                val fields = table.columns.map { it.field }.toSet()
                for (row in rows) {
                    assertEquals("$name: $key columns", fields, row.keys)
                    for (c in table.columns) assertTypeFits("$name: $key.${c.field}", c.type, row.getValue(c.field))
                }
                covered += key
            }
        }
        // Month results only exist once a month is closed (Phase 5).
        assertEquals(SyncTables.all.map { it.key }.toSet() - "periodResults", covered)
    }

    private fun assertTypeFits(what: String, type: ColumnType, v: JsonElement) {
        if (v is JsonNull) return
        val ok = when (type) {
            ColumnType.TEXT -> v is JsonPrimitive && v.isString
            ColumnType.INTEGER -> v is JsonPrimitive && !v.isString && v.longOrNull != null
            ColumnType.BOOLEAN -> v is JsonPrimitive && !v.isString && v.booleanOrNull != null
            ColumnType.JSON -> true
        }
        assertTrue("$what: $v is not $type", ok)
    }

    @Test fun sqlNamesAreSnakeCase() {
        val members = SyncTables.byKey.getValue("members")
        assertEquals(listOf("id", "mess_id", "name", "role", "joined_day", "left_day", "has_app"), members.columns.take(7).map { it.sql })
        assertEquals("id", SyncTables.byKey.getValue("messes").messColumn)
        assertEquals("mess_id", SyncTables.byKey.getValue("meals").messColumn)
        assertEquals("cutoff_day_offset", SyncTables.byKey.getValue("mealTypes").columns.first { it.field == "cutoffDayOffset" }.sql)
    }
}

class InviteCodesTest {
    @Test fun findsTheCodeInWhatPeoplePaste() {
        assertEquals("K7Q2M9XA", InviteCodes.find("K7Q2M9XA"))
        assertEquals("K7Q2M9XA", InviteCodes.find(" k7q2 m9xa "))
        assertEquals("K7Q2M9XA", InviteCodes.find("K7Q2-M9XA"))
        assertEquals("K7Q2M9XA", InviteCodes.find("Join \"Green Mess\" on MealBook. Code: K7Q2M9XA (valid until 22 Dec)"))
        assertEquals("H4N8P3WT", InviteCodes.find("মেসে যোগ দিন। কোড: H4N8P3WT"))
        assertEquals("K7Q2M9XA", InviteCodes.find("Join \"Green Mess\" on MealBook. Code: K7Q2-M9XA"))
        assertEquals("K7Q2M9XA", InviteCodes.find("Join my mess on MealBook, code k7q2 m9xa, see you"))
        assertEquals("H4N8P3WT", InviteCodes.find("মেসে যোগ দিন। কোড: H4N8-P3WT"))
        assertEquals("K7Q2-M9XA", InviteCodes.display("K7Q2M9XA"))
        // A plain word that looks like a code loses to the real one.
        assertEquals("R6D5F2JC", InviteCodes.find("MESSAGES from Rahim: R6D5F2JC"))
        assertEquals("ABCDEFGH", InviteCodes.find("abcdefgh"))
    }

    @Test fun nothingWhenThereIsNoCode() {
        assertEquals(null, InviteCodes.find(""))
        assertEquals(null, InviteCodes.find("hello"))
        assertEquals(null, InviteCodes.find("K7Q2M9X0")) // 0 is never in a code
        assertEquals(null, InviteCodes.find("K7Q2M9XAB"))
    }

    @Test fun newIdsAreLowercaseUuids() {
        val id = Ids.newId()
        assertTrue(id, Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$").matches(id))
    }
}
