package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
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
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Library after the Stitch collections and review home references (`09-library-collections.png`,
 * `13-flashcards-review-home.png`) and Learn after the roadmap and reader references
 * (`04-lesson-roadmap.png`, `10-learn-lesson-reader.png`). Renders at mdpi so 1 dp is 1 px: the
 * page gutter is 16 px, so a full-width card's 1 dp border is the pixel column at x = 16.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1600dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryLearnThemeTest {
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
    private val now = 1_800_000_000_000L
    private val type = StudyType.typography
    private lateinit var view: View

    @After
    fun close() {
        http.close()
        db.close()
    }

    private fun render(content: @Composable () -> Unit) {
        ui.setContent {
            view = LocalView.current
            StudyTheme(content = content)
        }
    }

    private fun library() = render {
        Library(db.cards(), account, sessions = db.sessions(), clock = { now })
    }

    private fun await(text: String) =
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun bounds(text: String, substring: Boolean = false): Rect =
        ui.onNodeWithText(text, substring, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun style(text: String, substring: Boolean = false): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(text, substring, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style
    }

    /** A full-width level 1 card: page background, border, then surface left of [text]. */
    private fun assertOnLevelCard(text: String, pixels: Bitmap = bitmap(), left: Float = 32f) {
        val box = bounds(text)
        val y = box.center.y.toInt()
        assertEquals(text, left, box.left, 0.5f)
        assertEquals(text, DarkColors.bg.toArgb(), pixels.getPixel(8, y))
        assertEquals(text, DarkColors.border.toArgb(), pixels.getPixel(16, y))
        assertEquals(text, DarkColors.surface.toArgb(), pixels.getPixel(24, y))
        assertEquals(text, DarkColors.border.toArgb(), pixels.getPixel(view.width - 17, y))
    }

    private fun assertHeading(text: String) =
        ui.onNode(isHeading() and hasText(text), useUnmergedTree = true).assertExists()

    @Test
    fun libraryTitleSectionsAndEmptyStateFollowTheReference() {
        library()
        await("Add your first card to study offline.")
        // The title names the tab (audit A-21) and uses the Account title style.
        assertHeading("Library")
        assertEquals(type.titleLarge.fontSize, style("Library").fontSize)
        assertEquals(DarkColors.text, style("Library").color)
        ui.onNodeWithText("JEE study").assertDoesNotExist()
        assertHeading("Saved cards")
        assertEquals(type.titleMedium.fontSize, style("Saved cards").fontSize)
        assertEquals(DarkColors.text2, style("0 cards").color)
        assertEquals(type.labelMedium.fontSize, style("0 cards").fontSize)

        val pixels = bitmap()
        assertOnLevelCard("New card", pixels)
        assertOnLevelCard("Saved sessions", pixels)
        assertEquals(type.titleMedium.fontSize, style("New card").fontSize)
        assertTrue(
            ui.onNode(hasText("Save card") and hasClickAction())
                .fetchSemanticsNode()
                .boundsInRoot
                .height >= 48f
        )
        // Top to bottom: title, new card form, saved sessions row, saved cards section.
        val order = listOf("Library", "New card", "Saved sessions", "Saved cards")
        val tops = order.map { bounds(it).top }
        assertEquals(order.joinToString(), tops.sorted(), tops)
        // The empty state is one muted line on a card.
        val empty = "Add your first card to study offline."
        assertEquals(DarkColors.text2, style(empty).color)
    }

    @Test
    fun savedSessionsIsAFullWidthRowThatOpensTheList() {
        library()
        await("Saved sessions")
        val row = ui.onNode(hasText("Saved sessions") and hasClickAction())
        val box = row.fetchSemanticsNode().boundsInRoot
        assertTrue(box.height >= 48f)
        assertEquals(16f, box.left, 0.5f)
        assertEquals(400f - 16f, box.right, 0.5f)
        assertEquals(DarkColors.text, style("Saved sessions").color)
        assertEquals(DarkColors.text2, style("Read saved tutor chats offline.").color)
        row.performClick()
        await("Save a completed tutor chat to read it offline.")
    }

    @Test
    fun worksheetTopicsAreTwoColumnCollectionCards() {
        runBlocking {
            db.worksheets().save(Worksheet(account.owner, "a", "Optics", 5, "j", "succeeded", 3))
            db.worksheets().save(Worksheet(account.owner, "b", "Kinematics", 1, "k", "failed", 2))
            db.worksheets().save(Worksheet(account.owner, "c", "Waves", 8, null, null, 1))
        }
        library()
        await("Waves")
        assertHeading("Worksheet topics")
        assertEquals(DarkColors.text2, style("3 topics").color)
        // The first two topics share a row; the third starts the next row in the first column.
        val optics = bounds("Optics")
        val kinematics = bounds("Kinematics")
        val waves = bounds("Waves")
        assertEquals(optics.top, kinematics.top, 0.5f)
        assertEquals(32f, optics.left, 0.5f)
        // Each column is (400 - 2 * 16 - 12) / 2 = 178 dp wide, so the second starts at 206.
        assertEquals(206f + 16f, kinematics.left, 0.5f)
        assertEquals(32f, waves.left, 0.5f)
        assertTrue(waves.top > optics.bottom)
        val (left, right) =
            listOf("Optics", "Kinematics").map {
                ui.onNode(hasClickAction() and hasText(it)).fetchSemanticsNode().boundsInRoot
            }
        assertEquals("equal heights in a row", left.height, right.height, 0.5f)
        val pixels = bitmap()
        val y = optics.center.y.toInt()
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(16, y))
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y))
        assertEquals(DarkColors.bg.toArgb(), pixels.getPixel(200, y))
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(206, y))

        assertEquals(type.titleSmall.fontSize, style("Optics").fontSize)
        assertEquals(DarkColors.text2, style("5 questions").color)
        assertEquals(DarkColors.text2, style("1 question").color)
        assertEquals(DarkColors.success, style("succeeded").color)
        assertEquals(DarkColors.error, style("failed").color)
        assertEquals(DarkColors.text2, style("Unconfirmed").color)

        // Tapping a topic drafts a card from it; topics then wait until the draft is used.
        ui.onNode(hasClickAction() and hasText("Optics")).performClick()
        ui.onNodeWithText("Question").assert(hasText("Optics", substring = true))
        ui.onNode(hasClickAction() and hasText("Waves")).assertIsNotEnabled()
    }

    @Test
    fun savedCardsAreBookmarkRowsWithDueLabels() {
        runBlocking {
            db.cards().add(Card("Force", "ma", dueAt = now))
            db.cards().add(Card("Work", "Fd", dueAt = now + TimeUnit.DAYS.toMillis(3)))
        }
        var asked = ""
        render { Library(db.cards(), account, { asked = it }, db.sessions(), clock = { now }) }
        await("Work")
        ui.onNodeWithText("2 cards").assertExists()
        // The review entry is a level 1 card at the top (J7-01).
        assertOnLevelCard("1 card due · ~1 min")
        ui.onNodeWithText("Work").performScrollTo()
        ui.onNodeWithText("Force").performScrollTo()
        ui.onNodeWithText("Due now").assertExists()
        ui.onNodeWithText("Due in 3d").assertExists()
        assertEquals(DarkColors.text2, style("Due now").color)
        assertEquals(type.labelMedium.fontSize, style("Due now").fontSize)
        assertEquals(type.bodyLarge.fontSize, style("Force").fontSize)
        assertEquals(DarkColors.text, style("Force").color)
        assertEquals(type.bodyMedium.fontSize, style("ma").fontSize)
        assertEquals(DarkColors.text2, style("ma").color)
        assertOnLevelCard("Force")
        // Due label, prompt and answer read top to bottom.
        assertTrue(bounds("Due now").bottom <= bounds("Force").top)
        assertTrue(bounds("Force").bottom <= bounds("ma").top)
        val ask = ui.onAllNodes(hasText("Ask tutor") and hasClickAction())
        ask.assertCountEquals(2)
        assertTrue(ask[0].fetchSemanticsNode().boundsInRoot.height >= 48f)
        // Cards list newest first, so the second Ask tutor belongs to Force.
        ask[1].performClick()
        assertEquals("Force", asked)
    }

    @Test
    fun signedOutCardsHaveNoTutorAction() {
        runBlocking { db.cards().add(Card("Force", "ma", dueAt = now)) }
        render { Library(db.cards(), clock = { now }) }
        await("Force")
        ui.onNodeWithText("Ask tutor").assertDoesNotExist()
    }

    @Test
    fun dueLabelsAndCountsReadNaturally() {
        assertEquals("1 card", count(1, "card"))
        assertEquals("0 cards", count(0, "card"))
        assertEquals("12 questions", count(12, "question"))
        assertEquals("Due now", dueLabel(Card("a", "b", dueAt = now), now))
        assertEquals("Due now", dueLabel(Card("a", "b", dueAt = now - 1), now))
        assertEquals("Due in 10m", dueLabel(Card("a", "b", dueAt = now + 600_000), now))
        assertEquals(
            "Due in 2d",
            dueLabel(Card("a", "b", dueAt = now + TimeUnit.DAYS.toMillis(2)), now),
        )
    }

    private fun learn(
        rows: () -> List<Worksheet>,
        drafted: (String) -> Unit = {},
        practice: () -> Unit = {},
    ) = render {
        var topic by remember { mutableStateOf("") }
        Learn(rows(), topic, { topic = it }, drafted, practice)
    }

    @Test
    fun learnTitleFormAndEmptyStateUseLevelCards() {
        learn({ emptyList() })
        assertHeading("Learn")
        ui.onNodeWithText("Study topics").assertDoesNotExist()
        assertEquals(type.titleLarge.fontSize, style("Learn").fontSize)
        assertEquals(DarkColors.text2, style("Ask for a lesson or", substring = true).color)
        assertHeading("Previous topics")
        val pixels = bitmap()
        assertOnLevelCard("Ask for a lesson", pixels)
        val empty = "No topics yet. Request a worksheet to see its topic here."
        assertEquals(DarkColors.text2, style(empty).color)
        ui.onNode(hasText("Draft tutor question") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun previousTopicsFollowTheRoadmapPath() {
        val rows =
            listOf(
                Worksheet(account.owner, "a", "Kinematics", 10, "j", "failed", 2),
                Worksheet(account.owner, "b", "Kinematics", 5, "k", "succeeded", 1),
                Worksheet(account.owner, "c", "Optics", 8),
            )
        var drafted = ""
        learn({ rows }, { drafted = it })
        ui.onAllNodesWithText("Kinematics").assertCountEquals(1)
        ui.onNodeWithText("2 topics").assertExists()
        // Each topic card sits right of a 32 dp node and a 12 dp gap: 16 + 32 + 12 = 60.
        val card =
            ui.onNode(hasClickAction() and hasText("Optics")).fetchSemanticsNode().boundsInRoot
        assertEquals(60f, card.left, 1f)
        assertEquals(400f - 16f, card.right, 0.5f)
        assertEquals(76f, bounds("Optics").left, 0.5f)
        val pixels = bitmap()
        val node = bounds("Optics").center.y.toInt()
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(60, node))
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(68, node))
        // The node's centre dot takes the status colour: error for failed, muted for unconfirmed.
        val kinematics =
            ui.onNode(hasClickAction() and hasText("Kinematics")).fetchSemanticsNode().boundsInRoot
        assertEquals(DarkColors.error.toArgb(), pixels.getPixel(32, (kinematics.top + 16).toInt()))
        assertEquals(DarkColors.text2.toArgb(), pixels.getPixel(32, (card.top + 16).toInt()))
        // A connector joins the first node to the next; the last node has none.
        val line = { y: Float ->
            (31..32).any { pixels.getPixel(it, y.toInt()) == DarkColors.border.toArgb() }
        }
        assertTrue(line(kinematics.bottom - 4))
        assertTrue(!line(card.bottom - 4))

        assertEquals(type.titleSmall.fontSize, style("Optics").fontSize)
        assertEquals(DarkColors.error, style("failed").color)
        assertEquals(DarkColors.text2, style("Unconfirmed").color)
        assertEquals(DarkColors.text2, style("10 questions").color)
        assertEquals(type.labelMedium.fontSize, style("10 questions").fontSize)

        ui.onNode(hasClickAction() and hasText("Optics")).performClick()
        ui.onNode(hasText("Draft tutor question") and hasClickAction())
            .assertIsEnabled()
            .performClick()
        assertEquals(
            "Teach me Optics for JEE with a worked example and a practice question.",
            drafted,
        )
    }

    @Test
    fun practiceSitsInABottomActionBar() {
        var practiced = 0
        learn({ emptyList() }, practice = { practiced++ })
        val root = ui.onRoot().fetchSemanticsNode().boundsInRoot
        val button =
            ui.onNode(hasText("Practice with a worksheet") and hasClickAction())
                .fetchSemanticsNode()
                .boundsInRoot
        assertTrue(button.height >= 48f)
        assertEquals(16f, button.left, 0.5f)
        assertEquals(root.right - 16f, button.right, 0.5f)
        assertEquals(root.bottom - 16f, button.bottom, 1f)
        // A border-coloured divider runs above the bar.
        val pixels = bitmap()
        val divider = (button.top - 16f).toInt() - 1
        assertTrue(
            (divider - 1..divider + 1).any {
                pixels.getPixel(100, it) == DarkColors.border.toArgb()
            }
        )
        ui.onNode(hasText("Practice with a worksheet") and hasClickAction()).performClick()
        assertEquals(1, practiced)
    }
}
