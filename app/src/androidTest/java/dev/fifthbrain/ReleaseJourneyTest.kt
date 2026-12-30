package dev.fifthbrain

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseJourneyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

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

    private fun screenshot(name: String) {
        ui.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        instrumentation.targetContext.openFileOutput("$name.png", 0).use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test
    fun registerSignInChatSaveAndClear() {
        val mode = InstrumentationRegistry.getArguments().getString("journey")
        assumeTrue(mode == "fixture" || mode == "stack")
        val email = "android-${UUID.randomUUID()}@example.org"
        val password = "Aa9!" + UUID.randomUUID()
        await("Today’s plan")
        ui.onNodeWithContentDescription("Account").assertIsDisplayed().performClick()
        awaitField("Server URL", BuildConfig.API_BASE_URL)
        ui.onNode(hasText("Server URL") and hasSetTextAction())
            .assertIsEnabled()
            .assertTextContains(BuildConfig.API_BASE_URL)
        awaitField("Email")
        awaitField("Password")
        ui.onNodeWithText("Email").performTextInput(email)
        ui.onNodeWithText("Password").performTextInput(password)
        tap("Create account")
        ui.onNodeWithText("Register").assertIsNotEnabled()
        ui.onNodeWithText("I confirm I am 18 or older.").assertExists()
        ui.onNode(isToggleable()).performScrollTo().performClick()
        tap("Register")
        await("Registration submitted. Sign in to continue.")
        awaitField("Password")
        ui.onNodeWithText("Sign in").assertExists()
        ui.onNodeWithText("Password").performTextInput(password)
        tap("Sign in")
        // Sign-in lands on Today; the worksheet form is under Practice.
        await("Today’s plan")
        ui.onNodeWithText("Practice").assertIsDisplayed().performClick()
        await("Answer grading")
        if (mode == "stack" && BuildConfig.DEBUG) {
            ui.onNodeWithText("Request worksheet").assertIsNotEnabled()
            screenshot("assessment")
        }
        ui.onNodeWithText("Tutor").assertIsDisplayed().performClick()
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
        if (mode == "stack" && BuildConfig.DEBUG) screenshot("tutor-reply")
        tap("Save session")
        await("Session saved")
        ui.onNodeWithText("Review").assertIsDisplayed().performClick()
        ui.onNodeWithText("Question").performTextInput("Force")
        ui.onNodeWithText("Answer").performTextInput("ma")
        tap("Save card")
        await("Start review")
        tap("Start review")
        // Review buttons are pinned to the bottom of the screen, outside any scroll container.
        ui.onNodeWithText("Reveal answer").assertIsEnabled().performClick()
        ui.onNodeWithText("ma").assertExists()
        ui.onNodeWithText("Good").assertIsEnabled().performClick()
        await("All caught up")
        ui.onNodeWithText("Back to library").performClick()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Saved sessions"))
        tap("Saved sessions")
        await("What is two plus two?", true)
        ui.onNodeWithText("What is two plus two?", substring = true).performClick()
        await("All sessions")
        if (mode == "fixture") await("Four", true)
        ui.onNodeWithText("Today").assertIsDisplayed().performClick()
        ui.onNodeWithContentDescription("Account").assertIsDisplayed().performClick()
        ui.onNodeWithText(email).assertIsDisplayed()
        ui.onNodeWithText(BuildConfig.API_BASE_URL).assertIsDisplayed()
        ui.onNodeWithText("Export my data").assertIsEnabled()
        if (mode == "stack" && BuildConfig.DEBUG) screenshot("account")
        tap("Sign out")
        await("Sign in")
        ui.waitUntil(10000) {
            ui.onAllNodes(hasText("Review") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Review").assertIsDisplayed().performClick()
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
    }
}
