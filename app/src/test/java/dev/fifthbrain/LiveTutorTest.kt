package dev.fifthbrain

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.websocket.*
import java.util.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LiveTutorTest {
    @Test
    fun authReplayHeartbeatAndVoice() = runBlocking {
        withTimeout(5000) {
            val token = UUID.randomUUID().toString()
            val id = UUID.randomUUID().toString()
            val session = UUID.randomUUID().toString()
            val questions = Channel<Question>(1)
            questions.send(TextTurn("Force", id))
            HttpClient(MockEngine { error("unexpected request") }).use { http ->
                val live = LiveTutor(StudyClient(http, "https://example.invalid", token))
                val deltas = mutableListOf<String>()
                repeat(2) { round ->
                    val input = Channel<Frame>()
                    val sent = Channel<String>(10)
                    val reader = launch {
                        live.exchange(
                            input,
                            { sent.send((it as Frame.Text).readText()) },
                            questions,
                            { if (it is Delta) deltas += it.data },
                        )
                    }
                    val auth = Json.parseToJsonElement(sent.receive()).jsonObject
                    assertEquals("auth", auth.getValue("type").jsonPrimitive.content)
                    assertEquals(token, auth.getValue("token").jsonPrimitive.content)
                    assertEquals(2, auth.getValue("protocol_version").jsonPrimitive.int)
                    assertEquals(
                        "android",
                        auth
                            .getValue("client")
                            .jsonObject
                            .getValue("platform")
                            .jsonPrimitive
                            .content,
                    )
                    if (round == 0) assertFalse(auth.containsKey("session_id"))
                    else {
                        assertEquals(session, auth.getValue("session_id").jsonPrimitive.content)
                        assertEquals(4000000000L, auth.getValue("last_event_id").jsonPrimitive.long)
                    }
                    yield()
                    assertTrue(sent.tryReceive().isFailure)
                    input.send(
                        Frame.Text(
                            """{"type":"auth_ok","connection_id":"$id","session_id":"$session","user_id":"$id","heartbeat_interval_ms":20000,"last_event_id":4000000000,"resumed":${round==1}}"""
                        )
                    )
                    if (round == 1) {
                        input.send(Frame.Text("""{"type":"ping","nonce":"abc"}"""))
                        assertEquals("""{"type":"pong","nonce":"abc"}""", sent.receive())
                        input.send(
                            Frame.Text(
                                """{"type":"resume_complete","replayed":0,"last_event_id":4000000000}"""
                            )
                        )
                    }
                    assertEquals(
                        """{"type":"text","client_message_id":"$id","text":"Force"}""",
                        sent.receive(),
                    )
                    input.send(
                        Frame.Text(
                            """{"type":"message_delta","message_id":"$id","delta":"ma","event_id":4000000000}"""
                        )
                    )
                    if (round == 1) {
                        input.send(
                            Frame.Text(
                                """{"type":"ack","client_message_id":"$id","status":"duplicate"}"""
                            )
                        )
                        questions.send(
                            VoiceTurn(Base64.getEncoder().encodeToString(ByteArray(80000)), session)
                        )
                        assertTrue(Json.decodeFromString<Wire>(sent.receive()) is V2WsVoiceMode)
                        val chunks =
                            List(2) {
                                Json.decodeFromString<Wire>(sent.receive()) as V2WsAudioUtterance
                            }
                        assertEquals(listOf(0, 1), chunks.map { it.seq })
                        assertEquals(listOf(false, true), chunks.map { it.final })
                        assertEquals(1, chunks.map { it.utterance_id }.distinct().size)
                        assertTrue(
                            chunks.all {
                                it.client_message_id == session &&
                                    Base64.getDecoder().decode(it.audio_b64).size <= 65536
                            }
                        )
                    }
                    input.close()
                    reader.join()
                }
                assertEquals(listOf("ma"), deltas)
            }
        }
    }
}
