package com.nandu.harmonix.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-wide network reachability, exposed as a hot [StateFlow]. A default-network
 * callback tracks whether the active network has real, validated internet
 * (NET_CAPABILITY_VALIDATED) — not merely "a network exists" — so captive-portal Wi-Fi
 * or a connected-but-dead link reads as offline, matching what the user experiences.
 *
 * Consumers: [com.nandu.harmonix.playback.PlaybackManager] (fail fast to a clear
 * "You're offline" instead of hanging on a network resolve), the offline banner in the
 * root shell, and any screen that wants to prefer downloaded content when unreachable.
 */
@Singleton
class ConnectivityObserver @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isOnline = MutableStateFlow(currentlyOnline())
    /** True when the active network has validated internet. Starts from the live value. */
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    /** Synchronous snapshot for one-shot checks that shouldn't wait on the flow. */
    val online: Boolean get() = _isOnline.value

    private val callback = object : ConnectivityManager.NetworkCallback() {
        // Track validated networks so a transient non-validated one doesn't flip us online.
        private val validated = mutableSetOf<Network>()

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (ok) validated += network else validated -= network
            _isOnline.value = validated.isNotEmpty()
        }

        override fun onLost(network: Network) {
            validated -= network
            _isOnline.value = validated.isNotEmpty()
        }

        override fun onUnavailable() {
            _isOnline.value = false
        }
    }

    init {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        // Never let a listener registration crash app startup on odd OEM builds.
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    private fun currentlyOnline(): Boolean = runCatching {
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)
}
