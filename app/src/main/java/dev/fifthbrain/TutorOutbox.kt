package dev.fifthbrain

import androidx.compose.runtime.mutableStateListOf

/**
 * Text questions typed while the tutor socket is down, sent one at a time in the order they were
 * typed once it is back. The queue lives in memory only: tutor text reaches the device database
 * only when the student saves a session, so unsent questions do not survive process death.
 */
internal class TutorOutbox(val limit: Int = OUTBOX_LIMIT) {
    private val queued = mutableStateListOf<TextTurn>()

    /** Waiting questions, oldest first. Compose reads of this list are observed. */
    val turns: List<TextTurn>
        get() = queued

    val size: Int
        get() = queued.size

    fun isEmpty() = queued.isEmpty()

    /** Queues [turn] behind the others. False when the text is blank or the queue is full. */
    fun add(turn: TextTurn): Boolean {
        if (turn.text.isBlank() || queued.size >= limit) return false
        if (queued.any { it.client_message_id == turn.client_message_id }) return true
        queued.add(turn)
        return true
    }

    /** Removes and returns the oldest question, or null when nothing is waiting. */
    fun next(): TextTurn? = queued.removeFirstOrNull()

    /** Puts a question taken by [next] back at the front, when it could not be handed over. */
    fun putBack(turn: TextTurn) {
        queued.add(0, turn)
    }
}

internal const val OUTBOX_LIMIT = 10

/** Wait before the next automatic reconnect: 2 s, doubling per failed attempt, capped at 30 s. */
internal fun reconnectDelayMs(attempt: Int): Long =
    if (attempt >= 4) 30_000L else minOf(30_000L, 2_000L shl attempt.coerceAtLeast(0))
