package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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

/** Registration and deletion forms on the Account screen (audit A-28, A-29, A-30). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccountFormsTest {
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
    private val label = "I confirm I am 18 or older."
    private lateinit var view: View

    @After
    fun close() {
        release.complete(Unit)
        http.close()
        db.close()
    }

    private fun render(current: StudyAccount?) {
        ui.setContent {
            view = LocalView.current
            StudyTheme { AccountPanel(http, db, current, privacy, false, {}) {} }
        }
    }

    private fun openRegistration() {
        render(null)
        ui.onNodeWithText("Server URL").performTextReplacement(origin)
        ui.onNodeWithText("Email").performTextInput("a@example.org")
        ui.onNodeWithText("Password").performTextInput(UUID.randomUUID().toString())
        ui.onNodeWithText("Create account").performScrollTo().performClick()
    }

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
    fun ageConfirmationIsOneLabelledCheckbox() {
        openRegistration()
        val toggles = ui.onAllNodes(isToggleable()).fetchSemanticsNodes()
        assertEquals(1, toggles.size)
        val row = toggles.single()
        assertEquals(Role.Checkbox, row.config.getOrNull(SemanticsProperties.Role))
        assertEquals(listOf(label), row.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertTrue(row.boundsInRoot.height >= 48f)

        val toggle = ui.onNode(isToggleable())
        toggle.assertIsOff()
        ui.onNodeWithText("Register").assertIsNotEnabled()
        // Tapping the label text, not only the box, toggles the confirmation.
        ui.onNodeWithText(label, useUnmergedTree = true).performClick()
        toggle.assertIsOn()
        ui.onNodeWithText("Register").assertIsEnabled()
        ui.onNodeWithText(label, useUnmergedTree = true).performClick()
        toggle.assertIsOff()
        ui.onNodeWithText("Register").assertIsNotEnabled()
    }

    @Test
    fun registrationControlsFollowTheFields() {
        openRegistration()
        val password = bounds("Password")
        val check = ui.onNode(isToggleable()).fetchSemanticsNode().boundsInRoot
        val register = bounds("Register")
        val back = bounds("Back to sign in")
        val privacyCard = bounds("Privacy and retention")
        assertTrue(password.bottom <= check.top)
        assertTrue(check.bottom <= register.top)
        assertTrue(register.bottom <= back.top)
        assertTrue("Register sits above the privacy card", back.bottom <= privacyCard.top)
        ui.onNodeWithText("Sign in").assertDoesNotExist()
    }

    @Test
    fun deletionConfirmationIsMarkedDestructive() {
        val account =
            StudyAccount(
                Session(
                    Backend(http, origin),
                    LoginResponse(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
                ),
                "$origin|student",
                db.worksheets(),
                "student@example.org",
            )
        render(account)
        ui.onNode(hasText("Delete account") and hasClickAction()).performScrollTo().performClick()
        val confirm = ui.onNodeWithText("Confirm deletion")
        confirm.assertIsNotEnabled()
        ui.onNodeWithText("Password").performTextInput(UUID.randomUUID().toString())
        confirm.assertIsEnabled()
        assertEquals(DarkColors.error, style("Delete account").color)

        val button = confirm.fetchSemanticsNode().boundsInRoot
        assertTrue(button.height >= 48f)
        val warning = bounds("Enter your password to retrieve the exact deadline after deletion.")
        val pixels = bitmap()
        // Filled in the error colour: sample the container left of the centred label.
        assertEquals(
            DarkColors.error.toArgb(),
            pixels.getPixel(button.left.toInt() + 12, button.center.y.toInt()),
        )
        // The warning, password and actions sit on one card outlined in the error colour.
        // The signed-in page gutter is 16 dp, so the card's 1 dp border is the pixel column at x =
        // 16, with the surface colour inside it.
        for (y in listOf(warning.center.y, button.center.y, bounds("Cancel").center.y)) {
            assertEquals(DarkColors.error.toArgb(), pixels.getPixel(16, y.toInt()))
            assertEquals(DarkColors.surface.toArgb(), pixels.getPixel(24, y.toInt()))
        }
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Confirm deletion").assertDoesNotExist()
        ui.onNodeWithText("Export my data").assertIsEnabled()
    }
}
