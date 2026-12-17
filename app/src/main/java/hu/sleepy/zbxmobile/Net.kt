package hu.sleepy.zbxmobile

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.InetAddress

object Net {
    /**
     * Igaz, ha van aktív VPN, és a megadott hostnév minden címe a VPN-en át érhető el
     * (a VPN-hálózat valamelyik útvonala lefedi). Ezt használjuk a sima HTTP engedélyezéséhez.
     */
    fun vpnCovers(ctx: Context, host: String): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val addrs = try { InetAddress.getAllByName(host) } catch (_: Exception) { return false }
        @Suppress("DEPRECATION")
        val vpns = cm.allNetworks.filter {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        if (vpns.isEmpty() || addrs.isEmpty()) return false
        return addrs.all { a ->
            vpns.any { n -> cm.getLinkProperties(n)?.routes?.any { r -> r.matches(a) } == true }
        }
    }
}
