package app.mealbook.sync

import app.mealbook.core.api.ApiError
import app.mealbook.core.api.ApiJson
import app.mealbook.core.api.CreateMessRequest
import app.mealbook.core.api.Health
import app.mealbook.core.api.Invite
import app.mealbook.core.api.InviteRequest
import app.mealbook.core.api.JoinRequest
import app.mealbook.core.api.LastDayResponse
import app.mealbook.core.api.MeResponse
import app.mealbook.core.api.MyMess
import app.mealbook.core.api.OkResponse
import app.mealbook.core.api.OpEnvelope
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
import app.mealbook.core.api.User
import app.mealbook.core.model.Role
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/** One HTTP request, as plain data, so tests can answer it without a network. */
data class HttpRequest(val method: String, val url: String, val token: String?, val body: String?, val readTimeoutMs: Int)

data class HttpResponse(val status: Int, val body: String)

/** Sends a request. Throws [IOException] when there is no answer (no network, server down, timeout). */
fun interface Transport {
    @Throws(IOException::class)
    fun send(request: HttpRequest): HttpResponse
}

/**
 * The platform's HttpURLConnection: no OkHttp or Retrofit, which would add to the APK
 * (ARCHITECTURE section 3). It asks for gzip and unpacks it by itself.
 */
object UrlConnectionTransport : Transport {
    override fun send(request: HttpRequest): HttpResponse {
        val conn = URL(request.url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = request.method
            conn.connectTimeout = 15_000
            conn.readTimeout = request.readTimeoutMs
            conn.setRequestProperty("Accept", "application/json")
            if (request.token != null) conn.setRequestProperty("Authorization", "Bearer ${request.token}")
            if (request.body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = request.body.toByteArray(Charsets.UTF_8)
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return HttpResponse(status, text)
        } finally {
            conn.disconnect()
        }
    }
}

/** What a call to the server ended with. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>

    /** The server answered no: [error] is its code (FORBIDDEN, NOT_FOUND…). */
    data class Failed(val status: Int, val error: String, val message: String) : ApiResult<Nothing>

    /** No answer: no network, the server is down or too slow. Try again later. */
    data class Offline(val reason: String) : ApiResult<Nothing>
}

inline fun <T, R> ApiResult<T>.map(f: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(f(value))
    is ApiResult.Failed -> this
    is ApiResult.Offline -> this
}

/** Our server's endpoints (ARCHITECTURE section 10), typed. Every call runs on the IO thread. */
class Api(
    private val baseUrl: () -> String,
    private val token: () -> String?,
    private val transport: Transport = UrlConnectionTransport,
) {
    suspend fun <B, T> call(
        method: String,
        path: String,
        body: Pair<KSerializer<B>, B>?,
        response: KSerializer<T>,
        readTimeoutMs: Int = 15_000,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val url = baseUrl().trim().trimEnd('/') + path
        val text = body?.let { (s, v) -> ApiJson.encodeToString(s, v) }
        val res = try {
            transport.send(HttpRequest(method, url, token(), text, readTimeoutMs))
        } catch (e: IOException) {
            return@withContext ApiResult.Offline(e.javaClass.simpleName + (e.message?.let { ": $it" } ?: ""))
        } catch (e: IllegalArgumentException) {
            // A malformed server address.
            return@withContext ApiResult.Failed(0, BAD_ADDRESS, e.message ?: "")
        }
        if (res.status in 200..299) {
            try {
                ApiResult.Ok(ApiJson.decodeFromString(response, res.body))
            } catch (e: SerializationException) {
                ApiResult.Failed(res.status, BAD_RESPONSE, e.message ?: "")
            } catch (e: IllegalArgumentException) {
                ApiResult.Failed(res.status, BAD_RESPONSE, e.message ?: "")
            }
        } else {
            val err = try {
                ApiJson.decodeFromString(ApiError.serializer(), res.body)
            } catch (_: Exception) {
                ApiError("HTTP_${res.status}", res.body.take(200))
            }
            ApiResult.Failed(res.status, err.error, err.message)
        }
    }

    private suspend fun <T> get(path: String, response: KSerializer<T>, readTimeoutMs: Int = 15_000) =
        call<Unit, T>("GET", path, null, response, readTimeoutMs)

    private suspend fun <T> send(method: String, path: String, response: KSerializer<T>) =
        call<Unit, T>(method, path, null, response)

    suspend fun health() = get("/health", Health.serializer())

    suspend fun signIn(req: SignInRequest) = call("POST", "/v1/auth/google", SignInRequest.serializer() to req, SignInResponse.serializer())

    suspend fun logout() = send("POST", "/v1/auth/logout", OkResponse.serializer())

    suspend fun me() = get("/v1/me", MeResponse.serializer())

    suspend fun renameMe(name: String) = call("PATCH", "/v1/me", RenameMeRequest.serializer() to RenameMeRequest(name), User.serializer())

    suspend fun createMess(req: CreateMessRequest) = call("POST", "/v1/messes", CreateMessRequest.serializer() to req, MyMess.serializer())

    suspend fun join(code: String) = call("POST", "/v1/join", JoinRequest.serializer() to JoinRequest(code), MyMess.serializer())

    suspend fun invite(messId: String, claimMemberId: String? = null) =
        call("POST", "/v1/messes/$messId/invites", InviteRequest.serializer() to InviteRequest(claimMemberId), Invite.serializer())

    suspend fun setRole(messId: String, memberId: String, role: Role) =
        call("POST", "/v1/messes/$messId/members/$memberId/role", RoleRequest.serializer() to RoleRequest(role), RoleResponse.serializer())

    suspend fun transferOwnership(messId: String, memberId: String) =
        call("POST", "/v1/messes/$messId/owner", OwnerRequest.serializer() to OwnerRequest(memberId), OwnerResponse.serializer())

    suspend fun removeMember(messId: String, memberId: String, lastDay: Int) =
        send("DELETE", "/v1/messes/$messId/members/$memberId?lastDay=$lastDay", LastDayResponse.serializer())

    suspend fun leave(messId: String) = send("POST", "/v1/messes/$messId/leave", LastDayResponse.serializer())

    /** With [waitSeconds] > 0 the server holds the answer until something changes (a long poll). */
    suspend fun sync(messId: String, since: Long, waitSeconds: Int = 0) = get(
        "/v1/messes/$messId/sync?since=$since" + if (waitSeconds > 0) "&wait=$waitSeconds" else "",
        SyncPage.serializer(),
        readTimeoutMs = 15_000 + waitSeconds * 1_000,
    )

    suspend fun ops(messId: String, ops: List<OpEnvelope>) =
        call("POST", "/v1/messes/$messId/ops", OpsRequest.serializer() to OpsRequest(ops), OpsResponse.serializer())

    companion object {
        /** Not from the server: its answer wasn't what we expected (a wrong address, say). */
        const val BAD_RESPONSE = "BAD_RESPONSE"
        const val BAD_ADDRESS = "BAD_ADDRESS"
    }
}
