package org.flowseal.tgwsproxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Kind of the current default network, used for per-network profiles and traffic stats. */
enum class Net {
    WIFI, MOBILE, OTHER;

    companion object {
        /** True while the default network is a VPN (e.g. Happ in VPN mode). */
        fun isVpn(ctx: Context): Boolean = try {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        } catch (_: Exception) {
            false
        }

        private fun classify(caps: NetworkCapabilities): Net = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> MOBILE
            else -> OTHER
        }

        /**
         * The underlying physical network while a VPN (e.g. our per-app WARP tunnel) is the
         * default network: a validated non-VPN network with internet, Wi-Fi preferred.
         */
        private fun physical(cm: ConnectivityManager): Net {
            var found = OTHER
            @Suppress("DEPRECATION")
            for (n in cm.allNetworks) {
                val c = cm.getNetworkCapabilities(n) ?: continue
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
                    !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                    !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ) continue
                val k = classify(c)
                if (k == WIFI) return WIFI
                if (k == MOBILE) found = MOBILE
            }
            return found
        }

        fun current(ctx: Context): Net {
            return try {
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return OTHER
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    val k = physical(cm)
                    if (k != OTHER) k else classify(caps)
                } else {
                    classify(caps)
                }
            } catch (_: Exception) {
                OTHER
            }
        }
    }
}
