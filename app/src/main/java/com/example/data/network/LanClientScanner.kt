package com.example.data.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/**
 * Escáner de red local (/24) basado en Ktor Client CIO para detectar clientes
 * y receptores activos en el puerto 8899 (y sus rutas disponibles).
 */
class LanClientScanner {

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val ktorClient by lazy {
        HttpClient(CIO) {
            install(HttpTimeout) {
                connectTimeoutMillis = 350L
                requestTimeoutMillis = 600L
                socketTimeoutMillis = 500L
            }
        }
    }

    fun getLocalWifiIpv4(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidate = interfaces
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .sortedByDescending { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 1 else 0 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { addr ->
                    addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress
                }
            candidate?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    fun getSubnetCidr(localIp: String): String {
        val parts = localIp.split(".")
        return if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}.0/24" else "192.168.1.0/24"
    }

    suspend fun scanSubnet24(
        targetPort: Int = 8899,
        extraProbeIps: List<String> = emptyList()
    ): List<DiscoveredLanHost> = withContext(Dispatchers.IO) {
        val localIp = getLocalWifiIpv4()
        val parts = localIp.split(".")
        val hostsToScan = if (parts.size == 4 && localIp != "127.0.0.1") {
            val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
            ((1..254).map { "$prefix.$it" } + extraProbeIps).distinct()
        } else {
            (listOf("127.0.0.1") + extraProbeIps).distinct()
        }

        val semaphore = Semaphore(36)
        coroutineScope {
            hostsToScan.map { ip ->
                async {
                    semaphore.withPermit {
                        probeHost(ip, targetPort, isSelf = (ip == localIp))
                    }
                }
            }.awaitAll().filterNotNull().sortedBy { it.latencyMs }
        }
    }

    suspend fun probeHost(
        ip: String,
        port: Int,
        isSelf: Boolean = false
    ): DiscoveredLanHost? = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val portOpen = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), 260)
                true
            }
        }.getOrDefault(false)

        if (!portOpen) return@withContext null

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        // Probe /status and /routes via Ktor HttpClient
        var isCompresso = false
        var summary = if (isSelf) "Este teléfono (Servidor Ktor)" else "Puerto $port abierto"
        val routes = mutableListOf<String>()

        runCatching {
            val statusResp = ktorClient.get("http://$ip:$port/status")
            if (statusResp.status.isSuccess()) {
                isCompresso = true
                val json = mapAdapter.fromJson(statusResp.bodyAsText())
                val os = json?.get("os")?.toString()
                    ?: json?.get("engine")?.toString()
                    ?: "Receptor"
                summary = if (isSelf) "Este teléfono · $os" else "Receptor $os"
            }
        }

        if (isCompresso) {
            runCatching {
                val routesResp = ktorClient.get("http://$ip:$port/routes")
                if (routesResp.status.isSuccess()) {
                    val json = mapAdapter.fromJson(routesResp.bodyAsText())
                    val rawRoutes = json?.get("routes") as? List<*>
                    rawRoutes?.forEach { item ->
                        val path = (item as? Map<*, *>)?.get("path")?.toString()
                        if (!path.isNullOrBlank()) routes += path
                    }
                }
            }
        }

        DiscoveredLanHost(
            ipAddress = ip,
            port = port,
            isCompressoServer = isCompresso,
            deviceSummary = summary,
            latencyMs = latency,
            detectedRoutes = routes
        )
    }
}
