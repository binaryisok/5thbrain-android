package dev.fifthbrain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptionTest {
    private inline fun StudyDatabase.use(block: (StudyDatabase) -> Unit) {
        try {
            block(this)
        } finally {
            close()
        }
    }

    @Test
    fun upgradesEncryptsAndClearsOnSignOut() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "${UUID.randomUUID()}.db"
        val row =
            Evaluation(
                "student",
                "request",
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                feedback = UUID.randomUUID().toString(),
            )
        val session = SavedSession("session", UUID.randomUUID().toString(), 1)
        try {
            StudyDatabase.builder(context, name).build().use {
                it.worksheets().saveGrade(row)
                it.cards().add(Card("prompt", "answer"))
            }
            val file = context.getDatabasePath(name)
            assertTrue(file.readBytes().decodeToString().contains(row.script))
            encryptedDatabase(context, name).use {
                assertEquals(row, it.worksheets().grades(row.owner).first().single())
                it.sessions().save(session)
                it.worksheets().save(Worksheet(row.owner, "key", "topic", 1))
            }
            val bytes = file.readBytes().decodeToString()
            assertFalse(bytes.startsWith("SQLite format"))
            assertFalse(bytes.contains(row.script))
            assertFalse(bytes.contains(session.transcript))
            assertFalse(bytes.contains(row.feedback!!))
            encryptedDatabase(context, name).use {
                assertEquals(row, it.worksheets().grades(row.owner).first().single())
                assertEquals(session, it.sessions().observe().first().single())
                assertEquals("prompt", it.cards().observe().first().single().prompt)
                it.signOut()
                assertTrue(it.cards().observe().first().isEmpty())
                assertTrue(it.sessions().observe().first().isEmpty())
                val id = it.cards().add(Card("new prompt", "new answer"))
                assertEquals(1, it.cards().grade(id, 0, 86400000L, 1))
                it.sessions().save(SavedSession("new", "new transcript", 2))
            }
            encryptedDatabase(context, name).use {
                assertTrue(it.worksheets().grades(row.owner).first().isEmpty())
                assertTrue(it.worksheets().observe(row.owner).first().isEmpty())
                val deck = it.cards().observe().first()
                assertEquals("new prompt", deck.single().prompt)
                assertNull(deck.nextDue(86399999L))
                assertEquals("new answer", deck.nextDue(86400000L)?.answer)
                assertEquals("new transcript", it.sessions().observe().first().single().transcript)
                it.signOut()
            }
            encryptedDatabase(context, name).use {
                assertTrue(it.cards().observe().first().isEmpty())
                assertTrue(it.sessions().observe().first().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
