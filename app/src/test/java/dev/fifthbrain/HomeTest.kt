package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensStudyHome() {
        ui.onNodeWithText("JEE study").assertIsDisplayed()
        ui.onNodeWithText("Save card").assertIsNotEnabled()
        ui.onNodeWithText("Question").performTextInput("Force")
        ui.onNodeWithText("Answer").performTextInput("ma")
        ui.onNodeWithText("Save card").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodes(hasText("Force") and !hasSetTextAction())
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }
}
