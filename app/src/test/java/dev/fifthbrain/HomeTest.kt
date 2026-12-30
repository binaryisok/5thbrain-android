package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class TestStudyApp : StudyApp() {
    override val database by lazy {
        androidx.room.Room.inMemoryDatabaseBuilder(this, StudyDatabase::class.java).build()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestStudyApp::class)
class HomeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun awaitHome() {
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Today’s plan").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun registrationNeedsAnExplicitCheck() {
        awaitHome()
        ui.onNodeWithContentDescription("Account").assertIsDisplayed().performClick()
        ui.waitUntil(15000) {
            ui.onAllNodesWithText("Server URL").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Server URL").assertTextContains(BuildConfig.API_BASE_URL)
        ui.onNodeWithText("Email").performTextInput("a@example.invalid")
        ui.onNodeWithText("Password").performTextInput(java.util.UUID.randomUUID().toString())
        ui.onNodeWithText("Create account").performScrollTo().performClick()
        ui.onNodeWithText("Register").assertIsNotEnabled()
        ui.onNode(isToggleable()).performScrollTo().performClick()
        ui.onNodeWithText("Register").assertIsEnabled()
        ui.onNode(isToggleable()).performClick()
        ui.onNodeWithText("Register").assertIsNotEnabled()
    }

    @Test
    fun opensStudyHome() {
        awaitHome()
        ui.onNode(hasText("Review") and isSelectable()).performClick()
        ui.onNode(isHeading() and hasText("Library")).assertIsDisplayed()
        ui.onNodeWithText("Save card").assertIsNotEnabled()
        ui.onNodeWithText("Question").performTextInput("Force")
        ui.onNodeWithText("Answer").performTextInput("ma")
        ui.onNodeWithText("Save card").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Start review").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Start review").performClick()
        ui.onNodeWithText("Force").assertIsDisplayed()
        ui.onNodeWithText("ma").assertDoesNotExist()
        ui.onNodeWithText("Good").assertDoesNotExist()
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNodeWithText("ma").assertIsDisplayed()
        ui.onNodeWithText("Good").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("All caught up").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText("Back to library").performClick()
        ui.onNode(isHeading() and hasText("Library")).assertIsDisplayed()
    }
}
