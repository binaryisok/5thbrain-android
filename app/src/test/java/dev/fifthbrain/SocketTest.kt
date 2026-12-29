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
                }
        }
    }
}
