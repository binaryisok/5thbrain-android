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
            val auth = Frame.Text(UUID.randomUUID().toString())
            val resume = Frame.Text(UUID.randomUUID().toString())
            val protocol =
                object : TutorProtocol<Int> {
                    override fun auth() = auth

                    override suspend fun authenticate(incoming: ReceiveChannel<Frame>) {
                        incoming.receive()
                    }

                    override fun resume(after: Int): Frame {
                        assertEquals(7, after)
                        return resume
                    }

                    override fun question(value: Question) =
                        Frame.Text(value.clientMessageId.toString())

                    override suspend fun heartbeat(send: suspend (Frame) -> Unit) =
                        awaitCancellation()

                    override fun decode(frame: Frame) = TutorUpdate(7, "x", null)
                }
            val socket = TutorSocket(protocol)
            val q = Question("Force")
            val questions = Channel<Question>(1)
            questions.send(q)
            var output = ""
            repeat(2) { round ->
                val input = Channel<Frame>()
                val sent = Channel<Frame>(10)
                val job = launch {
                    socket.exchange(input, { sent.send(it) }, questions) { output += it }
                }
                assertSame(auth, sent.receive())
                yield()
                assertTrue(sent.tryReceive().isFailure)
                input.send(Frame.Text(""))
                if (round == 1) assertSame(resume, sent.receive())
                assertEquals(
                    q.clientMessageId.toString(),
                    (sent.receive() as Frame.Text).readText(),
                )
                if (round == 0) input.send(Frame.Text(""))
                input.close()
                job.join()
            }
            assertEquals("x", output)
        }
    }
}
