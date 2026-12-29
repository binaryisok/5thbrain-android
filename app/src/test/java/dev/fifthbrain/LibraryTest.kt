package dev.fifthbrain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import java.util.UUID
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
    fun catalogueReadsThroughCacheAndInvalidatesReviews() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var requests = 0
        val http =
            HttpClient(
                MockEngine { request ->
                    requests++
                    assertEquals("/v1/flashcards/due", request.url.encodedPath)
                    if (requests > 1) throw java.io.IOException()
                    respond("""{"items":[],"page":{"has_more":false}}""")
                }
            )
        http.use {
            val client = StudyClient(http, "https://example.invalid", UUID.randomUUID().toString())
            StudyDatabase.builder(context, "v2.db").build().withDatabase {
                val remote = Remote(client, "one", it.worksheets())
                remote.read("Due//", false, {}) { listDueCards() }
            }
            StudyDatabase.builder(context, "v2.db").build().withDatabase {
                val cache = it.worksheets()
                val remote = Remote(client, "one", cache)
                var shown = 0
                remote.read("Due//", false, { shown++ }) { listDueCards() }
                assertEquals(1, requests)
                assertNull(cache.snapshot("two", "Due//"))
                assertTrue(
                    runCatching { remote.read("Due//", true, { shown++ }) { listDueCards() } }
                        .isFailure
                )
                assertEquals(2, shown)
                assertNotNull(cache.snapshot("one", "Due//"))
                cache.invalidateCards("one")
                assertNull(cache.snapshot("one", "Due//"))
            }
        }
    }

    @Test
    fun gradingRecoversAfterReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val id = UUID.randomUUID().toString()
        val row = Evaluation("owner", "request", "Force = ma", 1)
        val engine = MockEngine { request ->
            if (request.method == HttpMethod.Post) {
                assertEquals("/v1/evaluations", request.url.encodedPath)
                assertEquals(row.requestKey, request.headers["idempotency-key"])
                assertEquals(
                    """{"script":"Force = ma"}""",
                    request.body.toByteArray().decodeToString(),
                )
                respond(
                    """{"id":"$id","kind":"evaluation","status":"queued"}""",
                    HttpStatusCode.Accepted,
                )
            } else {
                assertEquals("/v1/evaluations/$id", request.url.encodedPath)
                respond(
                    """{"id":"$id","kind":"evaluation","status":"succeeded","result":{"feedback":"Correct"}}"""
                )
            }
        }
        HttpClient(engine).use { http ->
            val session =
                Session(
                    Backend(http, "https://example.invalid"),
                    LoginResponse(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
                )
            StudyDatabase.builder(context, "grades.db").build().withDatabase {
                StudyAccount(session, row.owner, it.worksheets()).grade(row)
            }
            StudyDatabase.builder(context, "grades.db").build().withDatabase {
                val account = StudyAccount(session, row.owner, it.worksheets())
                val history = account.cache.grades(row.owner)
                account.grade(history.first().single())
                assertEquals("Correct", history.first().single().feedback)
                assertTrue(account.cache.grades("other").first().isEmpty())
            }
        }
    }

    @Test
    fun worksheetCacheIsScopedDurableAndExpires() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val row = Worksheet("a", "key", "Force", 3, "id", "running", 100)
        StudyDatabase.builder(context, "cache.db").build().withDatabase {
            it.worksheets().save(row)
        }
        StudyDatabase.builder(context, "cache.db").build().withDatabase {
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
        StudyDatabase.builder(context, name).build().withDatabase {
            val dao = it.cards()
            assertEquals(Card("Force", "ma", 1), dao.observe().first().nextDue(0))
            assertEquals(1, dao.grade(1, 0, 86400000, 1))
            assertEquals(0, dao.grade(1, 0, 600000, 0))
        }
        StudyDatabase.builder(context, name).build().withDatabase {
            val cards = it.cards().observe().first()
            assertNull(cards.nextDue(86399999))
            assertEquals(Card("Force", "ma", 1, 86400000, 1), cards.nextDue(86400000))
        }
    }

    @Test
    fun signOutClearsDeviceDataAndLeavesLibraryWritable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "sessions.db"
        val chat = SavedSession("one", "first answer", 1)
        StudyDatabase.builder(context, name).build().withDatabase {
            it.sessions().save(chat)
            it.cards().add(Card("prompt", "answer"))
            it.signOut()
            assertTrue(it.sessions().observe().first().isEmpty())
            assertTrue(it.cards().observe().first().isEmpty())
            it.sessions().save(chat.copy(id = "two"))
            it.sessions().save(chat.copy(id = "two", transcript = "second answer", saved = 2))
            it.cards().add(Card("new", "answer"))
        }
        StudyDatabase.builder(context, name).build().withDatabase {
            assertEquals("second answer", it.sessions().observe().first().single().transcript)
            assertEquals("new", it.cards().observe().first().single().prompt)
        }
    }

    @Test
    fun persistsNewestFirst() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "library.db"
        StudyDatabase.builder(context, name).build().withDatabase {
            val dao = it.cards()
            assertTrue(dao.observe().first().isEmpty())
            dao.add(Card("first", "1"))
            dao.add(Card("second", "2"))
        }
        StudyDatabase.builder(context, name).build().withDatabase {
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
