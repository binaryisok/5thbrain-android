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
    fun worksheetCacheIsScopedDurableAndExpires() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val row = Worksheet("a", "key", "Force", 3, "id", "running", 100)
        StudyDatabase.open(context, "cache.db").withDatabase { it.worksheets().save(row) }
        StudyDatabase.open(context, "cache.db").withDatabase {
            val cache = it.worksheets()
            assertTrue(cache.observe("b").first().isEmpty())
            assertEquals(row, cache.find("a", "key"))
            assertFalse(row.needsSync(30099))
            assertTrue(row.needsSync(30100))
            cache.save(row.copy(status = "succeeded"))
            assertFalse(cache.observe("a").first().single().needsSync(Long.MAX_VALUE))
        }
    }

    @Test
    fun upgradePreservesCardsAndGrades() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "upgrade.db"
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL(
                "CREATE TABLE cards (prompt TEXT NOT NULL, answer TEXT NOT NULL, id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL)"
            )
            it.execSQL("INSERT INTO cards(prompt,answer) VALUES ('Force','ma')")
            it.version = 1
        }
        StudyDatabase.open(context, name).withDatabase {
            val dao = it.cards()
            assertEquals(Card("Force", "ma", 1), dao.observe().first().nextDue(0))
            assertEquals(1, dao.grade(1, 0, 86400000, 1))
            assertEquals(0, dao.grade(1, 0, 600000, 0))
        }
        StudyDatabase.open(context, name).withDatabase {
            val cards = it.cards().observe().first()
            assertNull(cards.nextDue(86399999))
            assertEquals(Card("Force", "ma", 1, 86400000, 1), cards.nextDue(86400000))
        }
    }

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
