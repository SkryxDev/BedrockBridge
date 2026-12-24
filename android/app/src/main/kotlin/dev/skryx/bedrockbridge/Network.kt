package dev.skryx.bedrockbridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** What the phone is connected to right now. */
data class Connection(val home: Network?, val vpn: Boolean) {
    val notice: NetworkNotice?
        get() = if (home == null) NetworkNotice.NoWifi else if (vpn) NetworkNotice.Vpn else null
}

/** The network the console may be on, and what can get in its way. */
class LocalNetwork(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION") // What is needed is the list of networks right now, not a future callback.
    private fun networks(): List<Pair<Network, NetworkCapabilities>> =
        manager.allNetworks.mapNotNull { network ->
            manager.getNetworkCapabilities(network)?.let { network to it }
        }

    fun home(): Network? = networks().firstOrNull { (_, capabilities) ->
        !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
            (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    }?.first

    fun now() = Connection(home(), hasVpn())

    /** The connection now and every time it changes: the Wi-Fi drops, comes back, a VPN turns on. */
    @OptIn(FlowPreview::class)
    fun follow(): Flow<Connection> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(Unit) }
            override fun onLost(network: Network) { trySend(Unit) }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { trySend(Unit) }
        }
        val any = NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        manager.registerNetworkCallback(any, callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
        // A change arrives in several pieces: only the last one counts.
    }.debounce(SETTLE_MS).map { now() }.onStart { emit(now()) }.distinctUntilChanged()

    fun hasVpn(): Boolean =
        networks().any { (_, capabilities) -> capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }

    /**
     * Uses the home network even when Android prefers mobile data, for example on a Wi-Fi without
     * internet. With null the system chooses again.
     */
    fun use(network: Network?) {
        manager.bindProcessToNetwork(network)
    }

    fun describe(): List<String> {
        val addresses = home()
            ?.let(manager::getLinkProperties)
            ?.linkAddresses
            ?.joinToString { it.toString() }
        return listOf(
            "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Home network: ${addresses ?: "none"}; VPN: ${if (hasVpn()) "yes" else "no"}",
        )
    }

    private companion object {
        const val SETTLE_MS = 300L
    }
}
