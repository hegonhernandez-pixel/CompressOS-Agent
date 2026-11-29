package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isWifiConnected = MutableStateFlow(checkWifiNow())
    val isWifiConnected: StateFlow<Boolean> = _isWifiConnected.asStateFlow()

    private val _wifiReconnectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val wifiReconnectedEvents: SharedFlow<Unit> = _wifiReconnectedEvents.asSharedFlow()

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val isWifi = isWifiNetwork(network)
            val wasDisconnected = !_isWifiConnected.value
            _isWifiConnected.value = isWifi || checkWifiNow()
            if (_isWifiConnected.value && wasDisconnected) {
                _wifiReconnectedEvents.tryEmit(Unit)
            }
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val hasWifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val wasDisconnected = !_isWifiConnected.value
            _isWifiConnected.value = hasWifi || checkWifiNow()
            if (_isWifiConnected.value && wasDisconnected) {
                _wifiReconnectedEvents.tryEmit(Unit)
            }
        }

        override fun onLost(network: Network) {
            _isWifiConnected.value = checkWifiNow()
        }
    }

    fun start() {
        if (registered) return
        registered = true
        _isWifiConnected.value = checkWifiNow()
        runCatching {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
        }
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    fun checkWifiNow(): Boolean {
        return runCatching {
            val active = connectivityManager.activeNetwork ?: return false
            isWifiNetwork(active)
        }.getOrDefault(false)
    }

    private fun isWifiNetwork(network: Network): Boolean {
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
