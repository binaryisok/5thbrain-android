package dev.fifthbrain

import io.ktor.client.plugins.websocket.*
import io.ktor.client.request.*
import io.ktor.websocket.*
import java.io.IOException
import java.util.*
import kotlin.random.Random
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.selects.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*

class VoiceChunk(val encoded: String, val codec: String, val last: Boolean) : Reply

class FinalText(val text: String) : Reply

private class StopStream : Exception()

private fun uuid() = UUID.randomUUID().toString()

private fun JsonObject.parts() =
    getValue("parts")
        .jsonArray
        .mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
        .joinToString("\n")

class LiveTutor(private val client: StudyClient) : TutorConnection {
    private var session: String? = null
    private var cursor = 0L
    private val outbox = linkedMapOf<String, List<Wire>>()
    private var voice = false

    override suspend fun stream(questions: ReceiveChannel<Question>, emit: (Reply) -> Unit) {
        val config = client.getTutorConnection()
        require(
            config.protocol_version == 2 &&
                config.subprotocol == "jee-tutor.v2" &&
                config.ws_url.startsWith("wss://")
        )
        var backoff = 500L
        while (true) {
            val start = System.nanoTime()
            try {
                client.http.webSocket(
                    config.ws_url,
                    { header("Sec-WebSocket-Protocol", config.subprotocol) },
                ) {
                    exchange(incoming, { send(it) }, questions, emit, config.max_frame_bytes)
                    when (closeReason.await()?.code?.toInt()) {
                        1000,
                        1009,
                        4401,
                        4403,
                        4406,
                        4409 -> throw StopStream()
                        else -> Unit
                    }
                }
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
            }
            if (System.nanoTime() - start > 60000000000L) backoff = 500L
            delay(Random.nextLong(backoff))
            backoff = minOf(30000L, backoff * 2)
        }
    }

    private fun enqueue(q: Question) {
        val id = q.client_message_id
        when (q) {
            is TextTurn -> outbox[id] = listOf(V2WsText(id, q.text))
            is VoiceTurn -> {
                if (!voice) {
                    val toggle = uuid()
                    outbox[toggle] = listOf(V2WsVoiceMode(toggle, true))
                }
                val utterance = uuid()
                // Base64 boundaries are multiples of four, 64,000 decoded bytes or less.
                val chunks = q.audio.chunked(85332)
                outbox[id] =
                    chunks.mapIndexed { i, data ->
                        V2WsAudioUtterance(
                            id,
                            utterance,
                            i,
                            i == chunks.lastIndex,
                            "pcm16_16k",
                            data,
                        )
                    }
            }
        }
    }

    private suspend fun history(emit: (Reply) -> Unit) {
        var page: String? = null
        val after = cursor
        do {
            val response = client.listTutorMessages(requireNotNull(session), page, after)
            for (item in response.getValue("items").jsonArray) {
                val message = item.jsonObject
                val id = message.getValue("event_id").jsonPrimitive.long
                if (id > cursor && message["role"]?.jsonPrimitive?.content == "assistant") {
                    emit(FinalText(message.parts()))
                    emit(Done(id, message.getValue("id").jsonPrimitive.content))
                }
                cursor = maxOf(cursor, id)
            }
            page = response.getValue("page").jsonObject["next_cursor"]?.jsonPrimitive?.content
        } while (page != null)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal suspend fun exchange(
        incoming: ReceiveChannel<Frame>,
        send: suspend (Frame) -> Unit,
        questions: ReceiveChannel<Question>,
        emit: (Reply) -> Unit,
        limit: Int = 262144,
    ) {
        suspend fun write(value: Wire) {
            val frame = Frame.Text(Json.encodeToString(value))
            require(frame.data.size <= limit)
            send(frame)
        }
        fun read(frame: Frame): Wire {
            require(frame.data.size <= limit)
            return Json.decodeFromString((frame as Frame.Text).readText())
        }
        suspend fun flush() {
            for (frames in outbox.values) for (frame in frames) {
                write(frame)
                if (frame is V2WsAudioUtterance && !frame.final) delay(21)
            }
        }
        fun failure(e: V2WsError) {
            emit(TutorError(e.error.code, e.error.message, e.error.details, e.error.request_id))
            if (e.fatal || e.error.code == "token_expired") throw StopStream()
        }
        write(client.auth(session, session?.let { cursor }))
        val first = withTimeoutOrNull(10000) { read(incoming.receive()) } ?: throw IOException()
        if (first is V2WsError) {
            failure(first)
            throw StopStream()
        }
        require(first is V2WsAuthOk && (session == null || first.session_id == session))
        session = first.session_id
        voice = first.voice_mode == true
        var replay = first.resumed
        if (!replay) flush()
        var received = System.nanoTime()
        var pinged = false
        while (true) {
            val elapsed = (System.nanoTime() - received) / 1000000L
            if (elapsed >= 45000) throw IOException("Heartbeat timeout")
            if (!pinged && elapsed >= 20000) {
                write(V2WsPing(uuid()))
                pinged = true
            }
            val result =
                select<Any?> {
                    incoming.onReceiveCatching { it.getOrNull() }
                    if (!replay) questions.onReceive { it }
                    onTimeout(((if (pinged) 45000L else 20000L) - elapsed).coerceAtLeast(1)) {
                        Unit
                    }
                }
            when (result) {
                null -> return
                is Question -> {
                    enqueue(result)
                    flush()
                }
                is Frame -> {
                    received = System.nanoTime()
                    pinged = false
                    when (val frame = read(result)) {
                        is V2WsPing -> write(V2WsPong(frame.nonce))
                        is V2WsPong -> Unit
                        is V2WsResumeComplete -> {
                            check(replay)
                            replay = false
                            flush()
                        }
                        is V2WsAck -> outbox.remove(frame.client_message_id)
                        is V2WsError -> {
                            if (frame.ws_code == "resume_unavailable") history(emit)
                            else {
                                frame.in_reply_to?.let { outbox.remove(it) }
                                failure(frame)
                            }
                        }
                        is LiveEvent -> {
                            val id = frame.event_id
                            if (id <= cursor) continue
                            when (frame) {
                                is V2WsMessageDelta ->
                                    emit(Delta(id, frame.message_id, frame.delta))
                                is V2WsMessageEnd -> {
                                    val text = frame.message.parts()
                                    if (text.isNotEmpty()) emit(FinalText(text))
                                    emit(
                                        Done(id, frame.message.getValue("id").jsonPrimitive.content)
                                    )
                                }
                                is V2WsTranscript ->
                                    if (frame.final)
                                        emit(Transcript(id, frame.utterance_id, frame.text))
                                is V2WsVoiceState -> voice = frame.enabled
                                is V2WsAudioChunk ->
                                    emit(VoiceChunk(frame.audio_b64, frame.codec, frame.final))
                                is V2WsInterrupted -> emit(Failed(id, frame.message_id))
                                else -> Unit
                            }
                            cursor = id
                        }
                        else -> error("Invalid tutor control frame")
                    }
                }
            }
        }
    }
}
