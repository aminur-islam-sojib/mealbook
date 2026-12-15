package app.mealbook.sync

import android.os.Build
import app.mealbook.core.Ids
import app.mealbook.core.api.CreateMessRequest
import app.mealbook.core.api.Invite
import app.mealbook.core.api.LastDayResponse
import app.mealbook.core.api.MyMess
import app.mealbook.core.api.OwnerResponse
import app.mealbook.core.api.Preset
import app.mealbook.core.api.RoleResponse
import app.mealbook.core.api.SignInRequest
import app.mealbook.core.api.User
import app.mealbook.core.model.Role
import app.mealbook.core.model.SharedSplit
import app.mealbook.data.MealDb
import app.mealbook.data.Messes
import app.mealbook.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The actions that need the server there and then (ARCHITECTURE section 8.5): signing in,
 * creating and joining a mess, invites, roles, removing a member, leaving. Everything else
 * (meals, money, adding a member without the app, renaming) goes through the [Outbox] and
 * works offline.
 */
class Account(
    private val db: MealDb,
    private val api: Api,
    private val session: Session,
    private val settings: Settings,
    private val engine: SyncEngine,
) {
    /** Signs in with a Google ID token from Credential Manager. */
    suspend fun signIn(idToken: String): ApiResult<User> {
        val r = api.signIn(SignInRequest(idToken, device = Build.MODEL?.take(60)))
        if (r !is ApiResult.Ok) return r.map { it.user }
        withContext(Dispatchers.IO) {
            // Another account on this phone: its copy and unsent changes are not mine to keep.
            val last = session.lastUserId
            if (last != null && last != r.value.user.id) {
                db.wipe()
                settings.update { it.copy(currentMessId = "") }
            }
            session.save(r.value.token, r.value.user)
        }
        engine.refreshMe()
        engine.restartLive()
        return ApiResult.Ok(r.value.user)
    }

    /** Development sign-in, only when the server runs with DEV_LOGIN (never in production). */
    suspend fun devSignIn(name: String, email: String) = signIn(devToken(name, email))

    suspend fun renameMe(name: String): ApiResult<User> = api.renameMe(name.trim()).also { r ->
        if (r is ApiResult.Ok) session.updateUser(r.value)
    }

    /** Creates a mess with me as its owner and makes it the current one. */
    suspend fun createMess(name: String, preset: Preset, lang: String, split: SharedSplit): ApiResult<MyMess> {
        val r = api.createMess(CreateMessRequest(id = Ids.newId(), name = name.trim(), preset = preset, lang = lang, sharedSplit = split))
        if (r is ApiResult.Ok) arrived(r.value)
        return r
    }

    /** Joins with an invite code; [text] may be the whole shared message. */
    suspend fun join(code: String): ApiResult<MyMess> {
        val r = api.join(code)
        if (r is ApiResult.Ok) arrived(r.value)
        return r
    }

    private suspend fun arrived(m: MyMess) {
        withContext(Dispatchers.IO) { engine.addMyMess(m) }
        setCurrent(m.id)
        engine.syncOnce(m.id)
    }

    fun setCurrent(messId: String) {
        settings.update { it.copy(currentMessId = messId) }
        engine.restartLive()
    }

    /** The mess Home shows, or null when I'm in none. */
    fun currentMessId(): String? = db.read { Messes.current(it, settings.values.value.currentMessId)?.id }

    suspend fun invite(messId: String, claimMemberId: String? = null): ApiResult<Invite> = api.invite(messId, claimMemberId)

    suspend fun setRole(messId: String, memberId: String, role: Role): ApiResult<RoleResponse> =
        api.setRole(messId, memberId, role).alsoPull(messId)

    suspend fun transferOwnership(messId: String, memberId: String): ApiResult<OwnerResponse> =
        api.transferOwnership(messId, memberId).alsoPull(messId)

    suspend fun removeMember(messId: String, memberId: String, lastDay: Int): ApiResult<LastDayResponse> =
        api.removeMember(messId, memberId, lastDay).alsoPull(messId)

    /** Leaves the mess. Its copy leaves this phone too, with any changes not sent yet. */
    suspend fun leave(messId: String): ApiResult<LastDayResponse> {
        engine.send(messId) // send what's waiting first, while I'm still a member
        val r = api.leave(messId)
        if (r is ApiResult.Ok) withContext(Dispatchers.IO) { engine.forget(messId) }
        return r
    }

    /** Signs out and deletes this phone's copy. The UI warns first if changes are unsent. */
    suspend fun signOut() {
        api.logout() // best effort: offline, the session simply expires on the server later
        withContext(Dispatchers.IO) {
            db.wipe()
            session.clear()
            settings.update { it.copy(currentMessId = "") }
        }
        engine.restartLive()
    }

    private suspend fun <T> ApiResult<T>.alsoPull(messId: String): ApiResult<T> {
        if (this is ApiResult.Ok) engine.pull(messId, 0)
        return this
    }

    companion object {
        /**
         * "dev:<id>:<email>:<name>". The id comes from the email, so the same email is the same
         * account on every phone (that's how two test phones end up as two different people).
         */
        fun devToken(name: String, email: String): String {
            val mail = email.trim().lowercase().replace(":", "")
            val id = mail.filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty {
                name.trim().lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "user" }
            }
            return "dev:$id:$mail:${name.trim()}"
        }
    }
}
