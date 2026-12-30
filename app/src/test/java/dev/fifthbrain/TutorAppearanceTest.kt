package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.LightColors
import dev.fifthbrain.theme.StudyTheme
import java.util.Base64
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tutor action buttons use the md button shape (audit A-12), and the Tutor takes dark mode from the
 * theme instead of comparing the background colour (A-15). Rendered at mdpi, so 1 px is 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TutorAppearanceTest {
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

    /** Answers every question with [answer], plus a short audio reply when [audio] is set. */
    private fun replies(answer: String, audio: Boolean = false) =
        TutorConnection { questions, emit ->
            val turn = questions.receive()
            emit(Delta(1, turn.client_message_id, answer))
            if (audio)
                emit(
                    Audio(
                        2,
                        turn.client_message_id,
                        Base64.getEncoder().encodeToString(ByteArray(48)),
                    )
                )
            emit(Done(3, turn.client_message_id))
            awaitCancellation()
        }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun bounds(label: String): Rect =
        ui.onNode(hasText(label) and hasClickAction()).fetchSemanticsNode().boundsInRoot

    @Test
    fun saveSessionAndPlayReplyAreMdOutlinedButtonsNotPills() {
        ui.setContent {
            view = LocalView.current
            StudyTheme { Tutor(replies("F = ma", audio = true), "Force?", db.sessions()) }
        }
        ui.onNodeWithText("Send").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Play reply").fetchSemanticsNodes().isNotEmpty()
        }
        val pixels = bitmap()
        val outline = DarkColors.scheme.outline.toArgb()
        for (label in listOf("Save session", "Play reply")) {
            val button = bounds(label)
            assertTrue("$label height ${button.height}", button.height >= 48f)
            // 12 dp in from the left the md (10 dp) top edge is already straight, so the border
            // sits on the top row. A pill of this height would still be curving 3 dp lower.
            val x = button.left.toInt() + 12
            assertEquals(label, outline, pixels.getPixel(x, button.top.toInt()))
            assertNotEquals(label, outline, pixels.getPixel(x, button.top.toInt() + 4))
        }
    }

    /** The left border column of the answer card, 16 dp left of its text. */
    private fun answerEdge(pixels: Bitmap): Int {
        val text = ui.onNodeWithTag("tutor-answer").fetchSemanticsNode().boundsInRoot
        return pixels.getPixel(text.left.toInt() - 16, text.center.y.toInt())
    }

    @Test
    fun darkThemeKeepsCardBordersWhenTheBackgroundTokenDiffers() {
        // A dark scheme with another background, as a high-contrast variant would have.
        ui.setContent {
            view = LocalView.current
            StudyTheme(dark = true) {
                MaterialTheme(DarkColors.scheme.copy(background = Color.Black)) {
                    Tutor(replies("F = ma"), "Force?")
                }
            }
        }
        ui.onNodeWithText("Send").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithTag("tutor-answer").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(DarkColors.border.toArgb(), answerEdge(bitmap()))
    }

    @Test
    fun lightThemeDrawsNoCardBorderEvenOnTheDarkBackgroundColour() {
        ui.setContent {
            view = LocalView.current
            StudyTheme(dark = false) {
                MaterialTheme(LightColors.scheme.copy(background = DarkColors.bg)) {
                    Tutor(replies("F = ma"), "Force?")
                }
            }
        }
        ui.onNodeWithText("Send").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithTag("tutor-answer").fetchSemanticsNodes().isNotEmpty()
        }
        val edge = answerEdge(bitmap())
        assertNotEquals(DarkColors.border.toArgb(), edge)
        assertNotEquals(LightColors.border.toArgb(), edge)
    }
}
