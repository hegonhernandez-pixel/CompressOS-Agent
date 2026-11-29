package com.compresso.tvreceiver

import android.app.Service
import android.content.Intent
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket

/**
 * Lightweight local WiFi HTTP receiver (port 8899) for Android TV / TV Box.
 * Accepts GET /cmd/<action>, GET /<action>, GET /command?c=<action>, and POST /command.
 */
class TvHttpServerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            runCatching {
                val ss = ServerSocket(8899)
                serverSocket = ss
                while (!ss.isClosed) {
                    val client = ss.accept()
                    launch { handleClient(client) }
                }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return

            val method = parts[0]
            val fullPath = parts[1]
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            val bodyText = if (contentLength > 0) {
                val buf = CharArray(contentLength)
                val read = reader.read(buf, 0, contentLength)
                if (read > 0) String(buf, 0, read) else ""
            } else {
                ""
            }

            val pathOnly = fullPath.substringBefore("?")
            val cmd = when {
                pathOnly == "/status" || pathOnly == "/health" -> {
                    writeJson(s, 200, """{"status":"ok","device":"android_tv"}""")
                    return
                }
                method == "POST" && bodyText.isNotBlank() -> {
                    runCatching { JSONObject(bodyText).optString("command") }.getOrDefault("")
                }
                pathOnly.startsWith("/cmd/") -> pathOnly.removePrefix("/cmd/").trim('/')
                pathOnly == "/command" -> fullPath.substringAfter("c=", "").substringBefore("&")
                else -> pathOnly.trim('/')
            }

            val ok = TvAccessibilityService.executeCommand(applicationContext, cmd)
            if (ok) {
                writeJson(s, 200, """{"ok":true,"command":"$cmd"}""")
            } else {
                writeJson(s, 404, """{"ok":false,"error":"Unsupported command"}""")
            }
        }
    }

    private fun writeJson(socket: Socket, code: Int, json: String) {
        val bytes = json.toByteArray()
        val header = "HTTP/1.1 $code OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(header.toByteArray())
            write(bytes)
            flush()
        }
    }

    override fun onDestroy() {
        runCatching { serverSocket?.close() }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
