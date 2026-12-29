package dev.fifthbrain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class CardTest {
    @Test
    fun validatesBothSides() {
        assertNull(Card.draft(" ", "a"))
        assertNull(Card.draft("q", "\n"))
        assertEquals(Card("q", "a"), Card.draft(" q ", " a "))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibraryTest {
    @Test
    fun persistsNewestFirst() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "library.db"
        StudyDatabase.open(context, name).withDatabase {
            val dao = it.cards()
            assertTrue(dao.observe().first().isEmpty())
            dao.add(Card("first", "1"))
            dao.add(Card("second", "2"))
        }
        StudyDatabase.open(context, name).withDatabase {
            assertEquals(listOf("second", "first"), it.cards().observe().first().map(Card::prompt))
        }
    }
}

internal inline fun StudyDatabase.withDatabase(block: (StudyDatabase) -> Unit) {
    try {
        block(this)
    } finally {
        close()
    }
}
