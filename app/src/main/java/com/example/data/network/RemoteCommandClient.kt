package com.example.data.network

import com.example.domain.model.CommandDispatchResult
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.HttpMethodMode
import com.example.domain.model.ProtocolPreset
import com.example.domain.model.RemoteCommand
import com.example.domain.model.RemoteSettings
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class RemoteCommandClient(
    private val okHttpClient: OkHttpClient = defaultClient()
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4000, TimeUnit.MILLISECONDS)
            .writeTimeout(3000, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun ping(settings: RemoteSettings): ConnectionStatus = withContext(Dispatchers.IO) {
        if (settings.hostIp.isBlank()) {
            return@withContext ConnectionStatus.Error("Configura la dirección IP del receptor")
        }

        val probePaths = listOf("/status", "/health", "/")
        var lastError: String? = null

        for (path in probePaths) {
            val url = buildUrl(settings, path, extraQuery = emptyMap())
                ?: return@withContext ConnectionStatus.Error("URL inválida: ${settings.baseUrl}")

            val requestBuilder = Request.Builder().url(url).get()
            applyAuthHeaders(requestBuilder, settings.authToken)

            val startNs = System.nanoTime()
            try {
                okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                    if (response.isSuccessful) {
                        val bodySnippet = response.body?.string().orEmpty()
                            .replace("\n", " ")
                            .take(60)
                            .ifBlank { "HTTP ${response.code}" }
                        return@withContext ConnectionStatus.Connected(
                            latencyMs = elapsedMs,
                            serverSummary = bodySnippet
                        )
                    } else if (response.code == 401 || response.code == 403) {
                        return@withContext ConnectionStatus.Error("Token requerido o inválido (HTTP ${response.code})")
                    } else {
                        lastError = "HTTP ${response.code} en $path"
                    }
                }
            } catch (e: IOException) {
                lastError = e.localizedMessage ?: "Sin respuesta de ${settings.hostIp}:${settings.port}"
                // If connection refused / unreachable host, stop probing further paths
                break
            }
        }

        ConnectionStatus.Error(lastError ?: "No se pudo conectar a ${settings.baseUrl}")
    }

    suspend fun sendCommand(
        command: RemoteCommand,
        queryPayload: String? = null,
        settings: RemoteSettings
    ): CommandDispatchResult = withContext(Dispatchers.IO) {
        if (settings.hostIp.isBlank()) {
            return@withContext CommandDispatchResult(
                success = false,
                httpCode = null,
                methodUsed = "-",
                urlUsed = settings.baseUrl,
                latencyMs = 0L,
                message = "Dirección IP vacía"
            )
        }

        val candidates = buildCandidateRequests(command, queryPayload, settings)
        var lastFailure: CommandDispatchResult? = null

        for (candidate in candidates) {
            val startNs = System.nanoTime()
            try {
                okHttpClient.newCall(candidate.request).execute().use { response ->
                    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                    if (response.isSuccessful) {
                        return@withContext CommandDispatchResult(
                            success = true,
                            httpCode = response.code,
                            methodUsed = candidate.method,
                            urlUsed = candidate.url,
                            latencyMs = elapsedMs,
                            message = "OK (${response.code}) vía ${candidate.method}"
                        )
                    }

                    val failure = CommandDispatchResult(
                        success = false,
                        httpCode = response.code,
                        methodUsed = candidate.method,
                        urlUsed = candidate.url,
                        latencyMs = elapsedMs,
                        message = "HTTP ${response.code} en ${candidate.method} ${candidate.path}"
                    )
                    lastFailure = failure

                    // Stop immediately on auth error; only fall back to next route on 404/405
                    if (response.code == 401 || response.code == 403) {
                        return@withContext failure
                    }
                    if (response.code != 404 && response.code != 405 && response.code != 501) {
                        return@withContext failure
                    }
                }
            } catch (e: IOException) {
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
                return@withContext CommandDispatchResult(
                    success = false,
                    httpCode = null,
                    methodUsed = candidate.method,
                    urlUsed = candidate.url,
                    latencyMs = elapsedMs,
                    message = "Error de red: ${e.localizedMessage ?: "Timeout / Sin conexión"}"
                )
            }
        }

        lastFailure ?: CommandDispatchResult(
            success = false,
            httpCode = null,
            methodUsed = "-",
            urlUsed = settings.baseUrl,
            latencyMs = 0L,
            message = "Ninguna ruta compatible respondió"
        )
    }

    private data class CandidateRequest(
        val method: String,
        val path: String,
        val url: String,
        val request: Request
    )

    private fun buildCandidateRequests(
        command: RemoteCommand,
        queryPayload: String?,
        settings: RemoteSettings
    ): List<CandidateRequest> {
        val candidates = mutableListOf<CandidateRequest>()
        val action = command.actionId

        fun addGet(path: String, extraQuery: Map<String, String> = emptyMap()) {
            val queryMap = buildMap {
                putAll(extraQuery)
                put("platform", settings.targetPlatform.id)
                if (!queryPayload.isNullOrBlank()) {
                    put("q", queryPayload)
                }
            }
            val url = buildUrl(settings, path, queryMap) ?: return
            val builder = Request.Builder().url(url).get()
            applyAuthHeaders(builder, settings.authToken)
            candidates += CandidateRequest("GET", path, url, builder.build())
        }

        fun addPost(path: String) {
            val url = buildUrl(settings, path, emptyMap()) ?: return
            val map = buildMap {
                put("command", action)
                put("action", action)
                put("platform", settings.targetPlatform.id)
                if (!queryPayload.isNullOrBlank()) {
                    put("query", queryPayload)
                    put("q", queryPayload)
                }
                if (settings.authToken.isNotBlank()) {
                    put("token", settings.authToken)
                }
            }
            val adapter = Moshi.Builder().build().adapter<Map<String, String>>(
                Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
            )
            val payload = adapter.toJson(map)
            val builder = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            applyAuthHeaders(builder, settings.authToken)
            candidates += CandidateRequest("POST", path, url, builder.build())
        }

        val allowGet = settings.httpMethodMode != HttpMethodMode.POST_ONLY
        val allowPost = settings.httpMethodMode != HttpMethodMode.GET_ONLY

        when (settings.protocolPreset) {
            ProtocolPreset.COMPRESSO_COMPAT -> {
                if (allowGet) {
                    addGet("/cmd/$action")
                    addGet(command.legacyGetPath)
                    addGet("/command", mapOf("c" to action))
                }
                if (allowPost) {
                    addPost("/command")
                    addPost("/cmd")
                }
            }
            ProtocolPreset.SIMPLE_GET_PATH -> {
                if (allowGet) addGet(command.legacyGetPath)
                if (allowPost) addPost("/command")
            }
            ProtocolPreset.QUERY_GET -> {
                if (allowGet) addGet("/command", mapOf("c" to action))
                if (allowPost) addPost("/command")
            }
            ProtocolPreset.JSON_POST -> {
                if (allowPost) addPost("/command")
                if (allowGet) addGet("/cmd/$action")
            }
            ProtocolPreset.CUSTOM -> {
                val resolvedPath = settings.customRouteTemplate
                    .replace("{cmd}", action)
                    .let { if (it.startsWith("/")) it else "/$it" }
                if (allowGet) addGet(resolvedPath)
                if (allowPost) addPost(resolvedPath)
            }
        }

        return candidates
    }

    private fun buildUrl(
        settings: RemoteSettings,
        path: String,
        extraQuery: Map<String, String>
    ): String? {
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        val base = (settings.baseUrl + normalizedPath).toHttpUrlOrNull() ?: return null
        val builder = base.newBuilder()
        extraQuery.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        if (settings.authToken.isNotBlank()) {
            builder.addQueryParameter("token", settings.authToken)
        }
        return builder.build().toString()
    }

    private fun applyAuthHeaders(builder: Request.Builder, token: String) {
        if (token.isNotBlank()) {
            builder.addHeader("Authorization", "Bearer $token")
            builder.addHeader("X-Auth-Token", token)
        }
    }
}
