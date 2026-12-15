package app.mealbook.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network as AndroidNetwork
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the phone has a network at all (Wi-Fi or mobile data), for the offline strip. Whether
 * the server answers is another matter: that is [SyncEngine.Status.reachable].
 */
class Network(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val _online = MutableStateFlow(isOnlineNow())
    val online: StateFlow<Boolean> = _online.asStateFlow()

    /** Called when the network comes back, so waiting changes go at once. */
    var onBack: () -> Unit = {}

    init {
        cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: AndroidNetwork) = set(true)
            override fun onLost(network: AndroidNetwork) = set(isOnlineNow())
            override fun onCapabilitiesChanged(network: AndroidNetwork, caps: NetworkCapabilities) =
                set(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        })
    }

    /** Also for tests: Robolectric reports no network. */
    internal fun set(on: Boolean) {
        val was = _online.value
        _online.value = on
        if (on && !was) onBack()
    }

    private fun isOnlineNow(): Boolean {
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
