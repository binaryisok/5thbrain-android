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
