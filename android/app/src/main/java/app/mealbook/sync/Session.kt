package app.mealbook.sync

import android.content.Context
import androidx.core.content.edit
import app.mealbook.core.api.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Who is signed in on this phone. */
data class SignedIn(val token: String, val user: User)

/**
 * The session token from our server and the signed-in user, kept in private SharedPreferences
 * (ARCHITECTURE section 11). The token itself never leaves the phone except to our server.
 */
class Session(context: Context, prefsName: String = "session") {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())

    /** Null when nobody is signed in. */
    val state: StateFlow<SignedIn?> = _state.asStateFlow()

    private val _expired = MutableStateFlow(prefs.getBoolean("expired", false))

    /** True when the server ended the session (say, after 90 days unused): sign in again. */
    val expired: StateFlow<Boolean> = _expired.asStateFlow()

    val token: String? get() = _state.value?.token

    /** The last account that used this phone, even after its session ended. */
    val lastUserId: String? get() = prefs.getString("userId", null)

    private fun load(): SignedIn? {
        val token = prefs.getString("token", null) ?: return null
        val id = prefs.getString("userId", null) ?: return null
        return SignedIn(token, User(id, prefs.getString("name", null) ?: "", prefs.getString("email", null), prefs.getString("photoUrl", null)))
    }

    fun save(token: String, user: User) {
        prefs.edit {
            putString("token", token)
            putString("userId", user.id)
            putString("name", user.name)
            putString("email", user.email)
            putString("photoUrl", user.photoUrl)
            putBoolean("expired", false)
        }
        _expired.value = false
        _state.value = SignedIn(token, user)
    }

    fun updateUser(user: User) {
        val s = _state.value ?: return
        if (s.user.id != user.id) return
        save(s.token, user)
    }

    /** The server said the token is no longer good. The phone keeps its data and unsent changes. */
    fun markExpired() {
        prefs.edit {
            remove("token")
            putBoolean("expired", true)
        }
        _expired.value = true
        _state.value = null
    }

    /** Signing out on purpose: forget everything about the account. */
    fun clear() {
        prefs.edit { clear() }
        _expired.value = false
        _state.value = null
    }
}
