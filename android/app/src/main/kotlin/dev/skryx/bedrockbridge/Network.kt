package dev.skryx.bedrockbridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build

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
}
