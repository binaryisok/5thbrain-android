package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import dev.fifthbrain.theme.StudyTheme
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TutorThemeTest {
    @get:Rule val ui = createComposeRule()

    @Test
    fun selectedBarItemAndTutorReplyUsePlatformTokens() {
        val connection = TutorConnection { questions, emit ->
            val turn = questions.receive()
            emit(Delta(1, turn.client_message_id, "Mass times acceleration"))
            emit(Done(2, turn.client_message_id))
            awaitCancellation()
        }
        lateinit var view: View
        ui.setContent {
            view = LocalView.current
            StudyTheme {
                StudyShell(Page.Tutor, true, {}, {}) { Tutor(connection, initial = "Force?") }
            }
        }
        ui.onNodeWithText("Send").performClick()
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText("Mass times acceleration").assertIsDisplayed().performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        val style = layouts.single().layoutInput.style
        assertEquals(17.sp, style.fontSize)
        assertEquals(29.sp, style.lineHeight)

        // The selected item draws the primary-container pill on the surface-2 bar. The tagged
        // bounds exclude the pill's 6 dp top padding, which is sampled above the icon.
        ui.onNode(hasText("Tutor") and isSelectable()).assertIsSelected()
        val pill =
            ui.onNodeWithTag("nav-pill-Tutor", useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        val bitmap =
            ui.runOnIdle {
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            }
        assertEquals(
            Color(0xFF1A2742).toArgb(),
            bitmap.getPixel(pill.center.x.toInt(), pill.top.toInt() - 3),
        )
        assertEquals(
            Color(0xFF1D222A).toArgb(),
            bitmap.getPixel(
                ui.onNode(hasText("Tutor") and isSelectable())
                    .fetchSemanticsNode()
                    .boundsInRoot
                    .left
                    .toInt() + 1,
                pill.center.y.toInt(),
            ),
        )
    }
}
