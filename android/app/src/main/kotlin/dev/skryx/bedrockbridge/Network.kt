package dev.skryx.bedrockbridge

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build

/** La rete su cui può trovarsi la console, e ciò che può ostacolarla. */
class LocalNetwork(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    @Suppress("DEPRECATION") // Serve l'elenco delle reti in questo istante, non un avviso futuro.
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
     * Usa la rete di casa anche quando Android preferisce i dati mobili, per esempio con un Wi-Fi
     * senza internet. Con null si torna alla scelta del sistema.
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
            "Telefono: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Rete di casa: ${addresses ?: "nessuna"}; VPN: ${if (hasVpn()) "sì" else "no"}",
        )
    }
}
