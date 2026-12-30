package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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

/**
 * Loading shows skeleton cards instead of spinners (audit A-18), and list screens use the 16 dp
 * gutter, 12 dp between cards and 32 dp between sections (A-17). Rendered at mdpi, so 1 dp is 1 px.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ListLayoutTest {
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

    /** A flow that never emits, so a screen stays in its loading state. */
    private fun <T> pending(): Flow<T> = flow { awaitCancellation() }

    private val loadingCards =
        object : Cards {
            override fun observe(): Flow<List<Card>> = pending()

            override suspend fun grade(id: Long, previous: Long, due: Long, days: Int) = 0

            override suspend fun add(card: Card) = 0L
        }

    private val loadingSessions =
        object : SavedSessions {
            override fun observe(): Flow<List<SavedSession>> = pending()

            override suspend fun save(session: SavedSession) = Unit
        }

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

    /** Indeterminate progress nodes: spinners and skeletons, not the review progress bar. */
    private val progress =
        SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo.Indeterminate,
        )

    /**
     * Checks that every progress node on screen is a skeleton card labelled [label], that there are
     * [count] of them, and that each is a level 1 card in the 16 dp gutter with surface-3 bars.
     */
    private fun assertSkeletons(label: String, count: Int) {
        val nodes = ui.onAllNodes(progress).fetchSemanticsNodes()
        assertEquals(count, nodes.size)
        val pixels = bitmap()
        nodes.forEach { node ->
            assertEquals(listOf(label), node.config[SemanticsProperties.ContentDescription])
            assertEquals(
                ProgressBarRangeInfo.Indeterminate,
                node.config[SemanticsProperties.ProgressBarRangeInfo],
            )
            val b = node.boundsInRoot
            assertEquals(16f, b.left, 0.5f)
            assertEquals(384f, b.right, 0.5f)
            val y = (b.top + 40).toInt()
            assertEquals(DarkColors.border.toArgb(), pixels.getPixel(16, y))
            assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y))
            // The 12 dp label bar starts inside the 16 dp card padding.
            assertEquals(
                DarkColors.surface3.toArgb(),
                pixels.getPixel(16 + 16 + 8, (b.top + 16 + 6).toInt()),
            )
        }
    }

    @Test
    fun libraryShowsSkeletonCardsWhileCardsLoad() {
        render { Library(loadingCards) }
        ui.onNodeWithText("Saved cards").assertExists()
        assertSkeletons("Loading cards", 2)
    }

    @Test
    fun savedSessionsShowSkeletonCardsWhileLoading() {
        render { SessionLibrary(loadingSessions) {} }
        assertSkeletons("Loading saved sessions", 3)
    }

    @Test
    fun reviewShowsAFlashcardSizedSkeletonBeforeCardsLoad() {
        render { Review(db.cards(), null) {} }
        val node = ui.onNode(progress).fetchSemanticsNode()
        assertEquals(listOf("Loading cards"), node.config[SemanticsProperties.ContentDescription])
        // The flashcard fills at least 60% of the 1200 dp viewport.
        assertTrue("height ${node.boundsInRoot.height}", node.boundsInRoot.height >= 720f)
        ui.onNodeWithText("All caught up").assertDoesNotExist()
    }

    /** Rows of page background at column [x] going down from [y] until something else draws. */
    private fun gapBelow(pixels: Bitmap, x: Int, y: Int): Int {
        val bg = DarkColors.bg.toArgb()
        var top = y
        while (pixels.getPixel(x, top) != bg) top++
        var bottom = top
        while (pixels.getPixel(x, bottom) == bg) bottom++
        return bottom - top
    }

    @Test
    fun worksheetsUseTheCompactGutterCardGapAndSectionGap() {
        val rows =
            listOf(
                Worksheet(account.owner, "a", "Optics", 5, status = "succeeded", updated = 2),
                Worksheet(account.owner, "b", "Waves", 3, status = "failed", updated = 1),
            )
        render { Assessment(account, rows, "Motion") {} }
        val pixels = bitmap()
        val submit = ui.onNodeWithText("Request worksheet").fetchSemanticsNode().boundsInRoot
        assertEquals(32f, submit.left, 0.5f)
        assertEquals(DarkColors.border.toArgb(), pixels.getPixel(16, submit.center.y.toInt()))
        assertEquals(DarkColors.bg.toArgb(), pixels.getPixel(15, submit.center.y.toInt()))

        // Section gap: the form card ends 16 dp under its button; "Requests" starts 32 dp later.
        val requests = ui.onNodeWithText("Requests").fetchSemanticsNode().boundsInRoot
        assertEquals(32f, requests.top - (submit.bottom + 16f), 1f)
        ui.onNode(hasText("Requests") and isHeading()).assertExists()

        // Card gap: 12 dp of page background between the two request cards, in the card column.
        val optics = ui.onNodeWithText("Optics").fetchSemanticsNode().boundsInRoot
        assertEquals(12, gapBelow(pixels, 200, optics.bottom.toInt()))
    }

    @Test
    fun libraryHeadingsStart32DpAfterThePreviousCard() {
        runBlocking { db.cards().add(Card("Force", "ma")) }
        render { Library(db.cards()) }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Force").fetchSemanticsNodes().isNotEmpty() }
        val save = ui.onNodeWithText("Save card").fetchSemanticsNode().boundsInRoot
        val heading = ui.onNodeWithText("Saved cards").fetchSemanticsNode().boundsInRoot
        // The New card form ends 16 dp under Save card; the heading text starts 32 dp later.
        assertEquals(32f, heading.top - (save.bottom + 16f), 1f)
    }
}
