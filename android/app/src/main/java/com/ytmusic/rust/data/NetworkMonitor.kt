package com.ytmusic.rust.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reactive network connectivity observer backed by `ConnectivityManager.NetworkCallback`.
 * Marks offline immediately on `onLost` (avoiding Android's dying-interface race) and runs
 * a short debounced re-check to accurately track seamless Wi-Fi <-> Cellular handoffs.
 */
object NetworkMonitor {
    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var connectivityManager: ConnectivityManager? = null

    @Volatile
    private var activeDefaultNetwork: Network? = null

    @Volatile
    private var recheckJob: Job? = null

    @Volatile
    private var registered = false

    private fun checkCurrent(cm: ConnectivityManager?): Boolean {
        val manager = cm ?: return false
        return runCatching {
            val net = manager.activeNetwork ?: return@runCatching false
            val caps = manager.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    private fun publish(online: Boolean) {
        if (online) {
            AppScreenCache.isConfirmedOffline = false
        }
        _isOnline.value = online
    }

    fun recheck() {
        val online = checkCurrent(connectivityManager)
        publish(online)
    }

    fun init(context: Context) {
        if (registered) return
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        connectivityManager = cm
        activeDefaultNetwork = runCatching { cm.activeNetwork }.getOrNull()
        publish(checkCurrent(cm))

        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    activeDefaultNetwork = network
                    recheckJob?.cancel()
                    val caps = cm.getNetworkCapabilities(network)
                    val valid = caps != null &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (valid) {
                        publish(true)
                    }
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    activeDefaultNetwork = network
                    val valid = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    publish(valid)
                }

                override fun onLost(network: Network) {
                    if (activeDefaultNetwork == null || activeDefaultNetwork == network) {
                        activeDefaultNetwork = null
                        // Do NOT synchronously query cm.activeNetwork here — Android can still
                        // return the dying interface for ~100-300ms during teardown.
                        publish(false)
                    }
                    recheckJob?.cancel()
                    recheckJob = scope.launch {
                        delay(400L)
                        publish(checkCurrent(cm))
                    }
                }

                override fun onUnavailable() {
                    activeDefaultNetwork = null
                    recheckJob?.cancel()
                    publish(false)
                }
            })
            registered = true
        }
    }
}
