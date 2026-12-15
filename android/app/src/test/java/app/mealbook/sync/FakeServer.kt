package app.mealbook.sync

import app.mealbook.core.api.ApiJson
import app.mealbook.core.api.MeResponse
import app.mealbook.core.api.MyMess
import app.mealbook.core.api.User
import app.mealbook.core.model.Role
import java.io.IOException
import java.net.URI
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * A tiny stand-in for the server, enough for the sync engine: one mess, members, versions,
 * paged sync, two ops, refusals and failures on demand. The real server is tested in
 * server/test and by TwoPhonesE2eTest.
 */
class FakeServer(private val messId: String) : Transport {
    val requests = mutableListOf<HttpRequest>()
    private val rows = linkedMapOf<String, JsonObject>() // "table/id" → row
    var version = 0L
        private set
    var pageSize = 500
    var serverTime = 1_800_000_000_000L

    /** No answer at all, like airplane mode. */
    var offline = false

    /** Answer every request with this status and error code. */
    var failWith: Pair<Int, String>? = null

    /** Refuse ops for which this returns an error code. */
    var refuse: (type: String, payload: JsonObject) -> String? = { _, _ -> null }

    var me = MeResponse(User("u1", "Sajib"), listOf(MyMess(messId, "Green Mess", "m-sajib", Role.MANAGER)))

    /** Answers other endpoints (sign-in, invites…): return null to fall through. */
    var extra: (method: String, path: String, body: String?) -> HttpResponse? = { _, _, _ -> null }

    init {
        put("messes", messId, mapOf("name" to "Green Mess", "sharedSplit" to "EQUAL", "monthStartDay" to 1, "createdAt" to 0))
    }

    /** Writes a row as another phone would, with the next version. */
    fun put(table: String, id: String, fields: Map<String, Any?>) {
        version++
        val old = rows["$table/$id"]
        rows["$table/$id"] = buildJsonObject {
            old?.forEach { (k, v) -> put(k, v) }
            put("id", id)
            if (table != "messes") put("messId", messId)
            fields.forEach { (k, v) -> put(k, json(v)) }
            put("version", version)
            put("updatedAt", serverTime)
            put("updatedBy", "m-other")
            put("deleted", false)
        }
    }

    fun addMember(id: String, name: String, role: String = "MEMBER", hasApp: Boolean = true) =
        put("members", id, mapOf("name" to name, "role" to role, "joinedDay" to 20800, "leftDay" to null, "hasApp" to hasApp))

    fun row(table: String, id: String): JsonObject? = rows["$table/$id"]

    override fun send(request: HttpRequest): HttpResponse {
        requests += request
        if (offline) throw IOException("airplane mode")
        failWith?.let { (status, code) -> return HttpResponse(status, """{"error":"$code","message":"test"}""") }
        val uri = URI(request.url)
        val query = uri.query?.split("&")?.associate { it.substringBefore("=") to it.substringAfter("=") } ?: emptyMap()
        val path = uri.path
        extra(request.method, path, request.body)?.let { return it }
        return when {
            path == "/v1/me" -> HttpResponse(200, ApiJson.encodeToString(MeResponse.serializer(), me))
            path == "/v1/messes/$messId/sync" -> HttpResponse(200, page(query["since"]!!.toLong()).toString())
            path == "/v1/messes/$messId/ops" -> HttpResponse(200, ops(ApiJson.parseToJsonElement(request.body!!).jsonObject).toString())
            else -> HttpResponse(404, """{"error":"NOT_FOUND","message":"test"}""")
        }
    }

    private fun page(since: Long): JsonObject {
        val newer = rows.entries.filter { it.value.v > since }.sortedBy { it.value.v }
        val take = newer.take(pageSize)
        return buildJsonObject {
            put(
                "changes",
                buildJsonObject {
                    take.groupBy { it.key.substringBefore("/") }.forEach { (table, list) ->
                        put(table, buildJsonArray { list.forEach { add(it.value) } })
                    }
                },
            )
            put("next", take.lastOrNull()?.value?.v ?: since)
            put("hasMore", newer.size > take.size)
            put("serverTime", serverTime)
        }
    }

    private fun ops(body: JsonObject): JsonObject = buildJsonObject {
        put(
            "results",
            buildJsonArray {
                for (e in body["ops"]!!.jsonArray) {
                    val op = e.jsonObject
                    val opId = op["opId"]!!.jsonPrimitive.content
                    val type = op["type"]!!.jsonPrimitive.content
                    val p = op["payload"]!!.jsonObject
                    val error = refuse(type, p) ?: apply(type, p)
                    add(
                        buildJsonObject {
                            put("opId", opId)
                            if (error == null) {
                                put("status", "ok")
                                put("version", version)
                            } else {
                                put("status", "refused")
                                put("error", error)
                                put("message", "test")
                            }
                        },
                    )
                }
            },
        )
    }

    private fun apply(type: String, p: JsonObject): String? {
        when (type) {
            "AddMemberWithoutApp" -> {
                val id = p["id"]!!.jsonPrimitive.content
                if (row("members", id) == null) addMember(id, p["name"]!!.jsonPrimitive.content, hasApp = false)
            }
            "RenameMember" -> {
                val id = p["memberId"]!!.jsonPrimitive.content
                if (row("members", id) == null) return "NOT_FOUND"
                put("members", id, mapOf("name" to p["name"]!!.jsonPrimitive.content))
            }
            else -> return "INVALID"
        }
        return null
    }

    private val JsonObject.v: Long get() = this["version"]!!.jsonPrimitive.content.toLong()

    private fun json(v: Any?): JsonElement = when (v) {
        null -> kotlinx.serialization.json.JsonNull
        is JsonElement -> v
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        else -> JsonPrimitive(v.toString())
    }
}
