@file:OptIn(ExperimentalSerializationApi::class)

package app.mealbook.core.api

import app.mealbook.core.model.Role
import app.mealbook.core.model.SharedSplit
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// The server's request and response bodies (ARCHITECTURE section 10). Every endpoint has an
// example in shared/api/examples, and ApiExamplesTest checks that these types read all of them.

/**
 * How the app writes and reads JSON. Defaults are sent (the server needs every op field), nulls
 * too (`paidByMemberId: null` means "from the fund"); fields the server adds later are ignored.
 */
val ApiJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
}

@Serializable
data class User(val id: String, val name: String, val email: String? = null, val photoUrl: String? = null)

@Serializable
data class SignInRequest(
    /** A Google ID token from Credential Manager, or "dev:<id>:<email>:<name>" with DEV_LOGIN. */
    val idToken: String,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val device: String? = null,
)

@Serializable
data class SignInResponse(val token: String, val user: User)

/** One of my messes: its id and name, my member id there and my role. */
@Serializable
data class MyMess(val id: String, val name: String, val memberId: String, val role: Role)

@Serializable
data class MeResponse(val user: User, val messes: List<MyMess>)

@Serializable
data class RenameMeRequest(val name: String)

enum class Preset { THREE_MEALS, TWO_MEALS, RAMADAN }

@Serializable
data class CreateMessRequest(
    /** Made by the phone, so sending it again after a lost answer is safe. */
    val id: String,
    val name: String,
    val preset: Preset,
    /** The meal types' names: "en" (Breakfast, Lunch…) or "bn" (সকাল, দুপুর…). */
    val lang: String,
    val sharedSplit: SharedSplit = SharedSplit.EQUAL,
    val monthStartDay: Int = 1,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val memberName: String? = null,
)

@Serializable
data class JoinRequest(val code: String)

@Serializable
data class InviteRequest(
    /** Set to make a one-use code that lets someone claim this member without the app. */
    @EncodeDefault(EncodeDefault.Mode.NEVER) val claimMemberId: String? = null,
)

@Serializable
data class Invite(val code: String, val expiresAt: Long, val claimMemberId: String? = null, val usesLeft: Int)

@Serializable
data class RoleRequest(val role: Role)

@Serializable
data class RoleResponse(val memberId: String, val role: Role)

@Serializable
data class OwnerRequest(val memberId: String)

@Serializable
data class OwnerResponse(val ownerMemberId: String)

/** The answer to removing a member and to leaving: whose membership ends, and on which day. */
@Serializable
data class LastDayResponse(val memberId: String, val lastDay: Int)

@Serializable
data class OkResponse(val ok: Boolean)

/** Every error: `{ "error": "AFTER_CUTOFF", "message": "…" }`. The app shows its own text per code. */
@Serializable
data class ApiError(val error: String, val message: String = "")

@Serializable
data class Health(val ok: Boolean, val time: String, val dhakaToday: Int)

/**
 * One page of `GET /v1/messes/{id}/sync`. Rows stay JSON objects: the app writes them into
 * SQLite column by column, following [SyncTables].
 */
@Serializable
data class SyncPage(
    val changes: Map<String, List<JsonObject>> = emptyMap(),
    /** Send as `since` next time. */
    val next: Long,
    val hasMore: Boolean,
    val serverTime: Long,
)

@Serializable
data class OpEnvelope(val opId: String, val type: String, val payload: JsonElement)

@Serializable
data class OpsRequest(val ops: List<OpEnvelope>)

/** A meal that "off from…to…" left alone, and why. */
@Serializable
data class Skip(val day: Int, val mealTypeId: String, val reason: String)

@Serializable
data class OpResult(
    val opId: String,
    /** "ok" or "refused". */
    val status: String,
    val version: Long? = null,
    val skipped: List<Skip>? = null,
    val error: String? = null,
    val message: String? = null,
) {
    val ok: Boolean get() = status == "ok"
}

@Serializable
data class OpsResponse(val results: List<OpResult>)

/** Error codes the server sends (ARCHITECTURE section 17). */
object ErrorCodes {
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val FORBIDDEN = "FORBIDDEN"
    const val NOT_FOUND = "NOT_FOUND"
    const val INVALID = "INVALID"
    const val CONFLICT = "CONFLICT"
    const val MESS_FULL = "MESS_FULL"
    const val OWNER_MUST_TRANSFER = "OWNER_MUST_TRANSFER"
    const val NEEDS_ACCOUNT = "NEEDS_ACCOUNT"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val AFTER_CUTOFF = "AFTER_CUTOFF"
    const val MONTH_CLOSED = "MONTH_CLOSED"
    const val OUT_OF_RANGE = "OUT_OF_RANGE"
    const val NOT_PRESENT = "NOT_PRESENT"
    const val NOT_PENDING = "NOT_PENDING"
    const val MEAL_TYPE_OFF = "MEAL_TYPE_OFF"
    const val OP_ID_REUSED = "OP_ID_REUSED"
    const val INTERNAL = "INTERNAL"
}
