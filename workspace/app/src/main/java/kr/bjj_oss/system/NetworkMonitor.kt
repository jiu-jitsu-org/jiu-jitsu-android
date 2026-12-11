package kr.bjj_oss.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether the device has a default network. Collect only while the answer matters. */
interface NetworkMonitor {
    /** Emits the current state first, then every change. Collection registers the system callback. */
    val isConnected: Flow<Boolean>
}

internal class ConnectivityNetworkMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) : NetworkMonitor {
    override val isConnected: Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(true) }
            override fun onLost(network: Network) { trySend(false) }
        }
        // 등록한 뒤에 지금 상태를 읽는다. 기본 망이 없으면 콜백이 아무것도 부르지 않으므로 직접 보내고,
        // 읽기와 등록 사이의 끊김은 콜백이 받는다.
        manager.registerDefaultNetworkCallback(callback)
        val current = manager.activeNetwork?.let(manager::getNetworkCapabilities)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        trySend(current)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class NetworkMonitorModule {
    @Binds abstract fun bindNetworkMonitor(monitor: ConnectivityNetworkMonitor): NetworkMonitor
}
