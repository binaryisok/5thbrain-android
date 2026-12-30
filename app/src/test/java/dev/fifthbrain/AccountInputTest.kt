package dev.fifthbrain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.autofill.AutofillTree
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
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

/**
 * Sign-in field input types (audit A-31) and the scheduled-deletion notice (audit A-33) on the
 * signed-out Account screen.
 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountInputTest {
    @get:Rule val ui = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db =
        Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java)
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
    private val secret = UUID.randomUUID().toString()
    private lateinit var view: View
    private lateinit var tree: AutofillTree

    @After
    fun close() {
        release.complete(Unit)
        http.close()
        db.close()
        context.getSharedPreferences("deletion", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun render(privacy: Privacy = Privacy(context, db)) {
        ui.setContent {
            view = LocalView.current
            tree = LocalAutofillTree.current
            var busy by remember { mutableStateOf(false) }
            StudyTheme { AccountPanel(http, db, null, privacy, busy, { busy = it }) {} }
        }
    }

    private fun fill() {
        ui.onNodeWithText("Server URL").performTextReplacement(origin)
        ui.onNodeWithText("Email").performTextInput("a@example.org")
        ui.onNodeWithText("Password").performTextInput(secret)
    }

    /** The editor the focused field opens, as the soft keyboard sees it. */
    private fun editor(label: String): EditorInfo {
        ui.onNodeWithText(label).performClick()
        return ui.runOnIdle { EditorInfo().also { checkNotNull(view.onCreateInputConnection(it)) } }
    }

    /** How Privacy stores the blocked account's email. */
    private fun accountKey(email: String) =
        java.util.Base64.getEncoder()
            .encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(email.toByteArray())
            )

    private val sending
        get() = ui.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))

    private fun bounds(text: String) = ui.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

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

    @Test
    fun emailFieldOpensTheEmailKeyboardWithNext() {
        render()
        val info = editor("Email")
        assertEquals(InputType.TYPE_CLASS_TEXT, info.inputType and InputType.TYPE_MASK_CLASS)
        assertEquals(
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            info.inputType and InputType.TYPE_MASK_VARIATION,
        )
        assertTrue(info.inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT == 0)
        assertEquals(EditorInfo.IME_ACTION_NEXT, info.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun passwordFieldOpensThePasswordKeyboardWithDone() {
        render()
        val info = editor("Password")
        assertEquals(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            info.inputType and InputType.TYPE_MASK_VARIATION,
        )
        assertEquals(EditorInfo.IME_ACTION_DONE, info.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun emailAndPasswordAreOfferedToAutofill() {
        render()
        val nodes = ui.runOnIdle { tree.children.values.toList() }
        assertEquals(
            setOf(listOf(AutofillType.EmailAddress), listOf(AutofillType.Password)),
            nodes.map { it.autofillTypes }.toSet(),
        )
        // A password manager's fill reaches the fields.
        ui.runOnIdle {
            nodes.forEach {
                tree.performAutofill(
                    it.id,
                    if (it.autofillTypes == listOf(AutofillType.EmailAddress)) "b@example.org"
                    else secret,
                )
            }
        }
        ui.onNodeWithText("b@example.org").assertExists()
        ui.onNodeWithContentDescription("Show password").performClick()
        ui.onNodeWithText(secret).assertExists()
    }

    @Test
    fun passwordRevealToggles() {
        render()
        fill()
        // Masked by default: the typed text is not on screen.
        ui.onNodeWithText(secret).assertDoesNotExist()
        val show = ui.onNodeWithContentDescription("Show password")
        val node = show.fetchSemanticsNode()
        assertTrue(node.touchBoundsInRoot.height >= 48f)
        show.performClick()
        ui.onNodeWithText(secret).assertExists()
        ui.onNodeWithContentDescription("Hide password").performClick()
        ui.onNodeWithText(secret).assertDoesNotExist()
        ui.onNodeWithContentDescription("Show password").assertExists()
    }

    @Test
    fun doneOnThePasswordSignsInOnlyWhenTheFormIsReady() {
        render()
        ui.onNodeWithText("Server URL").performTextReplacement(origin)
        ui.onNodeWithText("Password").performTextInput(secret)
        // No email yet: Done does nothing.
        ui.onNodeWithText("Password").performImeAction()
        sending.assertDoesNotExist()
        ui.onNodeWithText("Email").performTextInput("a@example.org")
        ui.onNodeWithText("Password").performImeAction()
        sending.assertExists()
        ui.onNodeWithText("Sign in").assertIsNotEnabled()
    }

    @Test
    fun doneOnThePasswordRegistersOnlyAfterTheAgeConfirmation() {
        render()
        fill()
        ui.onNodeWithText("Create account").performScrollTo().performClick()
        ui.onNodeWithText("Password").performImeAction()
        sending.assertDoesNotExist()
        ui.onNode(isToggleable()).performClick()
        ui.onNodeWithText("Password").performImeAction()
        sending.assertExists()
    }

    @Test
    fun scheduledDeletionIsAnErrorCardWithAFullWidthExport() {
        context
            .getSharedPreferences("deletion", Context.MODE_PRIVATE)
            .edit()
            .putString("origin", origin)
            .putString("account", accountKey("a@example.org"))
            .putString("deadline", "2099-01-01T00:00:00Z")
            .commit()
        render()
        ui.onNodeWithText("Server URL").performTextReplacement(origin)
        val title = "Account scheduled for deletion"
        assertEquals(DarkColors.error, style(title).color)
        ui.onNodeWithText("Restore before", substring = true).assertExists()

        // One Export data button, on the card, above the fields it needs.
        assertEquals(1, ui.onAllNodesWithText("Export data").fetchSemanticsNodes().size)
        val export = ui.onNode(hasText("Export data") and hasClickAction())
        export.assertIsNotEnabled()
        val button = export.fetchSemanticsNode().boundsInRoot
        assertTrue(button.height >= 48f)
        // The signed-out gutter is 16 dp and the card padding 16 dp.
        assertEquals(32f, button.left, 0.5f)
        assertEquals(400f - 32f, button.right, 0.5f)
        assertTrue(button.bottom <= bounds("Email").top)

        // The card is outlined in the error colour around the notice and the button.
        val pixels = bitmap()
        for (y in listOf(bounds(title).center.y, button.center.y)) {
            assertEquals(DarkColors.error.toArgb(), pixels.getPixel(16, y.toInt()))
            assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y.toInt()))
        }

        ui.onNodeWithText("Email").performTextInput("a@example.org")
        ui.onNodeWithText("Password").performTextInput(secret)
        export.assertIsEnabled()
    }
}
