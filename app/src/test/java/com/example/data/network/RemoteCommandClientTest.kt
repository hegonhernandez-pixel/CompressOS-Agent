package com.example.data.network

import com.example.domain.model.ConnectionStatus
import com.example.domain.model.HttpMethodMode
import com.example.domain.model.ProtocolPreset
import com.example.domain.model.RemoteCommand
import com.example.domain.model.RemoteSettings
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class RemoteCommandClientTest {

    private lateinit var server: HttpServer
    private var port: Int = 0
    private val receivedRequests = mutableListOf<String>()

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        port = server.address.port

        server.createContext("/status") { exchange ->
            val body = """{"status":"ok","service":"compresso"}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        server.createContext("/cmd/next") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization") ?: ""
            receivedRequests += "${exchange.requestMethod} ${exchange.requestURI.path} auth=$auth"
            val body = """{"ok":true}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        server.createContext("/command") { exchange ->
            val reqBody = exchange.requestBody.bufferedReader().readText()
            receivedRequests += "${exchange.requestMethod} ${exchange.requestURI.path} body=$reqBody"
            val body = """{"ok":true}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `ping and sendCommand succeed over local HTTP GET and POST`() = runTest {
        val client = RemoteCommandClient()
        val settings = RemoteSettings(
            hostIp = "127.0.0.1",
            port = port,
            authToken = "secret8899",
            protocolPreset = ProtocolPreset.COMPRESSO_COMPAT
        )

        val pingStatus = client.ping(settings)
        assertTrue(pingStatus is ConnectionStatus.Connected)

        val getResult = client.sendCommand(RemoteCommand.NEXT, null, settings)
        assertTrue(getResult.success)
        assertEquals("GET", getResult.methodUsed)
        assertTrue(receivedRequests.any { it.contains("GET /cmd/next") && it.contains("Bearer secret8899") })

        val postSettings = settings.copy(
            httpMethodMode = HttpMethodMode.POST_ONLY,
            protocolPreset = ProtocolPreset.JSON_POST
        )
        val postResult = client.sendCommand(RemoteCommand.PAUSE, null, postSettings)
        assertTrue(postResult.success)
        assertEquals("POST", postResult.methodUsed)
        assertTrue(receivedRequests.any { it.contains("POST /command") && it.contains("\"pause\"") })
    }
}
