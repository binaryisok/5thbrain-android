package dev.fifthbrain

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.app.ActivityOptionsCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.LightColors
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The bottom bar and mic FAB of the app shell after the Stitch shell reference (J0-01, audit A-01),
 * rendered through the app root.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudyShellTest {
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
    // A closed loopback port, so the tutor socket of the signed-in root fails at once.
    private val origin = "https://127.0.0.1:9"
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
    /** Permissions the screen asked for, each answered with a denial. */
    private val requested = mutableListOf<Any?>()
    private val registry =
        object : ActivityResultRegistryOwner {
            override val activityResultRegistry =
                object : ActivityResultRegistry() {
                    override fun <I, O> onLaunch(
                        requestCode: Int,
                        contract: ActivityResultContract<I, O>,
                        input: I,
                        options: ActivityOptionsCompat?,
                    ) {
                        requested += input
                        dispatchResult(requestCode, false)
                    }
                }
        }
    private lateinit var view: View

    @After
    fun close() {
        http.close()
        db.close()
    }

    private fun render(signedIn: StudyAccount? = null, dark: Boolean = true) {
        ui.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                StudyTheme(dark) { Study(db, signedIn) }
            }
        }
        ui.waitForIdle()
    }

    private fun item(label: String) = ui.onNode(hasText(label) and isSelectable())

    private fun open(label: String) {
        item(label).performClick()
        ui.waitForIdle()
    }

    /** Account opens from the button in Today's header, and no bar item is selected there. */
    private fun openAccount() {
        ui.onNodeWithContentDescription("Account").performClick()
        ui.waitForIdle()
        for (page in barPages) item(page.label).assertIsNotSelected()
    }

    private fun bounds(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot

    /** The icon and label inside the pill of [page], without the pill's own padding. */
    private fun pill(page: Page) =
        bounds(ui.onNodeWithTag("nav-pill-${page.name}", useUnmergedTree = true))

    private val fab
        get() = ui.onNodeWithContentDescription("Ask the tutor by voice")

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun Bitmap.at(x: Float, y: Float) = getPixel(x.toInt(), y.toInt())

    @Test
    fun fiveLabelledItemsInReferenceOrderFitAlongTheBottomAt320dp() {
        render()
        val labels = listOf("Today", "Learn", "Tutor", "Practice", "Review")
        assertEquals(labels, barPages.map { it.label })
        // Account sits behind Today's header button, not in the bar.
        item("Account").assertDoesNotExist()
        val slots = labels.map { bounds(item(it)) }
        // Left to right, equal slots, along the bottom edge of the 640 dp window.
        slots.zipWithNext().forEach { (a, b) -> assertTrue(a.right <= b.left + 0.5f) }
        for ((label, slot) in labels.zip(slots)) {
            assertEquals(label, slots[0].width, slot.width, 1f)
            assertTrue("$label height ${slot.height}", slot.height >= 48f)
            assertTrue("$label slot $slot", slot.left >= 0f && slot.right <= 320f)
            assertEquals(label, 640f - 8f, slot.bottom, 0.5f)

            // Today's app bar also reads "Today", so take the label inside the bar item.
            val text =
                ui.onNode(hasText(label) and hasAnyAncestor(isSelectable()), useUnmergedTree = true)
            val layouts = mutableListOf<TextLayoutResult>()
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(label, 1, layout.lineCount)
            assertTrue(label, layout.multiParagraph.maxIntrinsicWidth <= layout.size.width)
            val shown = bounds(text)
            assertTrue(
                "$label text $shown in $slot",
                shown.left >= slot.left && shown.right <= slot.right,
            )
        }
        // The default page is Today, and only its item is selected.
        item("Today").assertIsSelected()
        for (label in labels - "Today") item(label).assertIsNotSelected()
        // No top tab row remains: the first thing on screen is Today's own app bar title.
        val title = bounds(ui.onNode(isHeading() and hasText("Today")))
        assertTrue("title at ${title.top}", title.top < 48f)
    }

    @Test fun selectedItemDrawsAPrimaryContainerPillInTheDarkScheme() = selectedPill(dark = true)

    @Test fun selectedItemDrawsAPrimaryContainerPillInTheLightScheme() = selectedPill(dark = false)

    private fun selectedPill(dark: Boolean) {
        run {
            render(dark = dark)
            open("Learn")
            item("Learn").assertIsSelected()
            item("Review").assertIsNotSelected()
            val container = if (dark) DarkColors.primaryContainer else LightColors.primaryContainer
            val bar = if (dark) DarkColors.surface2 else LightColors.surface2
            // Sample the pill's 6 dp top padding above the icon, and the slot edge beside it.
            val selected = pill(Page.Learn)
            val other = pill(Page.Library)
            val pixels = bitmap()
            assertEquals(container.toArgb(), pixels.at(selected.center.x, selected.top - 3))
            assertEquals(bar.toArgb(), pixels.at(other.center.x, other.top - 3))
            assertEquals(bar.toArgb(), pixels.at(bounds(item("Learn")).left + 1, selected.center.y))
            val learn = labelColor("Learn")
            val review = labelColor("Review")
            assertEquals(
                (if (dark) DarkColors.onPrimaryContainer else LightColors.onPrimaryContainer)
                    .toArgb(),
                learn,
            )
            assertEquals((if (dark) DarkColors.text2 else LightColors.text2).toArgb(), review)
        }
    }

    private fun labelColor(label: String): Int {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style.color.toArgb()
    }

    @Test
    fun micFabFloatsAboveTheBarAtTheEndAndOpensTheTutor() {
        render()
        fab.assertIsDisplayed().assertHasClickAction()
        val button = bounds(fab)
        val bar = bounds(item("Review"))
        assertEquals(56f, button.width, 0.5f)
        assertEquals(56f, button.height, 0.5f)
        assertEquals(320f - 16f, button.right, 0.5f)
        // 16 dp above the bar, whose items sit 8 dp inside its top edge.
        assertEquals(bar.top - 8f - 16f, button.bottom, 0.5f)
        val pixels = bitmap()
        assertEquals(DarkColors.primary.toArgb(), pixels.at(button.center.x, button.top + 8f))
        assertEquals(DarkColors.primary.toArgb(), pixels.at(button.left + 8f, button.center.y))
        // Round: the corner of its bounds shows the page, not the button.
        assertNotEquals(DarkColors.primary.toArgb(), pixels.at(button.left + 2f, button.top + 2f))

        // Signed out, it opens the Tutor's sign-in card and asks for nothing.
        fab.performClick()
        ui.waitForIdle()
        item("Tutor").assertIsSelected()
        ui.onNodeWithText("Sign in to ask the tutor and save your chats.").assertIsDisplayed()
        assertEquals(emptyList<Any?>(), requested)
    }

    @Test
    fun micFabStartsAVoiceQuestionOnceWhenSignedIn() {
        render(account)
        open("Review")
        fab.performClick()
        ui.waitForIdle()
        item("Tutor").assertIsSelected()
        ui.onNodeWithTag("tutor-composer").assertIsDisplayed()
        assertEquals(listOf<Any?>(Manifest.permission.RECORD_AUDIO), requested)
        ui.onNodeWithText("Microphone permission is needed to record.").assertIsDisplayed()
        // The request is spent: coming back to Tutor through the bar does not record again.
        open("Today")
        openAccount()
        open("Tutor")
        assertEquals(1, requested.size)
        ui.onNodeWithText("Microphone permission is needed to record.").assertDoesNotExist()
    }

    @Test
    fun micFabStaysOffTutorAndScreensWithABottomAction() {
        runBlocking { db.cards().add(Card("Force", "ma")) }
        render(account)
        fab.assertIsDisplayed()
        // Tutor has the composer mic.
        open("Tutor")
        fab.assertDoesNotExist()
        // Practice and Account keep it.
        open("Practice")
        fab.assertIsDisplayed()
        open("Today")
        openAccount()
        fab.assertIsDisplayed()
        // Signed-in Learn pins its practice bar to the bottom.
        open("Learn")
        ui.onNodeWithText("Practice with a worksheet").assertIsDisplayed()
        fab.assertDoesNotExist()
        // A review session keeps the grading buttons at the bottom.
        open("Review")
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Start review").fetchSemanticsNodes().isNotEmpty()
        }
        fab.assertIsDisplayed()
        ui.onNode(hasText("Start review") and hasClickAction()).performClick()
        ui.waitForIdle()
        ui.onNodeWithText("Reveal answer").assertIsDisplayed()
        fab.assertDoesNotExist()
        ui.onNodeWithText("Reveal answer").performClick()
        val good = bounds(ui.onNode(hasText("Good", substring = true) and hasClickAction()))
        assertTrue("Good at $good", good.bottom <= bounds(item("Review")).top)
        // Leaving the session brings it back.
        ui.onNodeWithContentDescription("Close review", substring = true).performClick()
        ui.waitForIdle()
        fab.assertIsDisplayed()
    }
}
