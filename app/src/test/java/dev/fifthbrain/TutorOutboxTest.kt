package dev.fifthbrain

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.*
import org.junit.Test

class TutorOutboxTest {
    private fun turn(text: String, id: String = text) = TextTurn(text, id)

    @Test
    fun handsOutQuestionsOldestFirstAndThenNothing() {
        val outbox = TutorOutbox()
        assertTrue(outbox.add(turn("Force?")))
        assertTrue(outbox.add(turn("Momentum?")))
        assertEquals(listOf("Force?", "Momentum?"), outbox.turns.map { it.text })
        assertEquals("Force?", outbox.next()?.text)
        assertEquals("Momentum?", outbox.next()?.text)
        assertNull(outbox.next())
        assertTrue(outbox.isEmpty())
    }

    @Test
    fun rejectsBlankTextAndQuestionsPastTheLimit() {
        val outbox = TutorOutbox(limit = 2)
        assertFalse(outbox.add(turn(" \n\t", "blank")))
        assertTrue(outbox.add(turn("a")))
        assertTrue(outbox.add(turn("b")))
        assertFalse(outbox.add(turn("c")))
        assertEquals(listOf("a", "b"), outbox.turns.map { it.text })
        assertEquals(10, TutorOutbox().limit)
    }

    @Test
    fun keepsOneCopyOfAQuestionIdSoItIsSentOnce() {
        val outbox = TutorOutbox()
        assertTrue(outbox.add(turn("Force?", "id-1")))
        assertTrue(outbox.add(turn("Force?", "id-1")))
        assertEquals(1, outbox.size)
    }

    @Test
    fun aQuestionPutBackGoesFirstAgainEvenWhenFull() {
        val outbox = TutorOutbox(limit = 2)
        outbox.add(turn("a"))
        outbox.add(turn("b"))
        val head = outbox.next()!!
        outbox.add(turn("c"))
        outbox.putBack(head)
        assertEquals(listOf("a", "b", "c"), outbox.turns.map { it.text })
    }

    @Test
    fun reconnectWaitsDoubleFromTwoSecondsUpToThirty() {
        assertEquals(
            listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L),
            (0..5).map(::reconnectDelayMs),
        )
        assertEquals(30_000L, reconnectDelayMs(Int.MAX_VALUE))
        assertEquals(2_000L, reconnectDelayMs(-1))
    }

    @Test
    fun onlyMissingRoutesCountAsOffline() {
        assertTrue(isOffline(IOException("socket", UnknownHostException("api.example"))))
        assertTrue(isOffline(ConnectException()))
        assertTrue(isOffline(NoRouteToHostException()))
        assertFalse(isOffline(SSLHandshakeException("bad certificate")))
        assertFalse(isOffline(IllegalStateException()))
    }
}
