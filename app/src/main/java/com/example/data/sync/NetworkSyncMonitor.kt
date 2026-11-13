package com.example.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Data synchronization service that monitors real-time network availability
 * via Android's ConnectivityManager.
 *
 * Exposes reactive [isOnline] state and coordinates with Room database repository
 * to automatically synchronize pending offline changes when moving from offline to online.
 */
class NetworkSyncMonitor(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentConnectivity())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var onNetworkRestoredListener: (suspend () -> Unit)? = null

    init {
        startMonitoring()
    }

    fun setOnNetworkRestoredListener(listener: suspend () -> Unit) {
        this.onNetworkRestoredListener = listener
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun startMonitoring() {
        val cm = connectivityManager ?: return

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val wasOffline = !_isOnline.value
                    _isOnline.value = true
                    if (wasOffline) {
                        onNetworkRestoredListener?.invoke()
                    }
                }
            }

            override fun onLost(network: Network) {
                scope.launch {
                    _isOnline.value = false
                }
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                scope.launch {
                    val wasOffline = !_isOnline.value
                    _isOnline.value = hasInternet
                    if (wasOffline && hasInternet) {
                        onNetworkRestoredListener?.invoke()
                    }
                }
            }
        }

        try {
            cm.registerNetworkCallback(request, callback)
            this.networkCallback = callback
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stopMonitoring() {
        val cm = connectivityManager ?: return
        val cb = networkCallback ?: return
        try {
            cm.unregisterNetworkCallback(cb)
            networkCallback = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
