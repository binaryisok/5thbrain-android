package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders themed screens at mdpi so 1 dp equals 1 px and samples token colours. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTokensTest {
    @get:Rule val ui = createComposeRule()
    private val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
            .allowMainThreadQueries()
            .build()
    private val release = CompletableDeferred<Unit>()
    private val http =
        HttpClient(
            MockEngine {
                release.await()
                error("Offline")
            }
        )
    private val origin = "https://example.org"
    private val account =
        StudyAccount(
            Session(
                Backend(http, origin),
                LoginResponse(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
            ),
            "$origin|student",
            db.worksheets(),
            "student@example.org",
        )
    private lateinit var view: View

    @After
    fun close() {
        release.complete(Unit)
        http.close()
        db.close()
    }

    private fun render(content: @Composable () -> Unit) {
        ui.setContent {
            view = LocalView.current
            StudyTheme(content = content)
        }
    }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun style(text: String, substring: Boolean = false): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(text, substring, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style
    }

    private fun assertType(text: String, size: TextUnit, line: TextUnit) {
        val style = style(text)
        assertEquals(text, size, style.fontSize)
        assertEquals(text, line, style.lineHeight)
    }

    /**
     * A full-width control inside a StudyCard sits at the 20 dp gutter plus 16 dp card padding. The
     * card is a level 1 card (audit A-16): its 1 dp border is the pixel column at x = 20, the card
     * padding shows surface and the gutter shows the page background. Pass [unmerged] for text
     * inside a clickable card, whose merged node spans the whole card.
     */
    private fun assertOnCard(label: String, unmerged: Boolean = false) {
        val bounds =
            ui.onNodeWithText(label, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot
        assertEquals(label, 36f, bounds.left, 0.5f)
        val y = bounds.center.y.toInt()
        val pixels = bitmap()
        assertEquals(label, DarkColors.surface.toArgb(), pixels.getPixel(28, y))
        assertEquals(label, DarkColors.border.toArgb(), pixels.getPixel(20, y))
        assertEquals(label, DarkColors.bg.toArgb(), pixels.getPixel(19, y))
        assertEquals(label, DarkColors.bg.toArgb(), pixels.getPixel(10, y))
    }

    @Test
    fun worksheetFormUsesTokenSpacingShapeAndStates() {
        render {
            var topic by remember { mutableStateOf("Motion") }
            Assessment(account, emptyList(), topic) { topic = it }
        }
        assertType("Worksheets", 26.sp, 34.sp)
        assertType("Create a practice set", 18.sp, 26.sp)
        val submit = ui.onNodeWithText("Request worksheet")
        val button = submit.fetchSemanticsNode().boundsInRoot
        assertTrue("button height ${button.height}", button.height >= 48f)
        assertEquals(400f - 36f, button.right, 0.5f)
        assertOnCard("Request worksheet")
        // The medium (10 dp) corner leaves the button's corner pixel on the card surface.
        val pixels = bitmap()
        assertEquals(
            DarkColors.surface.toArgb(),
            pixels.getPixel(button.left.toInt(), button.top.toInt()),
        )
        assertEquals(
            DarkColors.primary.toArgb(),
            pixels.getPixel(button.left.toInt() + 12, button.center.y.toInt()),
        )

        ui.onNodeWithText("Questions (1–50)").performTextReplacement("0")
        submit.assertIsNotEnabled()
        assertEquals(DarkColors.error, style("Enter a whole number from 1 to 50.").color)

        ui.onNodeWithText("Questions (1–50)").performTextReplacement("5")
        submit.performClick()
        ui.onNode(
                hasProgressBarRangeInfo(
                    androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate
                )
            )
            .assertExists()
        ui.onNodeWithText("Topic").assertIsNotEnabled()
        release.complete(Unit)
        val failure = "Couldn’t complete the request. Check the server and connection."
        ui.waitUntil(5000) { ui.onAllNodesWithText(failure).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(DarkColors.error, style(failure).color)
        submit.assertIsEnabled()
    }
}
