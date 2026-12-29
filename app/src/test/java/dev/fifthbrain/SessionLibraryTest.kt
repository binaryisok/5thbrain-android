package dev.fifthbrain

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.DarkColors
import dev.fifthbrain.theme.StudyTheme
import dev.fifthbrain.theme.StudyType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionLibraryTest {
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

    @After fun close() = db.close()

    private fun style(text: String, substring: Boolean = false): TextStyle {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(text, substring).performSemanticsAction(
            SemanticsActions.GetTextLayoutResult
        ) {
            it(layouts)
        }
        return layouts.single().layoutInput.style
    }

    private fun await(text: String) =
        ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun savedSessionsShowAMutedEmptyCardThenTappableRows() {
        // Open the database and run the first query before composing, so the
        // empty state depends on the observed result rather than on cold start.
        assertEquals(emptyList<SavedSession>(), runBlocking { db.sessions().observe().first() })
        ui.setContent { StudyTheme { SessionLibrary(db.sessions()) {} } }
        val empty = "Save a completed tutor chat to read it offline."
        await(empty)
        assertEquals(DarkColors.text2, style(empty).color)
        assertEquals(StudyType.typography.bodyMedium.fontSize, style(empty).fontSize)

        runBlocking {
            db.sessions().save(SavedSession("s1", "Q: Force?\nA: Mass times acceleration", 1))
        }
        await("Q: Force?")
        ui.onNodeWithText(empty).assertDoesNotExist()
        assertEquals(
            StudyType.typography.bodyMedium.fontSize,
            style("Q: Force?", substring = true).fontSize,
        )
        ui.onNodeWithText("Q: Force?", substring = true).assertHasClickAction().performClick()
        await("All sessions")
        assertEquals(
            StudyType.typography.bodyLarge.fontSize,
            style("Mass times acceleration", substring = true).fontSize,
        )
    }
}
