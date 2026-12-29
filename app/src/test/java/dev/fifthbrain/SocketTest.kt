package dev.fifthbrain

import io.ktor.client.*
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import okhttp3.*
import okhttp3.mockwebserver.*
import okhttp3.tls.*
import org.junit.Assert.*
import org.junit.Test

class SocketTest {
    @Test
    fun drainReconnectsWithCursorAndRetriesOnlyPendingTurn() = runBlocking {
        val socket = TutorSocket()
        val token = UUID.randomUUID().toString()
        val rounds = List(2) { mutableListOf<String>() }
        MockWebServer().use { server ->
            rounds.forEachIndexed { index, received ->
                val listener =
                    object : WebSocketListener() {
                        override fun onMessage(webSocket: WebSocket, text: String) {
                            received.add(text)
                            if (received.size == 1) {
                                webSocket.send(
                                    """{"type":"ready","conversation_id":"${socket.conversation}"}"""
                                )
                                return
                            }
                            webSocket.send(
                                """{"type":"delta","event_id":7,"client_message_id":"turn","data":"first"}"""
                            )
                            if (index == 0) {
                                webSocket.send("""{"type":"drain"}""")
                            } else {
                                webSocket.send(
                                    """{"type":"done","event_id":8,"client_message_id":"turn"}"""
                                )
                            }
                            webSocket.close(1000, null)
                        }
                    }
                server.enqueue(MockResponse().withWebSocketUpgrade(listener))
            }
            server.start()
            HttpClient(OkHttp) { install(WebSockets) }
                .use { http ->
                    val api = Backend(http, "http://localhost:${server.port}")
                    val session = Session(api, LoginResponse(token, UUID.randomUUID().toString()))
                    val questions = Channel<Question>(1)
                    questions.send(TextTurn("Force", "turn"))
                    val ids = mutableListOf<Long>()
                    withTimeout(10000) {
                        socket.connection(http, session).stream(questions) {
                            ids += (it as Event).event_id
                        }
                    }
                    assertEquals(listOf(7L, 8L), ids)
                    rounds.forEachIndexed { index, received ->
                        val cursor = if (index == 0) "" else ""","last_event_id":7"""
                        assertEquals(
                            listOf(
                                """{"type":"auth","access_token":"$token","conversation_id":"${socket.conversation}"$cursor}""",
                                """{"type":"text","text":"Force","client_message_id":"turn"}""",
                            ),
                            received,
                        )
                    }
                }
        }
    }

    @Test
    fun authIsFirstOnSecureUpgrade() = runBlocking {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val serverKeys = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        val received = mutableListOf<String>()
        val socket = TutorSocket()
        val token = UUID.randomUUID().toString()
        MockWebServer().use { server ->
            server.useHttps(serverKeys.sslSocketFactory(), false)
            server.enqueue(
                MockResponse()
                    .withWebSocketUpgrade(
                        object : WebSocketListener() {
                            override fun onMessage(webSocket: WebSocket, text: String) {
                                received.add(text)
                                if (received.size == 1) {
                                    webSocket.send(
                                        """{"type":"ready","conversation_id":"${socket.conversation}"}"""
                                    )
                                } else {
                                    webSocket.send(
                                        """{"type":"done","event_id":1,"client_message_id":"turn"}"""
                                    )
                                    webSocket.close(1000, null)
                                }
                            }
                        }
                    )
            )
            server.start()
            HttpClient(OkHttp) {
                    engine {
                        config { sslSocketFactory(trust.sslSocketFactory(), trust.trustManager) }
                    }
                    install(WebSockets)
                }
                .use { http ->
                    val api = Backend(http, "https://localhost:${server.port}")
                    val session = Session(api, LoginResponse(token, UUID.randomUUID().toString()))
                    val questions = Channel<Question>(1)
                    questions.send(TextTurn("Force", "turn"))
                    val events = mutableListOf<Reply>()
                    withTimeout(10000) {
                        socket.connection(http, session).stream(questions) { events += it }
                    }
                    assertEquals("/v1/tutor", server.takeRequest().path)
                    assertEquals(
                        """{"type":"auth","access_token":"$token","conversation_id":"${socket.conversation}"}""",
                        received.first(),
                    )
                    assertEquals(2, received.size)
                    assertTrue(events.single() is Done)

                    val id = UUID.randomUUID().toString()
                    val first = CompletableDeferred<String>()
                    server.enqueue(
                        MockResponse()
                            .setBody(
                                """{"ws_url":"wss://localhost:${server.port}/v1/tutor/ws","subprotocol":"jee-tutor.v2","protocol_version":2,"heartbeat_interval_ms":20000,"auth_timeout_ms":5000,"max_frame_bytes":262144}"""
                            )
                    )
                    server.enqueue(
                        MockResponse()
                            .withWebSocketUpgrade(
                                object : WebSocketListener() {
                                    override fun onClosing(
                                        webSocket: WebSocket,
                                        code: Int,
                                        reason: String,
                                    ) {
                                        webSocket.close(1000, null)
                                    }

                                    override fun onMessage(webSocket: WebSocket, text: String) {
                                        first.complete(text)
                                        webSocket.send(
                                            """{"type":"auth_ok","connection_id":"$id","session_id":"$id","user_id":"$id","heartbeat_interval_ms":20000,"last_event_id":0,"resumed":false}"""
                                        )
                                    }
                                }
                            )
                            .setHeader("Sec-WebSocket-Protocol", "jee-tutor.v2")
                    )
                    val live =
                        LiveTutor(StudyClient(http, "https://localhost:${server.port}", token))
                    questions.send(
                        TextTurn("Queued before authentication", UUID.randomUUID().toString())
                    )
                    val job = launch { live.stream(questions) {} }
                    val frame = withTimeout(10000) { first.await() }
                    assertEquals("/v1/tutor/connection", server.takeRequest().path)
                    val upgrade = server.takeRequest()
                    assertEquals("/v1/tutor/ws", upgrade.path)
                    assertEquals("jee-tutor.v2", upgrade.getHeader("Sec-WebSocket-Protocol"))
                    val auth =
                        kotlinx.serialization.json.Json.decodeFromString<Wire>(frame) as V2WsAuth
                    assertTrue(auth.token == token)
                    assertEquals(2, auth.protocol_version)
                    job.cancelAndJoin()
                }
        }
    }
}
