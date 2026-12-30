package dev.fifthbrain

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The device journey: every bottom bar destination signed out, registration and sign-in, then every
 * signed-in screen, the tutor, card review, saved sessions, Account and sign-out. In stack mode on
 * a debug build it also captures each screen in the dark and light schemes into
 * `files/screens/<screen>_<dark|light>.png`; tools/release-journey.sh pulls them into
 * docs/screenshots and tools/screenshots.py names them in the README.
 */
@RunWith(AndroidJUnit4::class)
class ReleaseJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private val mode = InstrumentationRegistry.getArguments().getString("journey")
    private val capture = mode == "stack" && BuildConfig.DEBUG
    private val screens by lazy {
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "screens")
    }

    @After
    fun restoreScheme() {
        ui.runOnUiThread { Appearance.dark = true }
    }

    private fun await(label: String, substring: Boolean = false) {
        ui.waitUntil(60000) {
            ui.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitField(label: String, value: String = "") {
        val field = hasText(label) and hasSetTextAction() and isEnabled()
        val matcher = if (value.isEmpty()) field else field and hasText(value, substring = true)
        try {
            ui.waitUntil(60000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: ComposeTimeoutException) {
            // Report the screen as it was so a failure names the real state.
            val tree = runCatching { ui.onRoot().printToString() }.getOrDefault("unavailable")
            throw AssertionError(
                "No enabled \"$label\" field containing \"$value\"\n$tree",
                timeout,
            )
        }
    }

    private fun tap(label: String) {
        ui.onNodeWithText(label).performScrollTo().assertIsEnabled().performClick()
    }

    /** Opens a bottom bar destination by its label. */
    private fun bar(label: String) {
        ui.waitUntil(10000) {
            ui.onAllNodes(hasText(label) and isSelectable() and isEnabled())
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        ui.onNode(hasText(label) and isSelectable()).assertIsDisplayed().performClick()
        ui.onNode(hasText(label) and isSelectable()).assertIsSelected()
    }

    private fun fab() = ui.onNodeWithTag("voice-fab")

    private fun hideKeyboard() {
        val window = ui.activity.window
        ui.runOnUiThread {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.ime())
        }
        ui.waitUntil(5000) {
            var shown = false
            ui.runOnUiThread {
                shown =
                    ViewCompat.getRootWindowInsets(window.decorView)
                        ?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
            !shown
        }
    }

    private fun write(name: String) {
        val bitmap =
            checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        File(screens, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    /**
     * Captures the open screen as `<screen>_dark` and `<screen>_light`, flipping the scheme in
     * place, then returns to dark. Screen ids are literals so tools/screenshots.py can check its
     * list.
     */
    private fun shoot(screen: String) {
        if (!capture) return
        hideKeyboard()
        for (dark in listOf(true, false)) {
            ui.runOnUiThread { Appearance.dark = dark }
            ui.waitForIdle()
            // Let the system bars and the last frame settle before the capture.
            SystemClock.sleep(600)
            ui.waitForIdle()
            write("${screen}_${if (dark) "dark" else "light"}")
        }
        ui.runOnUiThread { Appearance.dark = true }
        ui.waitForIdle()
    }

    @Test
    fun registerSignInChatSaveAndClear() {
        assumeTrue(mode == "fixture" || mode == "stack")
        if (capture) {
            screens.deleteRecursively()
            check(screens.mkdirs())
        }
        val email = "android-${UUID.randomUUID()}@example.org"
        val password = "Aa9!" + UUID.randomUUID()

        // Signed out: Today with the bottom bar and mic FAB, then every bar destination.
        await("Today’s plan")
        listOf("Today", "Learn", "Tutor", "Practice", "Review").forEach {
            ui.onNode(hasText(it) and isSelectable()).assertIsDisplayed()
        }
        fab().assertIsDisplayed()
        // Wait for the deck to load so the capture shows the empty card, not its skeleton.
        await("No flashcards yet")
        shoot("today-signed-out")
        bar("Learn")
        await("Sign in to request worksheets and track your topics.")
        shoot("learn-signed-out")
        // Signed out, the mic FAB opens the Tutor sign-in card instead of recording.
        fab().assertIsDisplayed().performClick()
        await("Sign in to ask the tutor and save your chats.")
        ui.onNode(hasText("Tutor") and isSelectable()).assertIsSelected()
        fab().assertDoesNotExist()
        shoot("tutor-signed-out")
        bar("Practice")
        await("Sign in to request worksheets and track your topics.")
        shoot("practice-signed-out")
        bar("Review")
        await("Library")
        shoot("review-signed-out")
        bar("Today")
        await("Today’s plan")

        // Account: sign in, then registration.
        ui.onNodeWithContentDescription("Account").assertIsDisplayed().performClick()
        awaitField("Server URL", BuildConfig.API_BASE_URL)
        ui.onNode(hasText("Server URL") and hasSetTextAction())
            .assertIsEnabled()
            .assertTextContains(BuildConfig.API_BASE_URL)
        awaitField("Email")
        awaitField("Password")
        shoot("account-sign-in")
        ui.onNodeWithText("Email").performTextInput(email)
        ui.onNodeWithText("Password").performTextInput(password)
        tap("Create account")
        ui.onNodeWithText("Register").assertIsNotEnabled()
        ui.onNodeWithText("I confirm I am 18 or older.").assertExists()
        ui.onNode(isToggleable()).performScrollTo().performClick()
        shoot("account-register")
        tap("Register")
        await("Registration submitted. Sign in to continue.")
        awaitField("Password")
        ui.onNodeWithText("Sign in").assertExists()
        ui.onNodeWithText("Password").performTextInput(password)
        tap("Sign in")

        // Signed in: sign-in lands on Today.
        await("Today’s plan")
        ui.onNode(hasText("Today") and isSelectable()).assertIsSelected()
        fab().assertIsDisplayed()
        await("No flashcards yet")
        shoot("today")
        bar("Learn")
        await("Ask for a lesson")
        shoot("learn")
        bar("Practice")
        await("Answer grading")
        ui.onNodeWithText("Request worksheet").assertIsNotEnabled()
        shoot("worksheets")
        ui.onNode(hasText("Answer grading") and isSelectable()).performClick()
        ui.onNode(hasText("Answer grading") and isSelectable()).assertIsSelected()
        shoot("grading")
        ui.onNode(hasText("Worksheets") and isSelectable()).performClick()

        // Tutor: starters, then a text reply.
        bar("Tutor")
        fab().assertDoesNotExist()
        await("Start with a question")
        shoot("tutor-start")
        ui.onNodeWithText("Ask anything").performTextInput("What is two plus two?")
        tap("Send")
        await("Save session")
        ui.onNodeWithText("What is two plus two?").assertExists()
        ui.onNodeWithTag("tutor-answer")
            .assert(
                SemanticsMatcher("nonempty tutor response") { node ->
                    node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any {
                        it.text.isNotBlank()
                    }
                }
            )
        if (mode == "fixture") await("Four", true)
        shoot("tutor-reply")
        tap("Save session")
        await("Session saved")

        // Review: add a card, see it due on Today, and review it from Today's Start review.
        bar("Review")
        ui.onNodeWithText("Question").performTextInput("Force")
        ui.onNodeWithText("Answer").performTextInput("ma")
        tap("Save card")
        await("Start review")
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        shoot("library")
        bar("Today")
        await("Today’s plan")
        await("Start review")
        shoot("today-due")
        tap("Start review")
        // Review buttons are pinned to the bottom of the screen, outside any scroll container.
        await("Reveal answer")
        ui.onNode(hasText("Review") and isSelectable()).assertIsSelected()
        shoot("review-prompt")
        ui.onNodeWithText("Reveal answer").assertIsEnabled().performClick()
        ui.onNodeWithText("ma").assertExists()
        shoot("review-answer")
        ui.onNodeWithText("Good").assertIsEnabled().performClick()
        await("All caught up")
        shoot("review-done")
        ui.onNodeWithText("Back to library").performClick()

        // Saved sessions: the list, then the reopened chat.
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Saved sessions"))
        tap("Saved sessions")
        await("What is two plus two?", true)
        shoot("saved-sessions")
        ui.onNodeWithText("What is two plus two?", substring = true).performClick()
        await("All sessions")
        if (mode == "fixture") await("Four", true)
        shoot("saved-transcript")

        // Account: the signed-in overview, the deletion confirmation (cancelled), then sign-out.
        bar("Today")
        ui.onNodeWithContentDescription("Account").assertIsDisplayed().performClick()
        ui.onNodeWithText(email).assertIsDisplayed()
        ui.onNodeWithText(BuildConfig.API_BASE_URL).assertIsDisplayed()
        ui.onNodeWithText("Export my data").assertIsEnabled()
        shoot("account")
        ui.onNode(hasText("Delete account") and hasClickAction()).performScrollTo().performClick()
        await("Confirm deletion")
        ui.onNodeWithText("Confirm deletion").performScrollTo()
        shoot("account-delete")
        tap("Cancel")
        tap("Sign out")
        await("Sign in")
        bar("Review")
        // The empty state sits below the Saved cards heading, so scroll to it once the
        // cleared deck has loaded, then back up to the Saved sessions row.
        val list = ui.onNode(hasScrollToIndexAction())
        ui.waitUntil(10000) {
            runCatching {
                    list.performScrollToNode(hasText("Add your first card to study offline."))
                }
                .isSuccess
        }
        list.performScrollToNode(hasText("Saved sessions"))
        tap("Saved sessions")
        await("Save a completed tutor chat to read it offline.")
        shoot("saved-sessions-empty")
    }
}
