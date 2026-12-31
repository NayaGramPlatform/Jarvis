package org.nayagram.mirahai.agent

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Reference-counted Android ConnectivityManager.NetworkCallback bridge that reports
 * validated connectivity transitions to UnifiedAgentEngine.onNetworkChanged().
 *
 * Lifecycle: call [start] from Activity onCreate and [stop] from onDestroy.
 * Reference counting prevents Activity A's onDestroy() during rotation/recreation
 * from unregistering the singleton callback while Activity B is still active.
 */
class NetworkConnectivityMonitor(
    context: Context,
    private val onConnectivityChanged: (available: Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val lock = Any()
    private var activeClients = 0
    private var isRegistered = false
    private var lastReported: Boolean? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val cm = connectivityManager ?: return
            val valid = runCatching { isNetworkValidated(cm.getNetworkCapabilities(network)) }
                .getOrDefault(false)
            dispatchIfChanged(valid)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            dispatchIfChanged(isNetworkValidated(networkCapabilities))
        }

        override fun onLost(network: Network) {
            dispatchIfChanged(queryCurrentAvailability())
        }

        override fun onUnavailable() {
            dispatchIfChanged(false)
        }
    }

    fun start() {
        val cm = connectivityManager ?: return
        val shouldSync: Boolean
        val initial: Boolean
        synchronized(lock) {
            activeClients += 1
            if (isRegistered) return
            initial = queryCurrentAvailability()
            lastReported = initial
            shouldSync = true
            val ok = runCatching {
                cm.registerDefaultNetworkCallback(callback)
                true
            }.getOrDefault(false)
            isRegistered = ok
            if (!ok) {
                activeClients = (activeClients - 1).coerceAtLeast(0)
            }
        }
        if (shouldSync) {
            onConnectivityChanged(initial)
        }
    }

    fun stop() {
        val cm = connectivityManager ?: return
        val shouldUnregister: Boolean
        synchronized(lock) {
            if (activeClients <= 0) return
            activeClients -= 1
            if (activeClients == 0 && isRegistered) {
                isRegistered = false
                lastReported = null
                shouldUnregister = true
            } else {
                shouldUnregister = false
            }
        }
        if (shouldUnregister) {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    fun isCurrentlyAvailable(): Boolean = queryCurrentAvailability()

    private fun queryCurrentAvailability(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            isNetworkValidated(caps)
        }.getOrDefault(false)
    }

    private fun isNetworkValidated(caps: NetworkCapabilities?): Boolean {
        if (caps == null) return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun dispatchIfChanged(available: Boolean) {
        val changed = synchronized(lock) {
            if (!isRegistered) return
            if (lastReported == available) {
                false
            } else {
                lastReported = available
                true
            }
        }
        if (changed) {
            onConnectivityChanged(available)
        }
    }
}
