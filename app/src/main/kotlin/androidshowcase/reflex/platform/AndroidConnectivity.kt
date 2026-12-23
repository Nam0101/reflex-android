package androidshowcase.reflex.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidshowcase.reflex.domain.platform.Connectivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/**
 * The default network, as the system sees it: online when it reaches the internet (validated). Each question to the
 * system is a call to another process, made off the main thread: the app asks while it starts.
 */
internal class AndroidConnectivity(context: Context) : Connectivity {
  private val manager = context.getSystemService(ConnectivityManager::class.java)

  override val isOnline: Flow<Boolean> = callbackFlow {
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        val _ = trySend(capabilities.reachesInternet())
      }

      override fun onLost(network: Network) {
        val _ = trySend(false)
      }
    }
    // The first value now: a stream counts as loading until it has one.
    val _ = trySend(manager.activeNetwork?.let(manager::getNetworkCapabilities)?.reachesInternet() == true)
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
  }.distinctUntilChanged().flowOn(Dispatchers.IO)

  private fun NetworkCapabilities.reachesInternet() = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
