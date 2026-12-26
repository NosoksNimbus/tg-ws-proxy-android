package org.flowseal.tgwsproxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log

private const val TAG = "WarpManager"

/**
 * Watches the physical and VPN networks for [WarpManager]. [onChange] is called on the
 * connectivity thread after every change. [start] and [stop] belong to the main thread.
 */
internal class WarpNetworks(private val onChange: () -> Unit) {
    private val nets = HashMap<Network, Boolean>() // physical network -> is Wi-Fi/Ethernet (false = cellular)
    private val vpnNets = HashSet<Network>()       // every VPN network currently present (ours or not)
    private var netCb: ConnectivityManager.NetworkCallback? = null
    private var vpnCb: ConnectivityManager.NetworkCallback? = null

    /** True between [start] and [stop] (false if the network callback could not be registered). */
    val watching: Boolean get() = netCb != null

    fun onMobileOnly(): Boolean = synchronized(nets) { nets.isNotEmpty() && nets.values.none { it } }
    fun onWifi(): Boolean = synchronized(nets) { nets.values.any { it } }
    fun hasVpn(): Boolean = synchronized(vpnNets) { vpnNets.isNotEmpty() }

    fun start(app: Context) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (netCb == null) {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    synchronized(nets) {
                        when {
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> nets[network] = true
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> nets[network] = false
                            else -> nets.remove(network)
                        }
                    }
                    onChange()
                }

                override fun onLost(network: Network) {
                    synchronized(nets) { nets.remove(network) }
                    onChange()
                }
            }
            try {
                cm.registerNetworkCallback(req, cb)
                netCb = cb
            } catch (e: Exception) {
                Log.w(TAG, "cannot watch networks: $e")
            }
        }
        if (vpnCb == null) {
            // Default requests only match non-VPN networks, so NOT_VPN has to be removed explicitly.
            val vreq = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            val vcb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    synchronized(vpnNets) { vpnNets.add(network) }
                    onChange()
                }

                override fun onLost(network: Network) {
                    synchronized(vpnNets) { vpnNets.remove(network) }
                    onChange()
                }
            }
            try {
                cm.registerNetworkCallback(vreq, vcb)
                vpnCb = vcb
            } catch (e: Exception) {
                Log.w(TAG, "cannot watch VPN networks: $e")
            }
        }
    }

    /** Unregisters the callbacks; the last known networks stay until [clear]. */
    fun stop(app: Context) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        for (cb in listOf(netCb, vpnCb)) {
            if (cb != null) {
                try { cm.unregisterNetworkCallback(cb) } catch (_: Exception) { }
            }
        }
        netCb = null
        vpnCb = null
    }

    fun clear() {
        synchronized(nets) { nets.clear() }
        synchronized(vpnNets) { vpnNets.clear() }
    }
}
