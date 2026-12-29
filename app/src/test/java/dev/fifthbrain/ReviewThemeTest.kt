package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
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
import java.util.concurrent.TimeUnit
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
 * The review session against the Stitch flashcard reference (audit A-22, A-24) and its Library
 * entry with the due count (A-23), at mdpi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReviewThemeTest {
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
    private val now = TimeUnit.DAYS.toMillis(100)
    private var exits = 0
    private lateinit var view: View

    @Before
    fun seed() = runBlocking {
        db.cards().add(Card("Force", "ma"))
        db.cards().add(Card("Work", "Fd"))
        db.cards().add(Card("Later", "x", dueAt = now + TimeUnit.DAYS.toMillis(3)))
        Unit
    }

    @After fun close() = db.close()

    private fun render() {
        ui.setContent {
            view = LocalView.current
            StudyTheme {
                val cards by db.cards().observe().collectAsState(null)
                Review(db.cards(), cards, { now }) { exits++ }
            }
        }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Force").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun style(text: String): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style
    }

    private fun bounds(text: String, unmerged: Boolean = false) =
        ui.onNodeWithText(text, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot

    @Test
    fun promptSitsOnALabelledFlashcardWithRevealInThumbReach() {
        render()
        ui.onNodeWithContentDescription("Close review").assertIsDisplayed()
        ui.onNodeWithText("0 / 2").assertIsDisplayed()
        assertEquals(14.sp, style("0 / 2").fontSize)
        ui.onNodeWithText("My flashcards").assertIsDisplayed()
        ui.onNodeWithText("Answer").assertDoesNotExist()
        ui.onNodeWithText("Good").assertDoesNotExist()
        assertEquals(DarkColors.text2, style("Prompt").color)
        // The prompt reads in the 17/29 reading style.
        assertEquals(17.sp, style("Force").fontSize)
        assertEquals(29.sp, style("Force").lineHeight)

        // The card uses surface with a 1 dp border, radius lg, and fills 60% of the viewport.
        val card =
            ui.onNode(hasText("Force") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("card height ${card.height}", card.height >= 720f)
        val pixels = bitmap()
        val y = card.center.y.toInt()
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(card.left.toInt(), y))
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(card.left.toInt() + 8, y))
        assertEquals(DarkColors.bg.toArgb(), pixels.getPixel(card.left.toInt(), card.top.toInt()))

        // Reveal is a full-width 56 dp button at the bottom of the screen.
        val reveal = bounds("Reveal answer")
        assertTrue("reveal height ${reveal.height}", reveal.height >= 56f)
        assertTrue("reveal bottom ${reveal.bottom}", reveal.bottom >= 1200f - 32f)
        assertTrue(reveal.top >= card.bottom)
    }

    @Test
    fun revealShowsLabelledAnswerAndSrsGradesWithIntervals() {
        render()
        // Tapping the card flips it, like the reference.
        ui.onNodeWithText("Force").performClick()
        ui.onNodeWithText("Reveal answer").assertDoesNotExist()
        assertEquals(DarkColors.secondary, style("Answer").color)
        assertEquals(21.sp, style("ma").fontSize)
        assertEquals(28.sp, style("ma").lineHeight)

        val again = ui.onNode(hasText("Again") and hasClickAction())
        val good = ui.onNode(hasText("Good") and hasClickAction())
        again.assert(hasText("10m"))
        good.assert(hasText("1d"))
        val againBounds = again.fetchSemanticsNode().boundsInRoot
        val goodBounds = good.fetchSemanticsNode().boundsInRoot
        for (b in listOf(againBounds, goodBounds)) {
            assertTrue("grade height ${b.height}", b.height >= 56f)
            assertTrue("grade bottom ${b.bottom}", b.bottom >= 1200f - 32f)
        }
        assertEquals(againBounds.top, goodBounds.top, 0.5f)
        // Again is outlined in the SRS again (error) colour; Good is filled in SRS good (primary).
        assertEquals(DarkColors.srsAgain, style("Again").color)
        assertEquals(DarkColors.onPrimary, style("Good").color)
        val pixels = bitmap()
        assertEquals(
            DarkColors.srsGood.toArgb(),
            pixels.getPixel(goodBounds.left.toInt() + 12, goodBounds.center.y.toInt()),
        )
        assertEquals(
            DarkColors.bg.toArgb(),
            pixels.getPixel(againBounds.left.toInt() + 12, againBounds.center.y.toInt()),
        )
    }

    @Test
    fun gradingAdvancesProgressToCompletion() {
        render()
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNodeWithText("Good").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText("Work").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("1 / 2").assertIsDisplayed()
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNodeWithText("Again").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("All caught up").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("2 / 2").assertIsDisplayed()
        // Caught up names when the next card falls due: Work, graded Again, in 10 minutes.
        ui.onNodeWithText("Next card due in 10m.").assertIsDisplayed()
        assertEquals(DarkColors.text2, style("Next card due in 10m.").color)
        assertTrue(bounds("Back to library").height >= 48f)
        ui.onNodeWithText("Back to library").performClick()
        ui.onNodeWithContentDescription("Close review").performClick()
        assertEquals(2, exits)
        val saved = runBlocking { db.cards().observe().first() }
        assertEquals(1, saved.single { it.prompt == "Force" }.intervalDays)
        assertEquals(0, saved.single { it.prompt == "Work" }.intervalDays)
    }

    @Test
    fun saveFailureUsesTheErrorColourAndReenablesGrades() {
        val failing =
            object : Cards by db.cards() {
                override suspend fun grade(id: Long, previous: Long, due: Long, days: Int): Int =
                    throw android.database.sqlite.SQLiteException("full")
            }
        ui.setContent {
            StudyTheme { Review(failing, listOf(Card("Force", "ma", id = 1)), { now }) {} }
        }
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNodeWithText("Good").performClick()
        val message = "Couldn’t save review. Try again."
        ui.waitUntil(5000) { ui.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(DarkColors.error, style(message).color)
        assertEquals(14.sp, style(message).fontSize)
        ui.onNode(hasText("Good") and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun libraryEntryShowsTheDueCountAndTimeBeforeStarting() {
        ui.setContent { StudyTheme { Library(db.cards(), clock = { now }) } }
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("2 cards due · ~1 min").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(18.sp, style("2 cards due · ~1 min").fontSize)
        ui.onNodeWithText("All caught up").assertDoesNotExist()
        val start = ui.onNode(hasText("Start review") and hasClickAction())
        assertTrue(start.fetchSemanticsNode().boundsInRoot.height >= 48f)
        start.performClick()
        ui.onNodeWithText("0 / 2").assertIsDisplayed()
        ui.onNodeWithText("Force").assertIsDisplayed()
    }

    @Test
    fun libraryEntryWithNothingDueSaysCaughtUpWithTheNextDueTime() {
        val later =
            object : Cards by db.cards() {
                override fun observe() =
                    kotlinx.coroutines.flow.flowOf(
                        listOf(Card("Later", "x", id = 3, dueAt = now + TimeUnit.DAYS.toMillis(3)))
                    )
            }
        ui.setContent { StudyTheme { Library(later, clock = { now }) } }
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("All caught up").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Next card due in 3d.").assertIsDisplayed()
        assertEquals(DarkColors.text2, style("Next card due in 3d.").color)
        ui.onNodeWithText("Start review").assertDoesNotExist()
        ui.onNodeWithText("cards due", substring = true).assertDoesNotExist()
    }

    @Test
    fun dueSummaryRoundsTheEstimateUpToWholeMinutes() {
        assertEquals("1 card due · ~1 min", dueSummary(1))
        assertEquals("6 cards due · ~1 min", dueSummary(6))
        assertEquals("7 cards due · ~2 min", dueSummary(7))
        assertEquals("38 cards due · ~7 min", dueSummary(38))
        val due = listOf(Card("a", "b", dueAt = now + TimeUnit.HOURS.toMillis(5)))
        assertEquals("Next card due in 5h.", nextDue(due, now))
        assertEquals("No cards are due right now.", nextDue(emptyList(), now))
    }

    @Test
    fun intervalLabelsUseTheLargestWholeUnit() {
        assertEquals("1m", interval(0))
        assertEquals("10m", interval(TimeUnit.MINUTES.toMillis(10)))
        assertEquals("5h", interval(TimeUnit.HOURS.toMillis(5)))
        assertEquals("1d", interval(TimeUnit.DAYS.toMillis(1)))
        assertEquals("30d", interval(TimeUnit.DAYS.toMillis(30)))
    }
}
