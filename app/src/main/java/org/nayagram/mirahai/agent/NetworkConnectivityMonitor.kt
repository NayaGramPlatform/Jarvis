package org.nayagram.mirahai.agent

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight Android ConnectivityManager.NetworkCallback bridge that reports
 * real validated connectivity transitions to UnifiedAgentEngine.onNetworkChanged().
 *
 * Lifecycle: call [start] from Activity onCreate and [stop] from onDestroy.
 * Both methods are idempotent and guard against duplicate registration/unregistration.
 */
class NetworkConnectivityMonitor(
    context: Context,
    private val onConnectivityChanged: (available: Boolean) -> Unit
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val registered = AtomicBoolean(false)
    private val lastReported = AtomicBoolean(true)

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            dispatchIfChanged(isNetworkValidated(connectivityManager?.getNetworkCapabilities(network)))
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
        if (!registered.compareAndSet(false, true)) return
        val initial = queryCurrentAvailability()
        lastReported.set(initial)
        onConnectivityChanged(initial)
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.onFailure {
            registered.set(false)
        }
    }

    fun stop() {
        val cm = connectivityManager ?: return
        if (!registered.compareAndSet(true, false)) return
        runCatching {
            cm.unregisterNetworkCallback(callback)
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
        if (lastReported.getAndSet(available) != available) {
            onConnectivityChanged(available)
        }
    }
}
