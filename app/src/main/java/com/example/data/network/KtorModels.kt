package com.example.data.network

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform

data class DetectedNetworkClient(
    val ipAddress: String,
    val userAgent: String,
    val lastRoute: String,
    val platform: String,
    val lastSeenMs: Long,
    val requestCount: Int
)

data class RegisteredServerRoute(
    val method: String,
    val path: String,
    val description: String,
    val category: String
)

data class DiscoveredLanHost(
    val ipAddress: String,
    val port: Int,
    val isCompressoServer: Boolean,
    val deviceSummary: String,
    val latencyMs: Long,
    val detectedRoutes: List<String> = emptyList()
)

data class QueuedRemoteEvent(
    val seq: Long,
    val timestampMs: Long,
    val command: String,
    val platform: String,
    val query: String? = null,
    val sourceIp: String
)

data class LocalServerUiState(
    val isRunning: Boolean = false,
    val port: Int = 8899,
    val localIpAddress: String = "0.0.0.0",
    val subnetCidr: String = "192.168.1.0/24",
    val registeredRoutes: List<RegisteredServerRoute> = emptyList(),
    val connectedClients: List<DetectedNetworkClient> = emptyList(),
    val discoveredHosts: List<DiscoveredLanHost> = emptyList(),
    val isScanningNetwork: Boolean = false,
    val totalRequestsHandled: Int = 0,
    val lastError: String? = null
)

data class IncomingKtorCommand(
    val command: RemoteCommand,
    val platform: TargetPlatform,
    val queryPayload: String?,
    val clientIp: String,
    val routePath: String
)
