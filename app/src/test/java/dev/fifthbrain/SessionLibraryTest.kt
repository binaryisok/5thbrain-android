package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import dev.fifthbrain.theme.StudyType
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Saved sessions keep their turns and reopen as the live thread does (audit A-25). Rendered at
 * mdpi, so 1 dp is 1 px.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionLibraryTest {
    @get:Rule val ui = createComposeRule()
    private val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    private lateinit var view: View

    @After fun close() = db.close()

    private fun style(text: String, substring: Boolean = false): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(text, substring).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style
    }

    private fun assertReading(text: String, substring: Boolean = false) {
        val style = style(text, substring)
        assertEquals(text, StudyType.reading.fontSize, style.fontSize)
        assertEquals(text, StudyType.reading.lineHeight, style.lineHeight)
    }

    private fun await(text: String) =
        ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun bounds(text: String) =
        ui.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun savedSessionsShowAMutedEmptyCardThenTappableRows() {
        // Open the database and run the first query before composing, so the
        // empty state depends on the observed result rather than on cold start.
        assertEquals(emptyList<SavedSession>(), runBlocking { db.sessions().observe().first() })
        ui.setContent { StudyTheme { SessionLibrary(db.sessions()) {} } }
        val empty = "Save a completed tutor chat to read it offline."
        await(empty)
        assertEquals(DarkColors.text2, style(empty).color)
        assertEquals(StudyType.typography.bodyMedium.fontSize, style(empty).fontSize)

        runBlocking {
            db.sessions().save(SavedSession("s1", "Q: Force?\nA: Mass times acceleration", 1))
        }
        await("Q: Force?")
        ui.onNodeWithText(empty).assertDoesNotExist()
        assertEquals(
            StudyType.typography.bodyMedium.fontSize,
            style("Q: Force?", substring = true).fontSize,
        )
        ui.onNodeWithText("Q: Force?", substring = true).assertHasClickAction().performClick()
        await("All sessions")
        // Text without turn markers reads as one answer, in the reading style.
        assertReading("Mass times acceleration", substring = true)
    }

    @Test
    fun threadRoundTripsAndPastedMarkersStayInsideTheirTurn() {
        val turns =
            listOf(
                SavedTurn("Force?\nYou · fake turn", "F = ma"),
                SavedTurn("Voice question", "Momentum is conserved."),
            )
        assertEquals(turns, savedTurns(encodeThread(turns)))
        assertEquals("Force?\nYou · fake turn", sessionPreview(turns))
        assertEquals(emptyList<SavedTurn>(), savedTurns(encodeThread(emptyList())))
    }

    @Test
    fun legacyTranscriptsSplitOnTheirQuestionMarkers() {
        val legacy = "\nYou · What is two plus two?\nFour.\n\nYou · And three?\nSix minus three."
        assertEquals(
            listOf(
                SavedTurn("What is two plus two?", "Four."),
                SavedTurn("And three?", "Six minus three."),
            ),
            savedTurns(legacy),
        )
        assertEquals("What is two plus two?", sessionPreview(savedTurns(legacy)))
        assertEquals(listOf(SavedTurn("", "first answer")), savedTurns("first answer"))
        assertEquals(listOf(SavedTurn("", "{not json")), savedTurns("{not json"))
        assertEquals(emptyList<SavedTurn>(), savedTurns(""))
    }

    @Test
    fun reopenedSessionShowsBubblesAndAnswerCardsWithoutMarkers() {
        val thread =
            encodeThread(
                listOf(
                    SavedTurn(
                        "What is Newton's second law?",
                        "Force equals mass times acceleration.",
                    ),
                    SavedTurn("Define entropy", "A measure of disorder."),
                )
            )
        runBlocking {
            db.sessions().save(SavedSession("s1", thread, 1))
            db.sessions().save(SavedSession("s2", "\nYou · Legacy question\nLegacy answer", 2))
        }
        ui.setContent {
            view = LocalView.current
            StudyTheme { SessionLibrary(db.sessions()) {} }
        }
        await("What is Newton's second law?")
        // Rows preview the first question, never the raw transcript or its markers.
        ui.onNodeWithText("Legacy question").assertExists()
        ui.onAllNodesWithText("You ·", substring = true).assertCountEquals(0)
        ui.onAllNodesWithText("{", substring = true).assertCountEquals(0)

        ui.onNodeWithText("What is Newton's second law?").performClick()
        await("All sessions")
        ui.onAllNodesWithText("You ·", substring = true).assertCountEquals(0)
        val question = bounds("What is Newton's second law?")
        val answer = bounds("Force equals mass times acceleration.")
        val next = bounds("Define entropy")
        assertTrue(question.bottom <= answer.top && answer.bottom <= next.top)
        assertReading("Force equals mass times acceleration.")
        assertReading("A measure of disorder.")

        val pixels = bitmap()
        // The question is a right-aligned primary-container bubble inside the 16 dp gutter: its
        // 12 dp padding ends 12 dp before the bubble's right edge at x = 384.
        assertEquals(384f - 12f, question.right, 1f)
        assertEquals(
            DarkColors.primaryContainer.toArgb(),
            pixels.getPixel(question.right.toInt() + 4, question.center.y.toInt()),
        )
        // The answer is a full-width surface card with a 1 dp border column at x = 16.
        val y = answer.center.y.toInt()
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(16, y))
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y))
        assertEquals(DarkColors.bg.toArgb(), pixels.getPixel(15, y))

        // A row saved before the JSON format opens the same way.
        ui.onNodeWithText("All sessions").performClick()
        await("Legacy question")
        ui.onNodeWithText("Legacy question").performClick()
        await("Legacy answer")
        assertReading("Legacy answer")
        ui.onAllNodesWithText("You ·", substring = true).assertCountEquals(0)
    }

    @Test
    fun tutorSavesTheThreadTurnByTurn() {
        val connection = TutorConnection { questions, emit ->
            val turn = questions.receive()
            emit(Delta(1, turn.client_message_id, "F = ma"))
            emit(Done(2, turn.client_message_id))
            awaitCancellation()
        }
        ui.setContent { StudyTheme { Tutor(connection, "Force?\nYou · fake", db.sessions()) } }
        ui.onNodeWithText("Send").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Save session").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Save session").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Session saved").fetchSemanticsNodes().isNotEmpty()
        }
        val row = runBlocking { db.sessions().observe().first().single() }
        assertEquals(listOf(SavedTurn("Force?\nYou · fake", "F = ma")), savedTurns(row.transcript))
    }
}
