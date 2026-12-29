package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Answer grading on the Worksheets card layout with error-coloured failures (audit A-27). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GradingThemeTest {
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

    private fun render() {
        ui.setContent {
            view = LocalView.current
            StudyTheme { Grading(account) }
        }
    }

    private fun seed(vararg rows: Evaluation) = runBlocking {
        rows.forEach { db.worksheets().saveGrade(it) }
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

    private fun bounds(text: String) = ui.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    private fun await(text: String, substring: Boolean = false) =
        ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty()
        }

    /**
     * A full-width control on a StudyCard spans the 20 dp gutter plus the 16 dp card padding, on a
     * level 1 card whose 1 dp border is the pixel column at x = 20 (audit A-16).
     */
    private fun assertFullWidthOnCard(label: String) {
        val b = bounds(label)
        assertEquals(label, 36f, b.left, 0.5f)
        assertEquals(label, 400f - 36f, b.right, 0.5f)
        val y = b.center.y.toInt()
        val pixels = bitmap()
        assertEquals(label, DarkColors.surface.toArgb(), pixels.getPixel(28, y))
        assertEquals(label, DarkColors.border.toArgb(), pixels.getPixel(20, y))
        assertEquals(label, DarkColors.bg.toArgb(), pixels.getPixel(10, y))
    }

    @Test
    fun formSitsOnACardWithFullWidthFieldAndPrimaryButton() {
        render()
        assertEquals(26.sp, style("Answer grading").fontSize)
        assertEquals(18.sp, style("Submit an answer").fontSize)
        assertFullWidthOnCard("Question and worked answer")
        assertFullWidthOnCard("Submit for grading")
        assertTrue(bounds("Submit for grading").height >= 48f)
        ui.onNodeWithText("Submit for grading").assertIsNotEnabled()
        // The counter names a unit students know and stays muted while within the limit.
        val counter = "0 / 8,000 characters · Saved on this device"
        ui.onNodeWithText(counter).assertIsDisplayed()
        assertEquals(DarkColors.text2, style(counter).color)
        assertEquals(14.sp, style(counter).fontSize)
        ui.onNodeWithText("No answers submitted yet", substring = true).assertIsDisplayed()
    }

    @Test
    fun overLimitAnswerIsMarkedAsAnErrorAndCannotBeSubmitted() {
        render()
        ui.onNodeWithText("Question and worked answer").performTextReplacement("a".repeat(8001))
        val counter = "8,001 / 8,000 characters · Shorten the answer to submit."
        await(counter)
        assertEquals(DarkColors.error, style(counter).color)
        ui.onNodeWithText("Submit for grading").assertIsNotEnabled()
        ui.onNodeWithText("Question and worked answer").performTextReplacement("a".repeat(8000))
        ui.onNodeWithText("Submit for grading").assertIsEnabled()
    }

    @Test
    fun failedSubmissionShowsProgressThenAnErrorAndAClearRetry() {
        render()
        ui.onNodeWithText("Question and worked answer").performTextReplacement("v = u + at")
        ui.onNodeWithText("Submit for grading").performClick()
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertExists()
        release.complete(Unit)
        val failure = "Couldn’t complete the request. Check the server and connection."
        await(failure)
        assertEquals(DarkColors.error, style(failure).color)
        assertEquals(14.sp, style(failure).fontSize)
        ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
        // The saved submission offers a full-width outlined retry on its own card.
        await("Retry submission")
        ui.onNodeWithText("No answers submitted yet", substring = true).assertDoesNotExist()
        ui.onNodeWithText("v = u + at").assertIsDisplayed()
        val retry = ui.onNode(hasText("Retry submission") and hasClickAction())
        retry.assertIsEnabled()
        assertTrue(retry.fetchSemanticsNode().boundsInRoot.height >= 48f)
        assertFullWidthOnCard("Retry submission")
        // Outlined: the fill is the card surface, not primary.
        val b = bounds("Retry submission")
        assertEquals(
            DarkColors.surface.toArgb(),
            bitmap().getPixel(b.left.toInt() + 12, b.center.y.toInt()),
        )
    }

    @Test
    fun submissionsUseStatusColoursAndFailedPollsAreErrors() {
        val owner = account.owner
        seed(
            Evaluation(owner, "a", "Momentum", 3, "j-a", "succeeded", "Correct method."),
            Evaluation(owner, "b", "Optics", 2, "j-b", "failed"),
            Evaluation(owner, "c", "Waves", 1, "j-c", "running"),
        )
        release.complete(Unit)
        render()
        await("Retry grading status")
        assertEquals(DarkColors.success, style("succeeded").color)
        assertEquals(DarkColors.error, style("failed").color)
        assertEquals(DarkColors.text2, style("running").color)
        // Feedback reads in the 17/29 reading style.
        assertEquals(17.sp, style("Correct method.").fontSize)
        assertEquals(29.sp, style("Correct method.").lineHeight)
        val failure = "Couldn’t complete the request. Check the server and connection."
        assertEquals(DarkColors.error, style(failure).color)
        // Only the row whose status refresh failed offers a status retry.
        assertEquals(
            1,
            ui.onAllNodes(hasText("Retry grading status") and hasClickAction())
                .fetchSemanticsNodes()
                .size,
        )
        assertTrue(bounds("Retry grading status").height >= 48f)
    }

    @Test
    fun lengthCountsCodePointsLikeTheContract() {
        assertEquals(2, scriptLength("∫\uD83D\uDE00"))
        assertEquals(8000, SCRIPT_LIMIT)
    }
}
