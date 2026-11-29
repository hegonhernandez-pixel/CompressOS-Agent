package com.example.data.network

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.Routing
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Servidor HTTP local embebido con Ktor CIO en el puerto 8899.
 * Expone más de 25 rutas GET/POST para control remoto de YouTube, Facebook y navegador,
 * detecta clientes conectados en la red y mantiene una cola de eventos (/poll) para receptores.
 */
class KtorLocalServer(
    private val onIncomingCommand: (IncomingKtorCommand) -> Unit = {}
) {
    private val moshi = Moshi.Builder().build()
    private val anyMapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private var serverEngine: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null
    private var activeToken: String = ""
    private var activePort: Int = 8899

    private val clientRegistry = ConcurrentHashMap<String, DetectedNetworkClient>()
    private val eventQueue = ConcurrentLinkedDeque<QueuedRemoteEvent>()
    private val eventSeq = AtomicLong(1L)
    private val requestCounter = AtomicInteger(0)

    private val _connectedClients = MutableStateFlow<List<DetectedNetworkClient>>(emptyList())
    val connectedClients: StateFlow<List<DetectedNetworkClient>> = _connectedClients.asStateFlow()

    private val _totalRequests = MutableStateFlow(0)
    val totalRequests: StateFlow<Int> = _totalRequests.asStateFlow()

    val registeredRoutes: List<RegisteredServerRoute> = buildRouteCatalog()

    fun start(port: Int = 8899, authToken: String = "") {
        stop()
        activePort = port
        activeToken = authToken.trim()

        val engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            install(CORS) {
                anyHost()
                allowMethod(HttpMethod.Get)
                allowMethod(HttpMethod.Post)
                allowMethod(HttpMethod.Options)
                allowHeader(HttpHeaders.ContentType)
                allowHeader(HttpHeaders.Authorization)
                allowHeader("X-Auth-Token")
            }
            routing {
                configureRoutes()
            }
        }
        engine.start(wait = false)
        serverEngine = engine
    }

    fun stop() {
        runCatching { serverEngine?.stop(300, 800) }
        serverEngine = null
    }

    fun enqueueLocalAction(
        command: RemoteCommand,
        platform: TargetPlatform,
        query: String? = null,
        sourceIp: String = "127.0.0.1"
    ) {
        val evt = QueuedRemoteEvent(
            seq = eventSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            command = command.actionId,
            platform = platform.id,
            query = query,
            sourceIp = sourceIp
        )
        eventQueue.addFirst(evt)
        while (eventQueue.size > 100) {
            eventQueue.removeLast()
        }
    }

    private fun Routing.configureRoutes() {
        // 1. Web control UI
        get("/") {
            trackClient(call, "/", "auto")
            call.respondText(EMBEDDED_CONTROL_HTML, ContentType.Text.Html)
        }

        // 2. Diagnostics, routes, clients, and polling
        get("/status") {
            trackClient(call, "/status", "auto")
            respondJson(
                call,
                HttpStatusCode.OK,
                mapOf(
                    "status" to "ok",
                    "engine" to "ktor-cio",
                    "port" to activePort,
                    "routesCount" to registeredRoutes.size,
                    "clientsCount" to clientRegistry.size,
                    "totalRequests" to requestCounter.get()
                )
            )
        }

        get("/health") {
            trackClient(call, "/health", "auto")
            respondJson(call, HttpStatusCode.OK, mapOf("healthy" to true, "port" to activePort))
        }

        get("/routes") {
            trackClient(call, "/routes", "auto")
            val routeMaps = registeredRoutes.map {
                mapOf(
                    "method" to it.method,
                    "path" to it.path,
                    "description" to it.description,
                    "category" to it.category
                )
            }
            respondJson(call, HttpStatusCode.OK, mapOf("count" to routeMaps.size, "routes" to routeMaps))
        }

        get("/clients") {
            trackClient(call, "/clients", "auto")
            val list = clientRegistry.values
                .sortedByDescending { it.lastSeenMs }
                .map {
                    mapOf(
                        "ip" to it.ipAddress,
                        "userAgent" to it.userAgent,
                        "lastRoute" to it.lastRoute,
                        "platform" to it.platform,
                        "lastSeenMs" to it.lastSeenMs,
                        "requestCount" to it.requestCount
                    )
                }
            respondJson(call, HttpStatusCode.OK, mapOf("count" to list.size, "clients" to list))
        }

        get("/poll") {
            trackClient(call, "/poll", "auto")
            if (!isAuthorized(call, null)) {
                respondJson(call, HttpStatusCode.Unauthorized, mapOf("ok" to false, "error" to "Unauthorized"))
                return@get
            }
            val since = call.request.queryParameters["since"]?.toLongOrNull() ?: 0L
            val items = eventQueue
                .filter { it.seq > since }
                .sortedBy { it.seq }
                .map {
                    mapOf(
                        "seq" to it.seq,
                        "timestampMs" to it.timestampMs,
                        "command" to it.command,
                        "platform" to it.platform,
                        "query" to it.query,
                        "sourceIp" to it.sourceIp
                    )
                }
            respondJson(call, HttpStatusCode.OK, mapOf("ok" to true, "events" to items))
        }

        // 3. Generic /cmd/{action}, /command, /youtube/{action}, /facebook/{action}
        get("/cmd/{action}") {
            val action = call.parameters["action"].orEmpty()
            handleCommandCall(call, action, explicitPlatform = null, bodyMap = null)
        }
        post("/cmd/{action}") {
            val action = call.parameters["action"].orEmpty()
            val body = parseBodyMap(call)
            handleCommandCall(call, action, explicitPlatform = null, bodyMap = body)
        }

        get("/youtube/{action}") {
            val action = call.parameters["action"].orEmpty()
            handleCommandCall(call, action, explicitPlatform = TargetPlatform.YOUTUBE, bodyMap = null)
        }
        post("/youtube/{action}") {
            val action = call.parameters["action"].orEmpty()
            val body = parseBodyMap(call)
            handleCommandCall(call, action, explicitPlatform = TargetPlatform.YOUTUBE, bodyMap = body)
        }

        get("/facebook/{action}") {
            val action = call.parameters["action"].orEmpty()
            handleCommandCall(call, action, explicitPlatform = TargetPlatform.FACEBOOK, bodyMap = null)
        }
        post("/facebook/{action}") {
            val action = call.parameters["action"].orEmpty()
            val body = parseBodyMap(call)
            handleCommandCall(call, action, explicitPlatform = TargetPlatform.FACEBOOK, bodyMap = body)
        }

        get("/command") {
            val action = call.request.queryParameters["c"]
                ?: call.request.queryParameters["command"]
                ?: call.request.queryParameters["action"]
                ?: ""
            handleCommandCall(call, action, explicitPlatform = null, bodyMap = null)
        }
        post("/command") {
            val body = parseBodyMap(call)
            val action = (body["command"] ?: body["action"] ?: "").toString()
            handleCommandCall(call, action, explicitPlatform = null, bodyMap = body)
        }

        // 4. 26 explicit direct command routes (GET + POST) for legacy & direct clients
        RemoteCommand.entries
            .filter { !it.isLocalOnly }
            .forEach { cmd ->
                get(cmd.legacyGetPath) {
                    handleCommandCall(call, cmd.actionId, explicitPlatform = null, bodyMap = null)
                }
                post(cmd.legacyGetPath) {
                    val body = parseBodyMap(call)
                    handleCommandCall(call, cmd.actionId, explicitPlatform = null, bodyMap = body)
                }
            }
    }

    private suspend fun handleCommandCall(
        call: ApplicationCall,
        rawAction: String,
        explicitPlatform: TargetPlatform?,
        bodyMap: Map<String, Any?>?
    ) {
        val platformStr = explicitPlatform?.id
            ?: bodyMap?.get("platform")?.toString()
            ?: call.request.queryParameters["platform"]
            ?: "auto"

        val clientIp = trackClient(call, call.request.path(), platformStr)

        if (!isAuthorized(call, bodyMap?.get("token")?.toString())) {
            respondJson(call, HttpStatusCode.Unauthorized, mapOf("ok" to false, "error" to "Unauthorized"))
            return
        }

        val command = RemoteCommand.fromActionId(rawAction)
        if (command == null || command.isLocalOnly) {
            respondJson(
                call,
                HttpStatusCode.NotFound,
                mapOf("ok" to false, "error" to "Acción no soportada: $rawAction")
            )
            return
        }

        val platform = explicitPlatform
            ?: TargetPlatform.entries.firstOrNull { it.id.equals(platformStr, ignoreCase = true) }
            ?: TargetPlatform.AUTO

        val queryPayload = (bodyMap?.get("query") ?: bodyMap?.get("q"))?.toString()
            ?: call.request.queryParameters["q"]
            ?: call.request.queryParameters["query"]

        enqueueLocalAction(command, platform, queryPayload, clientIp)

        onIncomingCommand(
            IncomingKtorCommand(
                command = command,
                platform = platform,
                queryPayload = queryPayload?.takeIf { it.isNotBlank() },
                clientIp = clientIp,
                routePath = call.request.path()
            )
        )

        respondJson(
            call,
            HttpStatusCode.OK,
            mapOf(
                "ok" to true,
                "command" to command.actionId,
                "platform" to platform.id,
                "query" to (queryPayload ?: ""),
                "clientIp" to clientIp,
                "route" to call.request.path()
            )
        )
    }

    private suspend fun parseBodyMap(call: ApplicationCall): Map<String, Any?> {
        val raw = runCatching { call.receiveText() }.getOrDefault("")
        if (raw.isBlank()) return emptyMap()
        return runCatching { anyMapAdapter.fromJson(raw) }.getOrNull().orEmpty()
    }

    private fun isAuthorized(call: ApplicationCall, bodyToken: String?): Boolean {
        if (activeToken.isBlank()) return true
        val bearer = call.request.header(HttpHeaders.Authorization)
            ?.removePrefix("Bearer ")
            ?.trim()
        val xAuth = call.request.header("X-Auth-Token")?.trim()
        val qToken = call.request.queryParameters["token"]?.trim()
        return activeToken in listOfNotNull(bearer, xAuth, qToken, bodyToken?.trim())
    }

    private fun trackClient(call: ApplicationCall, route: String, platform: String): String {
        val ip = call.request.origin.remoteHost.ifBlank { "127.0.0.1" }
        val ua = call.request.header(HttpHeaders.UserAgent)
            ?.take(64)
            ?.ifBlank { "Cliente HTTP" }
            ?: "Cliente HTTP"
        val now = System.currentTimeMillis()
        requestCounter.incrementAndGet()
        _totalRequests.value = requestCounter.get()

        clientRegistry.compute(ip) { _, prev ->
            DetectedNetworkClient(
                ipAddress = ip,
                userAgent = ua,
                lastRoute = route,
                platform = platform,
                lastSeenMs = now,
                requestCount = (prev?.requestCount ?: 0) + 1
            )
        }
        _connectedClients.update {
            clientRegistry.values.sortedByDescending { it.lastSeenMs }
        }
        return ip
    }

    private suspend fun respondJson(call: ApplicationCall, status: HttpStatusCode, payload: Map<String, Any?>) {
        val json = anyMapAdapter.toJson(payload)
        call.respondText(json, ContentType.Application.Json, status)
    }

    private fun buildRouteCatalog(): List<RegisteredServerRoute> {
        val list = mutableListOf(
            RegisteredServerRoute("GET", "/", "Panel web control.html embebido", "Sistema"),
            RegisteredServerRoute("GET", "/status", "Estado del servidor Ktor y conteos", "Sistema"),
            RegisteredServerRoute("GET", "/health", "Comprobación rápida de salud", "Sistema"),
            RegisteredServerRoute("GET", "/routes", "Listado completo de rutas activas", "Sistema"),
            RegisteredServerRoute("GET", "/clients", "Clientes detectados en la red", "Sistema"),
            RegisteredServerRoute("GET", "/poll", "Cola de eventos en tiempo real", "Sistema"),
            RegisteredServerRoute("GET/POST", "/cmd/{action}", "Ruta canónica de comandos", "General"),
            RegisteredServerRoute("GET/POST", "/command", "Compatibilidad GET ?c= y POST JSON", "General"),
            RegisteredServerRoute("GET/POST", "/youtube/{action}", "Control directo para YouTube", "YouTube"),
            RegisteredServerRoute("GET/POST", "/facebook/{action}", "Control directo para Facebook", "Facebook")
        )
        RemoteCommand.entries
            .filter { !it.isLocalOnly }
            .forEach { cmd ->
                list += RegisteredServerRoute(
                    method = "GET/POST",
                    path = cmd.legacyGetPath,
                    description = cmd.displayName,
                    category = when (cmd) {
                        RemoteCommand.NEXT_PLAYLIST, RemoteCommand.PREV_PLAYLIST,
                        RemoteCommand.THEATER_MODE, RemoteCommand.CAPTIONS -> "YouTube / Video"
                        RemoteCommand.SCROLL_DOWN, RemoteCommand.SCROLL_UP -> "Facebook / Reels"
                        RemoteCommand.SEARCH, RemoteCommand.OPEN_YOUTUBE,
                        RemoteCommand.OPEN_FACEBOOK, RemoteCommand.BROWSER_BACK,
                        RemoteCommand.RELOAD_PAGE, RemoteCommand.CLOSE_TAB -> "Navegador"
                        else -> "Multimedia"
                    }
                )
            }
        return list
    }

    companion object {
        private const val EMBEDDED_CONTROL_HTML = """<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Compresso Ktor Remote · 8899</title>
  <style>
    body{margin:0;font-family:system-ui,sans-serif;background:#0b111a;color:#eaf2f8;display:flex;justify-content:center;padding:16px}
    .wrap{width:100%;max-width:540px;display:flex;flex-direction:column;gap:12px}
    .card{background:#141e2b;border:1px solid #293b52;border-radius:16px;padding:16px}
    .grid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px}
    button{min-height:48px;border-radius:12px;border:1px solid #2f435d;background:#1e2d3f;color:#eaf2f8;font-weight:600;cursor:pointer}
    button.pri{background:#003b46;border-color:#00e5ff;color:#a8f5ff}
    pre{font-size:12px;color:#00e5ff;white-space:pre-wrap}
  </style>
</head>
<body>
  <div class="wrap">
    <div class="card">
      <h2 style="margin:0 0 6px 0">Compresso Voice · Ktor 8899</h2>
      <div class="grid">
        <button onclick="send('previous')">Anterior</button>
        <button class="pri" onclick="send('next')">Siguiente</button>
        <button class="pri" onclick="send('play')">Reproducir</button>
        <button onclick="send('pause')">Pausar</button>
        <button onclick="send('volume_down')">Bajar Vol</button>
        <button onclick="send('volume_up')">Subir Vol</button>
        <button onclick="send('mute')">Silencio</button>
        <button onclick="send('fullscreen')">Pantalla Comp.</button>
        <button onclick="send('theater_mode')">Modo Cine</button>
        <button onclick="send('captions')">Subtítulos</button>
        <button onclick="send('next_playlist')">Siguiente Lista</button>
        <button onclick="send('like_video')">Me Gusta</button>
      </div>
      <pre id="out">Listo en Ktor :8899</pre>
    </div>
  </div>
  <script>
    async function send(c){
      const r=await fetch('/command',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({command:c})});
      document.getElementById('out').textContent=await r.text();
    }
  </script>
</body>
</html>"""
    }
}
