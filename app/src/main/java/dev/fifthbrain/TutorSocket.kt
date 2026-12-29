package dev.fifthbrain

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ReceiveChannel

// Internal conversation state. Only the backend codec can define wire fields and framing.
class Question(val text: String, val clientMessageId: UUID = UUID.randomUUID())

interface TutorProtocol<Cursor> {
    fun auth(): Frame

    suspend fun authenticate(incoming: ReceiveChannel<Frame>)

    fun resume(after: Cursor): Frame

    fun question(value: Question): Frame

    suspend fun heartbeat(send: suspend (Frame) -> Unit)

    fun decode(frame: Frame): TutorUpdate<Cursor>
}

data class TutorUpdate<Cursor>(val cursor: Cursor?, val delta: String?, val accepted: UUID?)

class TutorSocket<Cursor>(private val protocol: TutorProtocol<Cursor>) {
    private var last: Cursor? = null
    private val pending = java.util.concurrent.ConcurrentHashMap<UUID, Question>()

    suspend fun connect(
        http: HttpClient,
        url: String,
        questions: ReceiveChannel<Question>,
        append: (String) -> Unit,
    ) {
        require(url.startsWith("wss://"))
        http.webSocket(url) { exchange(incoming, { send(it) }, questions, append) }
    }

    internal suspend fun exchange(
        incoming: ReceiveChannel<Frame>,
        send: suspend (Frame) -> Unit,
        questions: ReceiveChannel<Question>,
        append: (String) -> Unit,
    ) = coroutineScope {
        send(protocol.auth())
        protocol.authenticate(incoming)
        last?.let { send(protocol.resume(it)) }
        pending.values.forEach { send(protocol.question(it)) }
        val heartbeat = launch { protocol.heartbeat(send) }
        val writer = launch {
            for (q in questions) {
                pending[q.clientMessageId] = q
                send(protocol.question(q))
            }
        }
        try {
            for (frame in incoming) {
                val update = protocol.decode(frame)
                update.accepted?.let { pending.remove(it) }
                update.delta?.let(append)
                update.cursor?.let { last = it }
            }
        } finally {
            writer.cancel()
            heartbeat.cancel()
        }
    }
}
