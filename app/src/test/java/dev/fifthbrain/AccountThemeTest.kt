package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.LightColors
import dev.fifthbrain.theme.StudyTheme
import dev.fifthbrain.theme.StudyType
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

/**
 * Signed-in Account after the Stitch reference (`12-account.png`, J8-02). Renders at mdpi so 1 dp
 * is 1 px: the page gutter is 16 px, so a card's 1 dp border is the pixel column at x = 16.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1600dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountThemeTest {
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
    private val privacy = Privacy(ApplicationProvider.getApplicationContext(), db)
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

    private fun render(dark: Boolean = true, busy: Boolean = false) {
        ui.setContent {
            view = LocalView.current
            StudyTheme(dark) { AccountPanel(http, db, account, privacy, busy, {}) {} }
        }
    }

    private fun bitmap(): Bitmap =
        ui.runOnIdle {
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }

    private fun bounds(text: String, substring: Boolean = false): Rect =
        ui.onNodeWithText(text, substring, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun styles(text: String): List<TextStyle> =
        ui.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
            layouts.single().layoutInput.style
        }

    private fun style(text: String) = styles(text).single()

    private val deleteButton
        get() = ui.onNode(hasText("Delete account") and hasClickAction())

    @Test
    fun sectionsFollowTheReferenceOrder() {
        render()
        val order =
            listOf(
                "Account",
                account.email,
                "Sign-in",
                "Sign-in method",
                "Server URL",
                "Data",
                "Export my data",
                "Session",
                "Sign out",
            )
        val tops = order.map { bounds(it).top }
        assertEquals(order.joinToString(), tops.sorted(), tops)
        val danger = ui.onAllNodesWithText("Delete account", useUnmergedTree = true)
        val title = danger[0].fetchSemanticsNode().boundsInRoot
        assertTrue(bounds("Sign out").bottom <= title.top)
        assertTrue(title.bottom <= deleteButton.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(
            deleteButton.fetchSemanticsNode().boundsInRoot.bottom <=
                bounds("Privacy and retention").top
        )
        // The page title and section labels are headings for TalkBack navigation.
        for (heading in listOf("Account", "Sign-in", "Data", "Session")) ui.onNode(
                hasText(heading) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
                useUnmergedTree = true,
            )
            .assertExists()
        // The old "Signed in as" label and the email as a separate row are gone (audit A-32).
        ui.onNodeWithText("Signed in as").assertDoesNotExist()
        ui.onAllNodesWithText(account.email).assertCountEquals(1)
    }

    @Test
    fun textUsesTheTypeScaleAndTextColours() {
        render()
        val type = StudyType.typography
        assertEquals(type.titleLarge.fontSize, style("Account").fontSize)
        assertEquals(type.titleLarge.lineHeight, style("Account").lineHeight)
        assertEquals(DarkColors.text, style("Account").color)
        assertEquals(type.titleMedium.fontSize, style(account.email).fontSize)
        assertEquals(DarkColors.text, style(account.email).color)
        assertEquals(DarkColors.text2, style("Signed in until you close the app").color)
        // Avatar initial in primary on a circle.
        assertEquals(DarkColors.primary, style("S").color)
        assertEquals(type.titleMedium.fontSize, style("S").fontSize)
        for (label in listOf("Sign-in", "Data", "Session", "Sign-in method", "Server URL")) {
            assertEquals(label, type.labelMedium.fontSize, style(label).fontSize)
            assertEquals(label, DarkColors.text2, style(label).color)
        }
        for (value in listOf(origin, "Email and password", "Export my data", "Sign out")) {
            assertEquals(value, type.bodyLarge.fontSize, style(value).fontSize)
            assertEquals(value, DarkColors.text, style(value).color)
        }
        val detail = "Your account data as a JSON file. Save it somewhere private."
        assertEquals(type.bodyMedium.fontSize, style(detail).fontSize)
        assertEquals(DarkColors.text2, style(detail).color)
        val (title, button) = styles("Delete account")
        assertEquals(type.titleMedium.fontSize, title.fontSize)
        assertEquals(DarkColors.error, title.color)
        assertEquals(DarkColors.error, button.color)
    }

    @Test
    fun cardsAreBorderedSurfacesInsideTheGutter() {
        render()
        val pixels = bitmap()
        for (text in listOf(account.email, origin, "Export my data", "Sign out")) {
            val box = bounds(text)
            val y = box.center.y.toInt()
            // 16 dp gutter and 16 dp card padding; the email follows the 48 dp avatar and a 16 dp
            // gap.
            assertEquals(text, if (text == account.email) 96f else 32f, box.left, 0.5f)
            assertEquals(text, DarkColors.bg.toArgb(), pixels.getPixel(8, y))
            assertEquals(text, DarkColors.border.toArgb(), pixels.getPixel(16, y))
            assertEquals(text, DarkColors.surface.toArgb(), pixels.getPixel(24, y))
            assertEquals(text, DarkColors.border.toArgb(), pixels.getPixel(view.width - 17, y))
        }
        // Sign-in rows are split by a border-coloured divider.
        val gap = ((bounds("Email and password").bottom + bounds("Server URL").top) / 2).toInt()
        val divider =
            (gap - 16..gap + 16).count { pixels.getPixel(100, it) == DarkColors.border.toArgb() }
        assertEquals(1, divider)
        // The danger card is outlined in the error colour, and so is its Delete account button.
        val warning = bounds("Export your data first.", substring = true)
        assertEquals(DarkColors.error.toArgb(), pixels.getPixel(16, warning.center.y.toInt()))
        assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, warning.center.y.toInt()))
        val button = deleteButton.fetchSemanticsNode().boundsInRoot
        assertTrue(button.height >= 48f)
        assertTrue("button hugs its label", button.width < view.width / 2f)
        val edge = (button.left.toInt()..button.left.toInt() + 3)
        assertTrue(
            edge.any { pixels.getPixel(it, button.center.y.toInt()) == DarkColors.error.toArgb() }
        )
        assertEquals(
            DarkColors.surface.toArgb(),
            pixels.getPixel(button.left.toInt() + 8, button.center.y.toInt()),
        )
    }

    @Test
    fun rowsAreTappableTargetsDisabledWhileBusy() {
        render()
        for (row in listOf("Export my data", "Sign out")) {
            val node = ui.onNode(hasText(row) and hasClickAction()).assertIsEnabled()
            val box = node.fetchSemanticsNode().boundsInRoot
            assertTrue(row, box.height >= 48f)
            // The whole row is the target: it spans the card inside its border.
            assertEquals(row, 17f, box.left, 1f)
        }
        deleteButton.assertIsEnabled().performClick()
        ui.onNodeWithText("Confirm deletion").assertExists()
        ui.onNodeWithText("Export my data").assertDoesNotExist()
    }

    @Test
    fun busyDisablesEveryAction() {
        render(busy = true)
        ui.onNode(hasText("Export my data") and hasClickAction()).assertIsNotEnabled()
        ui.onNode(hasText("Sign out") and hasClickAction()).assertIsNotEnabled()
        deleteButton.assertIsNotEnabled()
    }

    @Test
    fun lightSchemeUsesLightSurfacesAndBorders() {
        render(dark = false)
        val pixels = bitmap()
        val y = bounds("Export my data").center.y.toInt()
        assertEquals(LightColors.bg.toArgb(), pixels.getPixel(8, y))
        assertEquals(LightColors.border.toArgb(), pixels.getPixel(16, y))
        assertEquals(LightColors.surface.toArgb(), pixels.getPixel(24, y))
        assertEquals(LightColors.text2, style("Data").color)
        assertEquals(LightColors.error, styles("Delete account").first().color)
    }

    @Test
    fun avatarInitialComesFromTheEmail() {
        assertEquals("S", initial("student@example.org"))
        assertEquals("A", initial("  ._a@example.org"))
        assertEquals("7", initial("7@example.org"))
        assertEquals("?", initial(""))
    }
}
