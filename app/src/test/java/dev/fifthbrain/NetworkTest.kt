package dev.fifthbrain

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.websocket.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import org.junit.Assert.*
import org.junit.Test

class NetworkTest {
    @Test
    fun rotatesOnceAndReplaysSameWorksheet() = runBlocking {
        val expired = UUID.randomUUID().toString()
        val next = UUID.randomUUID().toString()
        val key = UUID.randomUUID().toString()
        val id = UUID.randomUUID().toString()
        var calls = 0
        val engine = MockEngine { req ->
            calls++
            if (calls == 2) {
                assertEquals("/v1/auth/refresh", req.url.encodedPath)
                respond("""{"access_token":"$next","refresh_token":"${UUID.randomUUID()}"}""")
            } else {
                assertEquals(HttpMethod.Post, req.method)
                assertEquals("/v1/jobs", req.url.encodedPath)
                assertEquals(key, req.headers["idempotency-key"])
                assertEquals(
                    """{"kind":"worksheet","topic":"Force","question_count":3}""",
                    req.body.toByteArray().decodeToString(),
                )
                assertEquals(
                    "Bearer ${if(calls==1) expired else next}",
                    req.headers[HttpHeaders.Authorization],
                )
                if (calls == 1)
                    respond(
                        """{"code":"UNAUTHORIZED","message":"expired","request_id":"$id","details":{}}""",
                        HttpStatusCode.Unauthorized,
                    )
                else
                    respond(
                        """{"id":"$id","kind":"worksheet","status":"queued"}""",
                        HttpStatusCode.Accepted,
                    )
            }
        }
        HttpClient(engine).use {
            val session =
                Session(
                    Backend(it, "https://example.invalid"),
                    LoginResponse(expired, UUID.randomUUID().toString()),
                )
            assertEquals(
                id,
                session
                    .call {
                        createJob(
                            it,
                            key,
                            CreateJobRequest(CreateJobRequestKind.worksheet, "Force", 3),
                        )
                    }
                    .id,
            )
            assertEquals(3, calls)
        }
    }

    @Test
    fun authBeforeAnyTrafficEvenOnResume() = runBlocking {
        withTimeout(5000) {
            val token = UUID.randomUUID().toString()
            val socket = TutorSocket()
            val id = UUID.randomUUID().toString()
            val questions = Channel<Question>(1)
            questions.send(TextTurn("Force", id))
            var output = ""
            repeat(2) { round ->
                val input = Channel<Frame>()
                val sent = Channel<String>(10)
                val job = launch {
                    socket.exchange(
                        token,
                        input,
                        { sent.send((it as Frame.Text).readText()) },
                        questions,
                    ) {
                        if (it is Delta) output += it.data
                    }
                }
                val cursor = if (round == 0) "" else ""","last_event_id":7"""
                assertEquals(
                    """{"type":"auth","access_token":"$token","conversation_id":"${socket.conversation}"$cursor}""",
                    sent.receive(),
                )
                yield()
                assertTrue(sent.tryReceive().isFailure)
                input.send(
                    Frame.Text("""{"type":"ready","conversation_id":"${socket.conversation}"}""")
                )
                assertEquals(
                    """{"type":"text","text":"Force","client_message_id":"$id"}""",
                    sent.receive(),
                )
                input.send(
                    Frame.Text(
                        """{"type":"delta","client_message_id":"$id","event_id":7,"data":"x"}"""
                    )
                )
                if (round == 1) {
                    questions.send(VoiceTurn("AAE=", "v"))
                    input.send(
                        Frame.Text("""{"type":"done","client_message_id":"$id","event_id":8}""")
                    )
                    assertEquals(
                        """{"type":"voice","audio":"AAE=","client_message_id":"v"}""",
                        sent.receive(),
                    )
                }
                input.close()
                job.join()
            }
            assertEquals("x", output)
        }
    }
}
