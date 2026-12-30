package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.StudyTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An open review survives a visit to another tab of the app root (audit A-26). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
class ReviewTabTest {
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

    @Before
    fun seed() = runBlocking {
        db.cards().add(Card("Force", "ma"))
        db.cards().add(Card("Work", "Fd"))
        Unit
    }

    @After fun close() = db.close()

    private fun open(tab: String) {
        ui.onNode(hasText(tab) and isSelectable()).performClick()
        ui.waitForIdle()
    }

    private fun waitFor(text: String) =
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun reviewKeepsItsProgressAndRevealedAnswerAcrossATabSwitch() {
        ui.setContent { StudyTheme { Study(db) } }
        waitFor("Start review")
        ui.onNode(hasText("Start review") and hasClickAction()).performClick()
        waitFor("0 / 2")
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNode(hasText("Good", substring = true) and hasClickAction()).performClick()
        waitFor("1 / 2")
        ui.onNodeWithText("Reveal answer").performClick()
        ui.onNodeWithText("Reveal answer").assertDoesNotExist()

        for (tab in listOf("Tutor", "Today")) {
            open(tab)
            ui.onNodeWithText("1 / 2").assertDoesNotExist()
            open("Review")
            // Still in the session: same progress, answer still shown, no library list.
            ui.onNode(hasText("Review") and isSelectable()).assertIsSelected()
            ui.onNodeWithText("1 / 2").assertIsDisplayed()
            ui.onNodeWithText("Reveal answer").assertDoesNotExist()
            ui.onNode(hasText("Good", substring = true) and hasClickAction()).assertIsEnabled()
            ui.onNodeWithText("Start review").assertDoesNotExist()
            ui.onNodeWithText("New card").assertDoesNotExist()
        }
    }

    @Test
    fun libraryDraftSurvivesATabSwitch() {
        ui.setContent { StudyTheme { Study(db) } }
        open("Review")
        waitFor("Start review")
        ui.onNode(hasText("Question") and hasSetTextAction()).performTextInput("Power")
        open("Tutor")
        open("Review")
        ui.onNode(hasText("Question") and hasSetTextAction()).assertTextContains("Power")
        ui.onNodeWithText("Start review").assertIsDisplayed()
    }
}
