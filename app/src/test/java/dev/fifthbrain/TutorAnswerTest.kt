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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tutor answer steps, math and actions (audit A-10) and the Tutor app bar (audit A-11). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1000dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TutorAnswerTest {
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

    private val steps =
        "Use the kinetic energy formula.\n\nStep 1: Write \$\\frac{1}{2}mv^2\$.\n" +
            "Step 2: Put in m = 2 kg and v = 3 m/s.\n\n$$\\frac{1}{2} \\times 2 \\times 3^2 = 9$$"

    /** Answers each question with [reply]; [first] answers the first question instead. */
    private fun replies(reply: String, first: String = reply) = TutorConnection { questions, emit ->
        var id = 0L
        for (turn in questions) {
            emit(Delta(++id, turn.client_message_id, if (id == 1L) first else reply))
            emit(Done(++id, turn.client_message_id))
        }
        awaitCancellation()
    }

    private fun shown(text: String) =
        ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun color(node: SemanticsNodeInteraction): Int {
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color.toArgb()
    }

    private fun render(connection: TutorConnection, newChat: (() -> Unit)? = null) {
        ui.setContent {
            view = LocalView.current
            StudyTheme {
                Tutor(connection, "Kinetic energy?", cards = db.cards(), newChat = newChat)
            }
        }
        ui.onNodeWithText("Send").performClick()
    }

    @Test
    fun stepsShowTheirNumbersInText3AndMathSitsInABlock() {
        render(replies(steps))
        shown("Write 1/2mv².")
        val unmerged = true
        val numbers = ui.onAllNodesWithTag("answer-step-number", unmerged)
        assertEquals(2, numbers.fetchSemanticsNodes().size)
        numbers[0].assertTextEquals("1")
        numbers[1].assertTextEquals("2")
        assertEquals(DarkColors.text3.toArgb(), color(numbers[0]))
        ui.onNodeWithText("Put in m = 2 kg and v = 3 m/s.", useUnmergedTree = unmerged)
            .assertIsDisplayed()
        // No raw TeX or dollar signs reach the screen.
        ui.onNodeWithText("\\frac", substring = true, useUnmergedTree = unmerged)
            .assertDoesNotExist()
        ui.onNodeWithText("$", substring = true, useUnmergedTree = unmerged).assertDoesNotExist()

        val math = ui.onNodeWithTag("answer-math", unmerged)
        math.assertIsDisplayed()
        ui.onNodeWithText("1/2 × 2 × 3² = 9", useUnmergedTree = unmerged).assertIsDisplayed()
        // The block draws its border column inside the answer card's padding.
        val box = math.fetchSemanticsNode().boundsInRoot
        val pixels = bitmap()
        assertEquals(
            DarkColors.border.toArgb(),
            pixels.getPixel(box.left.toInt(), box.center.y.toInt()),
        )
        assertEquals(
            DarkColors.mathBlockBg.toArgb(),
            pixels.getPixel(box.left.toInt() + 4, box.center.y.toInt()),
        )
        // The step number column sits left of its text.
        val number = numbers[0].fetchSemanticsNode().boundsInRoot
        val text = ui.onNodeWithText("Write 1/2mv².", useUnmergedTree = unmerged)
        assertTrue(number.right <= text.fetchSemanticsNode().boundsInRoot.left)
        // The merged answer node still carries every block's text for TalkBack.
        ui.onNodeWithTag("tutor-answer").assertTextContains("Write 1/2mv².")
    }

    @Test
    fun makeFlashcardSavesTheQuestionAndAnswerOnce() {
        render(replies("F = ma"))
        shown("Make flashcard")
        ui.onNode(hasText("Make flashcard") and hasClickAction())
            .assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
        ui.onNode(hasText("Make flashcard") and hasClickAction()).performClick()
        shown("Flashcard saved")
        ui.onNode(hasText("Flashcard saved") and hasClickAction()).assertIsNotEnabled()
        val saved = runBlocking { db.cards().observe().first() }
        assertEquals(listOf("Kinetic energy?" to "F = ma"), saved.map { it.prompt to it.answer })
    }

    @Test
    fun actionsWaitForTheAnswerToFinish() {
        val connection = TutorConnection { questions, emit ->
            val turn = questions.receive()
            emit(Delta(1, turn.client_message_id, "Half of m v squared"))
            awaitCancellation()
        }
        render(connection)
        shown("Half of m v squared")
        ui.onNodeWithText("Make flashcard").assertDoesNotExist()
    }

    @Test
    fun appBarHoldsTitleContextChipAndNewChatMenu() {
        var reset = 0
        render(replies("F = ma"), newChat = { reset++ })
        shown("F = ma")
        val title = ui.onNode(isHeading() and hasText("Tutor"))
        title.assertIsDisplayed()
        val bar = ui.onNodeWithTag("tutor-bar").fetchSemanticsNode().boundsInRoot
        assertTrue("bar height ${bar.height}", bar.height >= 56f - 0.5f)
        // The chip names the conversation without repeating the question as text.
        ui.onNodeWithContentDescription("Chat topic: Kinetic energy?").assertIsDisplayed()
        assertEquals(1, ui.onAllNodesWithText("Kinetic energy?").fetchSemanticsNodes().size)
        val menu = ui.onNodeWithContentDescription("More options")
        val button = menu.fetchSemanticsNode().boundsInRoot
        assertEquals(48f, button.height, 0.5f)
        assertTrue("menu at the end: $button", button.right > 400f - 32f)
        menu.performClick()
        ui.onNode(hasText("New chat") and hasClickAction()).assertIsEnabled().performClick()
        ui.waitForIdle()
        assertEquals(1, reset)
    }

    @Test
    fun emptyChatChipSaysNewChatAndStarterSubjectsNameTheChat() {
        assertEquals("New chat", tutorContext(null))
        assertEquals("Physics", tutorContext(starters.first().prompt))
        assertEquals("Force?", tutorContext("Force?\nand more"))
        ui.setContent {
            view = LocalView.current
            StudyTheme { Tutor(replies("x"), newChat = {}) }
        }
        ui.onNodeWithContentDescription("Chat topic: New chat").assertIsDisplayed()
        ui.onNodeWithContentDescription("More options").performClick()
        // Nothing to clear yet.
        ui.onNode(hasText("New chat") and hasClickAction()).assertIsNotEnabled()
    }
}
