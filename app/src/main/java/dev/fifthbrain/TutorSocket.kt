package dev.fifthbrain

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.selects.select
import kotlinx.serialization.*
import kotlinx.serialization.json.*

@Serializable sealed interface ClientFrame

@Serializable
@SerialName("auth")
class Auth(val access_token: String, val conversation_id: String, val last_event_id: Long? = null) :
    ClientFrame

@Serializable
sealed interface Question : ClientFrame {
    val client_message_id: String
}

@Serializable
@SerialName("text")
class TextTurn(val text: String, override val client_message_id: String) : Question

@Serializable
@SerialName("voice")
class VoiceTurn(val audio: String, override val client_message_id: String) : Question

@Serializable sealed interface Reply

@Serializable @SerialName("ready") class Ready(val conversation_id: String) : Reply

@Serializable @SerialName("drain") object Drain : Reply

@Serializable
@SerialName("error")
class TutorError(
    val code: String,
    val message: String,
    val details: JsonObject,
    val request_id: String,
) : Reply

@Serializable
sealed interface Event : Reply {
    val event_id: Long
    val client_message_id: String
}

@Serializable
@SerialName("delta")
class Delta(override val event_id: Long, override val client_message_id: String, val data: String) :
    Event

@Serializable
@SerialName("transcript")
class Transcript(
    override val event_id: Long,
    override val client_message_id: String,
    val data: String,
) : Event

@Serializable
@SerialName("audio")
class Audio(override val event_id: Long, override val client_message_id: String, val data: String) :
    Event

@Serializable
@SerialName("done")
class Done(override val event_id: Long, override val client_message_id: String) : Event

@Serializable
@SerialName("failed")
class Failed(override val event_id: Long, override val client_message_id: String) : Event

fun interface TutorConnection {
    suspend fun stream(questions: ReceiveChannel<Question>, emit: (Reply) -> Unit)
}

private class Expired : Exception()

class TutorSocket(val conversation: String = UUID.randomUUID().toString()) {
    private var cursor: Long? = null
    private var pending: Question? = null

    fun connection(http: HttpClient, session: Session) = TutorConnection { questions, emit ->
        var refreshed = false
        while (true) {
            val (url, token) = session.call { tutorUrl to it }
            try {
                var drained = false
                http.webSocket(url) {
                    drained = exchange(token, incoming, { send(it) }, questions, emit)
                }
                if (!drained) return@TutorConnection
                delay(1000)
            } catch (e: Expired) {
                if (refreshed) throw e
                session.rotate(token)
                refreshed = true
            }
        }
    }

    internal suspend fun exchange(
        token: String,
        incoming: ReceiveChannel<Frame>,
        send: suspend (Frame) -> Unit,
        questions: ReceiveChannel<Question>,
        emit: (Reply) -> Unit,
    ): Boolean {
        suspend fun write(frame: ClientFrame) = send(Frame.Text(Json.encodeToString(frame)))
        fun parse(frame: Frame): Reply {
            val reply = Json.decodeFromString<Reply>((frame as Frame.Text).readText())
            if (reply is TutorError && reply.code == "UNAUTHORIZED") throw Expired()
            return reply
        }
        write(Auth(token, conversation, cursor))
        val ready = withTimeoutOrNull(10000) { parse(incoming.receive()) }
        check(ready is Ready && ready.conversation_id == conversation)
        pending?.let { write(it) }
        var draining = false
        var open = true
        while (open) {
            select<Unit> {
                incoming.onReceiveCatching { result ->
                    val frame = result.getOrNull()
                    if (frame == null) {
                        open = false
                        return@onReceiveCatching
                    }
                    when (val reply = parse(frame)) {
                        is Ready,
                        is VoiceChunk,
                        is FinalText -> error("Unexpected ready")
                        Drain -> draining = true
                        is TutorError -> {
                            if (reply.code == "BUSY" && !draining) {
                                delay(1500)
                                pending?.let { write(it) }
                            } else {
                                pending = null
                                emit(reply)
                            }
                        }
                        is Event -> {
                            if (reply.event_id > (cursor ?: 0L)) {
                                emit(reply)
                                cursor = reply.event_id
                            }
                            if (
                                (reply is Done || reply is Failed) &&
                                    reply.client_message_id == pending?.client_message_id
                            )
                                pending = null
                        }
                    }
                }
                if (!draining && pending == null)
                    questions.onReceive {
                        pending = it
                        write(it)
                    }
            }
        }
        return draining
    }
}
