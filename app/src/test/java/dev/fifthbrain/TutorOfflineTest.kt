package dev.fifthbrain

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.fifthbrain.theme.StudyTheme
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Questions sent while the tutor socket is down wait in order and go out after reconnecting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-mdpi", application = TestStudyApp::class)
class TutorOfflineTest {
    @get:Rule val ui = createComposeRule()

    private val offline = IOException("socket", UnknownHostException("api.example"))

    private fun shown(text: String, substring: Boolean = false) =
        ui.waitUntil(10000) {
            ui.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }

    private fun send(text: String) {
        ui.onNodeWithTag("tutor-composer").performTextInput(text)
        ui.mainClock.advanceTimeByFrame()
        ui.onNodeWithText("Send").assertIsEnabled().performClick()
        ui.mainClock.advanceTimeByFrame()
    }

    private fun queued() =
        ui.onAllNodesWithText("Waiting to send", useUnmergedTree = true).fetchSemanticsNodes().size

    private fun answers() =
        ui.onAllNodesWithTag("tutor-answer", useUnmergedTree = true).fetchSemanticsNodes().map {
            it.config.getOrNull(SemanticsProperties.Text)?.joinToString("").orEmpty()
        }

    /** Answers every question in order; fails the test if a second one arrives mid-answer. */
    private fun answering(sent: Channel<String>) = TutorConnection { questions, emit ->
        var id = 0L
        while (true) {
            val turn = questions.receive() as TextTurn
            sent.trySend(turn.text)
            emit(Delta(++id, turn.client_message_id, "Answer to ${turn.text}"))
            assertTrue("a queued question was sent mid-answer", questions.isEmpty)
            emit(Done(++id, turn.client_message_id))
        }
    }

    @Test
    fun questionsSentOfflineWaitAndGoOutInOrderAfterAnAutomaticReconnect() {
        val calls = AtomicInteger()
        val sent = Channel<String>(Channel.UNLIMITED)
        val online = answering(sent)
        val connection = TutorConnection { questions, emit ->
            if (calls.incrementAndGet() == 1) throw offline
            online.stream(questions, emit)
        }
        ui.setContent { StudyTheme { Tutor(connection) } }
        shown("You’re offline. Check your connection, then tap Reconnect.")
        ui.onNodeWithText("Reconnect").assertIsDisplayed()
        // Hold the clock so the backoff only runs when the test advances it.
        ui.mainClock.autoAdvance = false

        send("Force?")
        // The composer clears and the question waits in the thread.
        ui.onNodeWithTag("tutor-composer").assert(hasText(COMPOSER_PLACEHOLDER))
        ui.onNodeWithText("Force?").assertIsDisplayed()
        shown("You’re offline. Your question will be sent when you reconnect.")
        send("Momentum?")
        assertEquals(2, queued())
        assertTrue(sent.isEmpty)
        assertEquals(1, calls.get())

        // No tap needed: the first retry comes 2 s after the failure.
        ui.mainClock.advanceTimeBy(1_500)
        assertEquals(1, calls.get())
        ui.mainClock.advanceTimeBy(1_000)
        ui.mainClock.autoAdvance = true
        shown("Answer to Momentum?")
        assertEquals(2, calls.get())
        assertEquals("Force?", sent.tryReceive().getOrThrow())
        assertEquals("Momentum?", sent.tryReceive().getOrThrow())
        assertTrue(sent.isEmpty)
        assertEquals(0, queued())
        // Each answer sits under its own question, and the offline notice is gone.
        assertEquals(listOf("Answer to Force?", "Answer to Momentum?"), answers())
        ui.onNodeWithText("You’re offline", substring = true).assertDoesNotExist()
        assertEquals(1, ui.onAllNodesWithText("Force?").fetchSemanticsNodes().size)
    }

    @Test
    fun aFailedTurnHoldsTheRestOfTheQueueUntilTheStudentSendsAgain() {
        val calls = AtomicInteger()
        val sent = Channel<String>(Channel.UNLIMITED)
        val online = answering(sent)
        val connection = TutorConnection { questions, emit ->
            if (calls.incrementAndGet() == 1) throw offline
            val first = questions.receive() as TextTurn
            sent.trySend(first.text)
            emit(TutorError("QUOTA", "raw", JsonObject(emptyMap()), "req-7"))
            online.stream(questions, emit)
        }
        ui.setContent { StudyTheme { Tutor(connection) } }
        shown("You’re offline. Check your connection, then tap Reconnect.")
        send("Force?")
        send("Momentum?")
        shown("You’ve reached the tutor limit for now. Try again later.")
        assertEquals("Force?", sent.tryReceive().getOrThrow())
        // Momentum stays queued instead of running into the same limit.
        ui.waitForIdle()
        assertTrue(sent.isEmpty)
        assertEquals(1, queued())

        send("Energy?")
        shown("Answer to Energy?")
        assertEquals("Momentum?", sent.tryReceive().getOrThrow())
        assertEquals("Energy?", sent.tryReceive().getOrThrow())
        assertEquals(0, queued())
    }

    @Test
    fun aLostConnectionKeepsTheQueueUntilReconnectIsTapped() {
        val calls = AtomicInteger()
        val sent = Channel<String>(Channel.UNLIMITED)
        val online = answering(sent)
        val connection = TutorConnection { questions, emit ->
            if (calls.incrementAndGet() == 1) throw IllegalStateException("closed")
            online.stream(questions, emit)
        }
        ui.setContent { StudyTheme { Tutor(connection) } }
        shown("Connection lost. Reconnect or sign in again.")
        send("Force?")
        // Not an offline failure, so nothing retries by itself.
        ui.mainClock.advanceTimeBy(60_000)
        assertEquals(1, calls.get())
        assertEquals(1, queued())

        ui.onNodeWithText("Reconnect").performClick()
        shown("Answer to Force?")
        assertEquals("Force?", sent.tryReceive().getOrThrow())
        assertEquals(0, queued())
    }

    @Test
    fun theQueueStopsAtItsLimit() {
        val connection = TutorConnection { _, _ -> throw offline }
        ui.setContent { StudyTheme { Tutor(connection) } }
        shown("You’re offline. Check your connection, then tap Reconnect.")
        repeat(OUTBOX_LIMIT) { send("Question $it") }
        ui.onNodeWithTag("tutor-composer").performTextInput("One more")
        ui.onNodeWithText("Send").performClick()
        shown("You can queue up to $OUTBOX_LIMIT questions while offline.")
        assertEquals(OUTBOX_LIMIT, queued())
        // The rejected question stays in the composer.
        ui.onNodeWithTag("tutor-composer").assert(hasText("One more"))
    }

    @Test
    fun sendingOnlineBypassesTheQueue() {
        val sent = Channel<String>(Channel.UNLIMITED)
        ui.setContent { StudyTheme { Tutor(answering(sent)) } }
        send("Force?")
        shown("Answer to Force?")
        assertEquals("Force?", sent.tryReceive().getOrThrow())
        assertEquals(0, queued())
        ui.onNodeWithText("Reconnect").assertDoesNotExist()
    }
}
