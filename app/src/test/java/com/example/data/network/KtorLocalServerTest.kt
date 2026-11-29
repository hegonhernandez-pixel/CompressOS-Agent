package com.example.data.network

import com.example.domain.model.RemoteCommand
import com.example.domain.model.TargetPlatform
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList

class KtorLocalServerTest {

    private lateinit var server: KtorLocalServer
    private lateinit var client: HttpClient
    private val receivedCommands = CopyOnWriteArrayList<IncomingKtorCommand>()
    private var port: Int = 0

    @Before
    fun setup() {
        port = ServerSocket(0).use { it.localPort }
        server = KtorLocalServer { incoming ->
            receivedCommands.add(incoming)
        }
        client = HttpClient(CIO)
    }

    @After
    fun tearDown() {
        if (::client.isInitialized) client.close()
        if (::server.isInitialized) server.stop()
    }

    @Test
    fun `ktor server exposes status routes clients poll and executes youtube facebook commands`() = runBlocking {
        server.start(port = port, authToken = "")
        val baseUrl = "http://127.0.0.1:$port"

        val statusResp = client.get("$baseUrl/status")
        assertEquals(HttpStatusCode.OK, statusResp.status)
        assertTrue(statusResp.bodyAsText().contains("ktor-cio"))

        val routesResp = client.get("$baseUrl/routes")
        assertEquals(HttpStatusCode.OK, routesResp.status)
        assertTrue(server.registeredRoutes.size >= 30)
        assertTrue(routesResp.bodyAsText().contains("/youtube/{action}"))
        assertTrue(routesResp.bodyAsText().contains("/facebook/{action}"))

        val pauseResp = client.get("$baseUrl/cmd/pause")
        assertEquals(HttpStatusCode.OK, pauseResp.status)

        val ytNextResp = client.get("$baseUrl/youtube/next")
        assertEquals(HttpStatusCode.OK, ytNextResp.status)

        val fbScrollResp = client.get("$baseUrl/facebook/scroll_down")
        assertEquals(HttpStatusCode.OK, fbScrollResp.status)

        val postCmdResp = client.post("$baseUrl/command") {
            contentType(ContentType.Application.Json)
            setBody("""{"command":"play","platform":"youtube"}""")
        }
        assertEquals(HttpStatusCode.OK, postCmdResp.status)

        assertEquals(4, receivedCommands.size)
        assertEquals(RemoteCommand.PAUSE, receivedCommands[0].command)
        assertEquals(RemoteCommand.NEXT, receivedCommands[1].command)
        assertEquals(TargetPlatform.YOUTUBE, receivedCommands[1].platform)
        assertEquals(RemoteCommand.SCROLL_DOWN, receivedCommands[2].command)
        assertEquals(TargetPlatform.FACEBOOK, receivedCommands[2].platform)
        assertEquals(RemoteCommand.PLAY, receivedCommands[3].command)

        val pollResp = client.get("$baseUrl/poll?since=0")
        assertEquals(HttpStatusCode.OK, pollResp.status)
        val pollBody = pollResp.bodyAsText()
        assertTrue(pollBody.contains("pause"))
        assertTrue(pollBody.contains("scroll_down"))

        val clientsResp = client.get("$baseUrl/clients")
        assertEquals(HttpStatusCode.OK, clientsResp.status)
        assertTrue(server.connectedClients.value.isNotEmpty())
        val clientsBody = clientsResp.bodyAsText()
        assertTrue(clientsBody.contains(server.connectedClients.value.first().ipAddress))
        assertTrue(clientsBody.contains("/clients"))

        val discovered = LanClientScanner().probeHost("127.0.0.1", port, isSelf = true)
        assertTrue(discovered != null && discovered.isCompressoServer)
        assertTrue(discovered!!.detectedRoutes.contains("/youtube/{action}"))
    }

    @Test
    fun `ktor server enforces optional bearer token authorization`() = runBlocking {
        server.start(port = port, authToken = "secreto-lan")
        val baseUrl = "http://127.0.0.1:$port"

        val unauthorized = client.get("$baseUrl/cmd/pause")
        assertEquals(HttpStatusCode.Unauthorized, unauthorized.status)

        val authorized = client.get("$baseUrl/cmd/pause") {
            header(HttpHeaders.Authorization, "Bearer secreto-lan")
        }
        assertEquals(HttpStatusCode.OK, authorized.status)
    }
}
