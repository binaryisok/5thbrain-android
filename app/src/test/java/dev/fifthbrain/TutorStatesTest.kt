package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import dev.fifthbrain.theme.StudyTheme
import java.net.UnknownHostException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Audit A-07 (composer), A-08 (failed turns and errors) and A-09 (starter prompts). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TutorStatesTest {
    @get:Rule val ui = createComposeRule()

    private fun error(code: String) =
        TutorError(code, "raw server text", JsonObject(emptyMap()), "req-42")

    private fun shown(text: String) =
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun failedTurnOffersTryAgainAndResendsTheSameQuestionOnce() {
        val sent = Channel<TextTurn>(Channel.UNLIMITED)
        val connection = TutorConnection { questions, emit ->
            val first = questions.receive() as TextTurn
            sent.trySend(first)
            emit(Delta(1, first.client_message_id, "Partial answ"))
            emit(Failed(2, first.client_message_id))
            val second = questions.receive() as TextTurn
            sent.trySend(second)
            emit(Delta(3, second.client_message_id, "Mass times acceleration"))
            emit(Done(4, second.client_message_id))
            awaitCancellation()
        }
        ui.setContent { StudyTheme { Tutor(connection, initial = "Force?") } }
        ui.onNodeWithText("Send").performClick()
        shown("The tutor stopped before finishing this answer.")
        ui.onNodeWithText("Tutor turn failed.").assertDoesNotExist()
        ui.onNodeWithText("Try again").assertIsEnabled().performClick()
        shown("Mass times acceleration")
        val first = sent.tryReceive().getOrThrow()
        val second = sent.tryReceive().getOrThrow()
        assertEquals("Force?", second.text)
        assertNotEquals(first.client_message_id, second.client_message_id)
        // The failed turn and its partial answer are replaced, not repeated.
        assertEquals(1, ui.onAllNodesWithText("Force?").fetchSemanticsNodes().size)
        ui.onNodeWithText("Partial answ", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Try again").assertDoesNotExist()
        ui.onNodeWithText("The tutor stopped", substring = true).assertDoesNotExist()
    }

    @Test
    fun rateLimitReadsAsALimitWithAReferenceAndNoRetry() {
        val connection = TutorConnection { questions, emit ->
            questions.receive()
            emit(error("QUOTA"))
            awaitCancellation()
        }
        ui.setContent { StudyTheme { Tutor(connection, initial = "Force?") } }
        ui.onNodeWithText("Send").performClick()
        shown("You’ve reached the tutor limit for now. Try again later.")
        ui.onNodeWithText("Reference req-42").assertIsDisplayed()
        ui.onNodeWithText("QUOTA", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun busyErrorCanBeRetriedAndBadRequestReturnsTheDraft() {
        val busy = error("BUSY").problem()
        assertTrue(busy.retry)
        assertEquals("The tutor is busy. Try again in a moment.", busy.message)
        assertTrue(error("INTERNAL_ERROR").problem().retry)

        val connection = TutorConnection { questions, emit ->
            questions.receive()
            emit(error("BAD_REQUEST"))
            awaitCancellation()
        }
        ui.setContent { StudyTheme { Tutor(connection, initial = "Force?") } }
        ui.onNodeWithText("Send").performClick()
        shown("The tutor couldn’t read that question. Edit it and send again.")
        ui.onNodeWithText("Try again").assertDoesNotExist()
        // The question goes back into the composer for editing instead of staying in the thread.
        ui.onNode(hasSetTextAction()).assert(hasText("Force?"))
        ui.onNodeWithText("Send").assertIsEnabled()
    }

    @Test
    fun offlineConnectionSaysOfflineAndOffersReconnect() {
        val connection = TutorConnection { _, _ ->
            throw java.io.IOException("socket", UnknownHostException("api.example"))
        }
        ui.setContent { StudyTheme { Tutor(connection) } }
        shown("You’re offline. Check your connection, then tap Reconnect.")
        ui.onNodeWithText("Reconnect").assertIsDisplayed()
        assertEquals(
            "Connection lost. Reconnect or sign in again.",
            connectionProblem(IllegalStateException(), waiting = false),
        )
        assertEquals(
            "You’re offline. Your question will be sent when you reconnect.",
            connectionProblem(java.net.ConnectException(), waiting = true),
        )
    }

    @Test
    fun emptyConversationOffersStartersAndAnswersOfferFollowUps() {
        val sent = Channel<String>(Channel.UNLIMITED)
        val connection = TutorConnection { questions, emit ->
            var id = 0L
            while (true) {
                val turn = questions.receive() as TextTurn
                sent.trySend(turn.text)
                emit(Delta(++id, turn.client_message_id, "Answer to ${turn.text}"))
                emit(Done(++id, turn.client_message_id))
            }
        }
        ui.setContent { StudyTheme { Tutor(connection) } }
        ui.onNodeWithText("Start with a question").assertIsDisplayed()
        starters.forEach {
            ui.onNodeWithText(it.prompt).assertIsDisplayed().assertHasClickAction()
            ui.onNodeWithText(it.subject).assertIsDisplayed()
        }
        followUps.forEach { ui.onNodeWithText(it).assertDoesNotExist() }

        val maths = starters.single { it.subject == "Maths" }.prompt
        ui.onNodeWithText(maths).performClick()
        shown("Answer to $maths")
        assertEquals(maths, sent.tryReceive().getOrThrow())
        ui.onNodeWithText("Start with a question").assertDoesNotExist()

        ui.onNodeWithText("Try a harder one").assertIsEnabled().performClick()
        shown("Answer to Try a harder one")
        assertEquals("Try a harder one", sent.tryReceive().getOrThrow())
    }

    @Test
    fun composerUsesAPlaceholderAndDrawsNoIndicatorWhenFocused() {
        lateinit var view: View
        val connection = TutorConnection { _, _ -> awaitCancellation() }
        ui.setContent {
            view = LocalView.current
            StudyTheme { Tutor(connection) }
        }
        val field = ui.onNodeWithTag("tutor-composer")
        field.assert(hasText(COMPOSER_PLACEHOLDER))
        field.performClick()
        field.assertIsFocused()
        ui.onNodeWithText("Ask a question").assertDoesNotExist()

        val bounds = field.fetchSemanticsNode().boundsInRoot
        val bitmap =
            ui.runOnIdle {
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
        val primary = Color(0xFF8AB4FF).toArgb()
        val bottom = bounds.bottom.toInt()
        for (y in bottom - 4 until bottom) {
            for (x in (bounds.left.toInt() + 24) until (bounds.right.toInt() - 24) step 8) {
                assertNotEquals("indicator pixel at $x,$y", primary, bitmap.getPixel(x, y))
            }
        }

        field.performTextInput("Force")
        ui.onNodeWithText(COMPOSER_PLACEHOLDER).assertDoesNotExist()
    }
}
