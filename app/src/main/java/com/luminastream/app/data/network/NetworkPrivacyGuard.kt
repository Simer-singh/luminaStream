package com.luminastream.app.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class PrivacyStatus(
    val vpnActive: Boolean,
    val networkAvailable: Boolean,
    val summary: String
)

class NetworkPrivacyGuard(private val context: Context) {

    fun checkStatus(): PrivacyStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return PrivacyStatus(false, false, "Network status unavailable")

        val activeNetwork = cm.activeNetwork
        val capabilities = cm.getNetworkCapabilities(activeNetwork)
        val hasInternet = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val vpnActive = cm.allNetworks.any { network ->
            val caps = cm.getNetworkCapabilities(network)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        } || (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true)

        val summary = when {
            !hasInternet -> "Offline"
            vpnActive -> "VPN Tunnel Active (IP Protected)"
            else -> "No VPN Detected (Use HTTPS streams or enable VPN)"
        }
        return PrivacyStatus(
            vpnActive = vpnActive,
            networkAvailable = hasInternet,
            summary = summary
        )
    }
}
