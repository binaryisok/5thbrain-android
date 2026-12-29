package dev.fifthbrain

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StudyScreensTest {
    @get:Rule val ui = createComposeRule()
    private val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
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

    @After
    fun close() {
        release.complete(Unit)
        http.close()
        db.close()
    }

    @Test
    fun worksheetValidatesAndRecoversFromFailure() {
        ui.setContent {
            StudyTheme {
                var topic by remember { mutableStateOf("  ") }
                Assessment(account, emptyList(), topic) { topic = it }
            }
        }
        val submit = ui.onNodeWithText("Request worksheet")
        submit.assertIsNotEnabled()
        ui.onNodeWithText("Topic").performTextReplacement("Motion")
        val count = ui.onNodeWithText("Questions (1–50)")
        for (invalid in listOf("0", "51", "1.5", "")) {
            count.performTextReplacement(invalid)
            submit.assertIsNotEnabled()
        }
        count.performTextReplacement("1")
        submit.assertIsEnabled()
        count.performTextReplacement("50")
        submit.performScrollTo().performClick()
        submit.assertIsNotEnabled()
        ui.onNode(
                hasProgressBarRangeInfo(
                    androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate
                )
            )
            .assertExists()
        release.complete(Unit)
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Check the server", substring = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        submit.assertIsEnabled()
    }

    @Test
    fun worksheetShowsInlineValidationAndEmptyHistory() {
        ui.setContent { StudyTheme { Assessment(account, emptyList(), "Motion") {} } }
        ui.onNodeWithText("Enter a whole number", substring = true).assertDoesNotExist()
        ui.onNodeWithText("No worksheet requests yet", substring = true).assertExists()
        ui.onNodeWithText("Questions (1–50)").performTextReplacement("99")
        ui.onNodeWithText("Enter a whole number from 1 to 50.").assertExists()
        ui.onNodeWithText("Request worksheet").assertIsNotEnabled()
    }

    @Test
    fun worksheetHistoryUsesTokenStatusColours() {
        val rows =
            listOf(
                Worksheet("o", "a", "Optics", 5, "job-a", "succeeded", 1),
                Worksheet("o", "b", "Waves", 8, "job-b", "failed", 2),
                Worksheet("o", "c", "Heat", 3),
            )
        val colours = mutableMapOf<String?, androidx.compose.ui.graphics.Color>()
        ui.setContent {
            StudyTheme {
                rows.forEach { colours[it.status] = statusColor(it.status) }
                Assessment(account, rows, "") {}
            }
        }
        ui.onNodeWithText("No worksheet requests yet", substring = true).assertDoesNotExist()
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("5 questions · succeeded"))
        ui.onNodeWithText("5 questions · succeeded").assertIsDisplayed()
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("8 questions · failed"))
        ui.onNodeWithText("8 questions · failed").assertIsDisplayed()
        ui.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("3 questions · Unconfirmed"))
        ui.onNodeWithText("3 questions · Unconfirmed").assertIsDisplayed()
        ui.onNodeWithText("Retry submission").assertExists()
        Assert.assertEquals(dev.fifthbrain.theme.DarkColors.success, colours["succeeded"])
        Assert.assertEquals(dev.fifthbrain.theme.DarkColors.error, colours["failed"])
        Assert.assertEquals(dev.fifthbrain.theme.DarkColors.text2, colours[null])
    }

    @Test
    fun signedInAccountShowsIdentityAndProtectsActionsWhileBusy() {
        val privacy = Privacy(ApplicationProvider.getApplicationContext(), db)
        var busy by mutableStateOf(false)
        val signedOut = CompletableDeferred<Unit>()
        ui.setContent {
            StudyTheme {
                AccountPanel(http, db, account, privacy, busy, { busy = it }) {
                    if (it == null) signedOut.complete(Unit)
                }
            }
        }
        ui.onNodeWithText(account.email).assertIsDisplayed()
        ui.onNodeWithText(origin).assertIsDisplayed()
        val export = ui.onNodeWithText("Export data")
        val logout = ui.onNodeWithText("Sign out")
        export.assertIsEnabled()
        logout.performScrollTo().performClick()
        ui.waitUntil(5000) { signedOut.isCompleted }
        export.assertIsNotEnabled()
        logout.assertIsNotEnabled()
        release.complete(Unit)
        ui.waitUntil(5000) { !busy }
        ui.onNodeWithText("Signed out locally.", substring = true).assertExists()
    }
}
