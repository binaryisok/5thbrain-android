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
        try {
            StudyDatabase.builder(context, name).build().use {
                it.worksheets().saveGrade(row)
                it.cards().add(Card("prompt", "answer"))
            }
            val file = context.getDatabasePath(name)
            assertTrue(file.readBytes().decodeToString().contains(row.script))
            encryptedDatabase(context, name).use {
                assertEquals(row, it.worksheets().grades(row.owner).first().single())
                it.worksheets().save(Worksheet(row.owner, "key", "topic", 1))
            }
            val bytes = file.readBytes().decodeToString()
            assertFalse(bytes.startsWith("SQLite format"))
            assertFalse(bytes.contains(row.script))
            assertFalse(bytes.contains(row.feedback!!))
            encryptedDatabase(context, name).use {
                assertEquals(row, it.worksheets().grades(row.owner).first().single())
                it.signOut()
            }
            encryptedDatabase(context, name).use {
                assertTrue(it.worksheets().grades(row.owner).first().isEmpty())
                assertTrue(it.worksheets().observe(row.owner).first().isEmpty())
                assertTrue(it.cards().observe().first().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
