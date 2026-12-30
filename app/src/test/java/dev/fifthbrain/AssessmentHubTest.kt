package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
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
 * The Assessment hub and the signed-out Tutor, rendered through the app root (audit A-05, A-06 and
 * A-14).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AssessmentHubTest {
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
    private val http = HttpClient(MockEngine { error("Offline") })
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
        http.close()
        db.close()
    }

    private fun render(signedIn: StudyAccount?) {
        ui.setContent {
            view = LocalView.current
            StudyTheme { Study(db, signedIn) }
        }
        ui.waitForIdle()
    }

    private fun open(text: String) {
        ui.onNode(hasText(text) and hasClickAction()).performClick()
        ui.waitForIdle()
    }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun tab(label: String) = ui.onNode(hasText(label) and isSelectable())

    @Test
    fun oneTitleThenTabsThatMarkTheOpenView() {
        render(account)
        open("Practice")
        // One heading names the screen; neither view repeats its name as a second heading.
        val title = ui.onNode(isHeading() and hasText("Assessment")).fetchSemanticsNode()
        ui.onAllNodes(isHeading() and hasText("Worksheets")).assertCountEquals(0)
        ui.onAllNodesWithText("Worksheets").assertCountEquals(1)
        ui.onAllNodesWithText("Answer grading").assertCountEquals(1)
        tab("Worksheets").assertIsSelected()
        tab("Answer grading").assertIsNotSelected()
        val worksheets = tab("Worksheets").fetchSemanticsNode().boundsInRoot
        val grading = tab("Answer grading").fetchSemanticsNode().boundsInRoot
        assertTrue("tab height ${worksheets.height}", worksheets.height >= 48f)
        assertTrue(title.boundsInRoot.bottom <= worksheets.top)
        // The form follows the tabs directly.
        val form = ui.onNodeWithText("Create a practice set").fetchSemanticsNode().boundsInRoot
        assertTrue("form at ${form.top}", form.top - worksheets.bottom < 48f)
        // The primary underline sits under the selected tab only.
        val y = worksheets.bottom.toInt() - 2
        val pixels = bitmap()
        val primary = DarkColors.primary.toArgb()
        assertEquals(primary, pixels.getPixel(worksheets.center.x.toInt(), y))
        assertNotEquals(primary, pixels.getPixel(grading.center.x.toInt(), y))
    }

    @Test
    fun answerGradingStaysOpenAfterLeavingTheTab() {
        render(account)
        open("Practice")
        open("Answer grading")
        tab("Answer grading").assertIsSelected()
        tab("Worksheets").assertIsNotSelected()
        ui.onNodeWithText("Submit an answer").assertIsDisplayed()
        ui.onNodeWithText("Create a practice set").assertDoesNotExist()
        val y =
            tab("Answer grading").fetchSemanticsNode().boundsInRoot.let {
                it.center.x.toInt() to it.bottom.toInt() - 2
            }
        assertEquals(DarkColors.primary.toArgb(), bitmap().getPixel(y.first, y.second))

        open("Review")
        ui.onNodeWithText("Submit an answer").assertDoesNotExist()
        open("Practice")
        tab("Answer grading").assertIsSelected()
        ui.onNodeWithText("Submit an answer").assertIsDisplayed()
        open("Worksheets")
        ui.onNodeWithText("Create a practice set").assertIsDisplayed()
    }

    @Test
    fun signedOutTutorExplainsAndOffersAFullWidthSignIn() {
        render(null)
        open("Tutor")
        ui.onNodeWithText("Sign in to chat").assertDoesNotExist()
        ui.onNodeWithText("Sign in to ask the tutor and save your chats.").assertIsDisplayed()
        val button = ui.onNode(hasText("Sign in") and hasClickAction())
        val bounds = button.fetchSemanticsNode().boundsInRoot
        // The 16 dp gutter plus the 16 dp card padding, at the 48 dp touch height.
        assertEquals(32f, bounds.left, 0.5f)
        assertEquals(400f - 32f, bounds.right, 0.5f)
        assertTrue("button height ${bounds.height}", bounds.height >= 48f)
        // The button sits on a level 1 card: border column at x = 16, page background outside it.
        val y = bounds.center.y.toInt()
        val pixels = bitmap()
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y))
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(16, y))
        assertEquals(DarkColors.bg.toArgb(), pixels.getPixel(10, y))

        button.performClick()
        ui.waitForIdle()
        ui.onNode(hasText("Server URL") and hasSetTextAction()).assertIsDisplayed()
        ui.onNode(hasText("Tutor") and isSelectable()).assertIsNotSelected()
    }
}
