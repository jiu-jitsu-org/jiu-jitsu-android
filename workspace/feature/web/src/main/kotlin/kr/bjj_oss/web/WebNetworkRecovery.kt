package kr.bjj_oss.web

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kr.bjj_oss.webview.hasInternetNetwork
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal suspend fun ConnectivityManager.awaitStableConnection() {
    callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        registerDefaultNetworkCallback(callback)
        trySend(hasInternetNetwork())
        awaitClose { unregisterNetworkCallback(callback) }
    }.distinctUntilChanged().transformLatest { connected ->
        if (connected) {
            delay(1_000)
            if (hasInternetNetwork()) emit(Unit)
        }
    }.first()
}
