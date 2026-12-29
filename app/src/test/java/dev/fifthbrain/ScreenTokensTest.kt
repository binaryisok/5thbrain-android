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
     * card padding shows surface2 and the gutter shows the page background. Pass [unmerged] for
     * text inside a clickable card, whose merged node spans the whole card.
     */
    private fun assertOnCard(label: String, unmerged: Boolean = false) {
        val bounds =
            ui.onNodeWithText(label, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot
        assertEquals(label, 36f, bounds.left, 0.5f)
        val y = bounds.center.y.toInt()
        val pixels = bitmap()
        assertEquals(label, DarkColors.surface2.toArgb(), pixels.getPixel(28, y))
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
            DarkColors.surface2.toArgb(),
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

    @Test
    fun accountShowsIdentityServerAndActionsOnTokenSurfaces() {
        val privacy = Privacy(ApplicationProvider.getApplicationContext(), db)
        render { AccountPanel(http, db, account, privacy, false, {}) {} }
        assertType("Study account", 26.sp, 34.sp)
        assertType("Signed in as", 14.sp, 20.sp)
        assertEquals(DarkColors.secondary, style("Signed in as").color)
        assertType(account.email, 18.sp, 26.sp)
        assertType("Server URL", 14.sp, 20.sp)
        assertEquals(DarkColors.text2, style("Server URL").color)
        assertType(origin, 16.sp, 26.sp)
        assertType("Save your data", 18.sp, 26.sp)
        for (action in listOf("Export data", "Sign out")) {
            val bounds = ui.onNodeWithText(action).assertIsEnabled().fetchSemanticsNode()
            assertTrue(action, bounds.boundsInRoot.height >= 48f)
        }
        assertOnCard("Export data")
        assertOnCard("Sign out")
        assertEquals(DarkColors.error, style("Delete account").color)
    }

    @Test
    fun libraryShowsEmptyStateFormAndCardsOnTokenSurfaces() {
        kotlinx.coroutines.runBlocking {
            db.worksheets().save(Worksheet(account.owner, "k", "Optics", 5, "j", "succeeded", 1))
        }
        render { Library(db.cards(), account) }
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Add your first card to study offline.")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertType("JEE study", 32.sp, 40.sp)
        assertType("New card", 18.sp, 26.sp)
        assertOnCard("Save card")
        assertTrue(ui.onNodeWithText("Save card").fetchSemanticsNode().boundsInRoot.height >= 48f)
        ui.onNodeWithText("Start review").assertDoesNotExist()

        // Worksheet topics are tappable cards with status colour that prefill the question.
        assertType("Optics", 16.sp, 24.sp)
        assertEquals(DarkColors.success, style("succeeded").color)
        ui.onNodeWithText("Optics").performScrollTo().performClick()
        ui.onNodeWithText("Question").assert(hasText("Optics", substring = true))
        ui.onNode(hasClickAction() and hasText("succeeded")).assertIsNotEnabled()
        ui.onNodeWithText("Answer").performTextInput("Snell's law")
        ui.onNodeWithText("Save card").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Start review").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Add your first card to study offline.").assertDoesNotExist()
        val review = ui.onNodeWithText("Start review").fetchSemanticsNode().boundsInRoot
        assertTrue(review.height >= 48f)
        ui.onNodeWithText("Snell's law").performScrollTo()
        assertEquals(DarkColors.text2, style("Snell's law").color)
        assertOnCard("Snell's law")
        assertOnCard("Ask tutor")
    }

    @Test
    fun learnShowsEmptyStateThenTopicCards() {
        var rows by mutableStateOf(emptyList<Worksheet>())
        var drafted = ""
        render {
            var topic by remember { mutableStateOf("") }
            Learn(rows, topic, { topic = it }, { drafted = it }) {}
        }
        assertType("Study topics", 26.sp, 34.sp)
        assertEquals(DarkColors.text2, style("Ask for a lesson", substring = true).color)
        val draft = ui.onNodeWithText("Draft tutor question")
        draft.assertIsNotEnabled()
        assertOnCard("Draft tutor question")
        val empty = "No topics yet. Request a worksheet to see its topic here."
        assertEquals(DarkColors.text2, style(empty).color)
        assertOnCard(empty)

        rows =
            listOf(
                Worksheet(account.owner, "a", "Kinematics", 10, "j", "failed", 2),
                Worksheet(account.owner, "b", "Kinematics", 5, "k", "succeeded", 1),
                Worksheet(account.owner, "c", "Optics", 8),
            )
        ui.onNodeWithText(empty).assertDoesNotExist()
        ui.onAllNodesWithText("Kinematics").assertCountEquals(1)
        assertEquals(DarkColors.error, style("10 questions · failed").color)
        assertEquals(DarkColors.text2, style("8 questions · Unconfirmed").color)
        assertOnCard("Optics", unmerged = true)
        ui.onNodeWithText("Optics").performClick()
        draft.assertIsEnabled().performClick()
        assertEquals(
            "Teach me Optics for JEE with a worked example and a practice question.",
            drafted,
        )
        val practice = ui.onNodeWithText("Practice with a worksheet").performScrollTo()
        assertTrue(practice.fetchSemanticsNode().boundsInRoot.height >= 48f)
    }
}
