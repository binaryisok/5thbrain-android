package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JourneyTest {
    @get:Rule val ui = createComposeRule()
    private val db by lazy {
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }
    private val http = HttpClient(MockEngine { error("Offline") })

    @After
    fun close() {
        http.close()
        db.close()
    }

    private fun open(page: Page, vararg pages: Pair<String, String>) {
        val remote =
            Remote(
                StudyClient(http, "https://example.org", UUID.randomUUID().toString()),
                "student",
                db.worksheets(),
            )
        runBlocking {
            for ((key, body) in pages) remote.cache.store(
                Snapshot(remote.owner, key, body, System.currentTimeMillis())
            )
        }
        ui.setContent { RemoteStudy(page, remote) {} }
    }

    private fun visible(label: String): SemanticsNodeInteraction {
        ui.waitUntil(15000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    fun learnOpensSavedSectionAndReturns() {
        open(
            Page.Learn,
            "Lessons//" to """{"items":[{"id":"a","title":"Motion"}]}""",
            "Lesson/a/" to
                """{"title":"Motion","sections":[{"title":"Speed","content":{"body":"Distance per unit time"}}]}""",
        )
        visible("Motion").performClick()
        visible("Distance per unit time")
        visible("Back").performClick()
        visible("Motion")
        ui.onNodeWithText("Distance per unit time").assertDoesNotExist()
    }

    @Test
    fun assessmentOpensQuestion() {
        open(
            Page.Assessment,
            "Assessments//" to """{"items":[{"id":"a","title":"Mock paper"}]}""",
            "Assessment/a/" to
                """{"title":"Mock paper","duration_minutes":30,"sections":[{"title":"Physics","question_ids":["q"]}]}""",
            "Question/q/" to """{"stem":{"body":"Unit of force?"}}""",
        )
        visible("Mock paper").performClick()
        visible("Mock paper · 30 min")
        visible("Question 1").performClick()
        visible("Unit of force?")
    }

    @Test
    fun offlineReviewKeepsFailedRatingForRetry() {
        open(
            Page.Library,
            "Questions//" to """{"items":[]}""",
            "Due//" to """{"items":[{"id":"c","front":{"body":"Force"},"back":{"body":"ma"}}]}""",
        )
        visible("Due cards").performClick()
        visible("Force")
        ui.onNodeWithText("Good").assertDoesNotExist()
        visible("Reveal answer").performClick()
        visible("ma")
        visible("Good").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Check the server", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        visible("Retry good").assertIsEnabled()
        visible("Again").assertIsNotEnabled()
    }

    @Test
    fun tutorShowsReplyAndAllowsFollowUp() {
        val connection = TutorConnection { questions, emit ->
            val turn = questions.receive() as TextTurn
            Assert.assertEquals("Force?", turn.text)
            emit(Delta(1, turn.client_message_id, "Mass times acceleration"))
            emit(Done(2, turn.client_message_id))
            awaitCancellation()
        }
        ui.setContent { Tutor(connection) }
        ui.onNodeWithText("Send").assertDoesNotExist()
        ui.onNodeWithContentDescription("Record and send", substring = true).assertIsEnabled()
        ui.onNodeWithText("Ask a question").performTextInput("Force?")
        visible("Send").performClick()
        ui.onNodeWithText("Mass times acceleration", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Ask a question").performTextInput("Why?")
        visible("Send").assertIsEnabled()
    }
}
