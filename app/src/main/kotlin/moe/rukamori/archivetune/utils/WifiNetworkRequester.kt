/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.utils

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds a Wi-Fi network for high-bandwidth work (fetching/streaming), per the
 * Wear OS guidance at
 * https://developer.android.com/training/wearables/data/network-communication :
 * request a TRANSPORT_WIFI network, bind the process to it while held, and
 * release both when done. Until Wi-Fi arrives (radio off, no saved AP in
 * range) nothing is bound, so traffic keeps using the default network
 * (Bluetooth-tethered / cellular) as the fallback.
 */
class WifiNetworkRequester(context: Context) {

    /** Searching while a request is pending, Connected while bound, Unavailable after a timeout with no Wi-Fi. */
    sealed interface WifiState {
        data object Idle : WifiState
        data object Searching : WifiState
        data object Connected : WifiState
        data object Unavailable : WifiState
    }

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val handler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<WifiState>(WifiState.Idle)
    val state: StateFlow<WifiState> = _state.asStateFlow()

    @Volatile
    private var boundNetwork: Network? = null

    private var callback: ConnectivityManager.NetworkCallback? = null
    private var timeoutRunnable: Runnable? = null

    private val networkCallback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                bindIfInternet(network)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                // A captive portal can lose INTERNET after appearing; don't stay bound to it.
                if (boundNetwork == network && !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    unbind()
                    enterSearching()
                } else {
                    bindIfInternet(network)
                }
            }

            override fun onLost(network: Network) {
                if (boundNetwork == network) {
                    unbind()
                    // The request stays registered: if the radio comes back (OxygenOS
                    // toggles Wi-Fi off at random) onAvailable rebinds automatically.
                    enterSearching()
                }
            }
        }

    fun start() {
        if (callback != null) return
        if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)) {
            _state.value = WifiState.Unavailable
            return
        }
        val request =
            NetworkRequest
                .Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
        callback = networkCallback
        try {
            connectivityManager.requestNetwork(request, networkCallback)
            enterSearching()
        } catch (e: Exception) {
            callback = null
            _state.value = WifiState.Unavailable
        }
    }

    fun stop() {
        cancelTimeout()
        callback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        callback = null
        unbind()
        _state.value = WifiState.Idle
    }

    private fun bindIfInternet(network: Network) {
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return
        if (boundNetwork == network) return
        try {
            if (connectivityManager.bindProcessToNetwork(network)) {
                boundNetwork = network
                cancelTimeout()
                _state.value = WifiState.Connected
            }
        } catch (_: Exception) {
        }
    }

    private fun enterSearching() {
        _state.value = WifiState.Searching
        scheduleUnavailable()
    }

    private fun scheduleUnavailable() {
        cancelTimeout()
        val runnable = Runnable {
            if (boundNetwork == null) _state.value = WifiState.Unavailable
        }
        timeoutRunnable = runnable
        handler.postDelayed(runnable, UNAVAILABLE_TIMEOUT_MS)
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun unbind() {
        if (boundNetwork == null) return
        boundNetwork = null
        try {
            connectivityManager.bindProcessToNetwork(null)
        } catch (_: Exception) {
        }
    }

    companion object {
        // Cold Wi-Fi wake + join on a watch can take well over 10s; 20s avoids
        // nagging while still surfacing a genuinely-off radio (e.g. OxygenOS
        // toggling Wi-Fi off on OnePlus watches) soon enough to act on it.
        private const val UNAVAILABLE_TIMEOUT_MS = 20_000L
    }
}
