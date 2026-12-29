package dev.fifthbrain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DECK = "6f1d2c3b-0000-4000-8000-000000000001"

private fun lesson(id: String, title: String, created: String = "2026-01-01T00:00:00Z") =
    """{"id":"$id","topic_id":"t-$id","title":"$title","origin":"curated","level":"standard",
       "estimated_minutes":12,"created_at":"$created"}"""

private fun card(id: String, front: String, due: String, updated: String) =
    """{"id":"$id","deck_id":"$DECK","front":{"format":"markdown_katex","body":"$front"},
       "back":{"format":"markdown_katex","body":"ma"},
       "srs":{"due_at":"$due","interval_days":1,"ease":2.5,"reps":1,"lapses":0},
       "created_at":"2026-01-01T00:00:00Z","updated_at":"$updated"}"""

private fun page(vararg items: String) =
    Json.parseToJsonElement("""{"items":[${items.joinToString(",")}],"page":{"has_more":false}}""")
        .jsonObject

class OfflineContractTest {
    private val schemas =
        Json.parseToJsonElement(File("../network/contract.json").readText())
            .jsonObject
            .getValue("components")
            .jsonObject
            .getValue("schemas")
            .jsonObject

    private fun required(name: String) =
        schemas.getValue(name).jsonObject.getValue("required").jsonArray.map {
            it.jsonPrimitive.content
        }

    @Test
    fun cachedFieldsAreRequiredByTheContract() {
        assertTrue(
            required("LessonSummary")
                .containsAll(
                    listOf(
                        "id",
                        "topic_id",
                        "title",
                        "origin",
                        "level",
                        "estimated_minutes",
                        "created_at",
                    )
                )
        )
        assertTrue(
            required("Card")
                .containsAll(listOf("id", "deck_id", "front", "back", "srs", "updated_at"))
        )
        assertTrue("due_at" in required("SrsState"))
        assertTrue("body" in required("RichText"))
        assertEquals(listOf("items", "page"), required("LessonSummaryPage"))
        assertEquals(listOf("items", "page"), required("CardPage"))
    }

    @Test
    fun mapsVersionsFromServerTimestamps() {
        val row = lessonRows("a", page(lesson("l1", "Force", "2026-01-01T05:30:00+05:30")), 3)
        assertEquals(listOf(3), row.map { it.position })
        assertEquals(1767225600000, row.single().version)
        val cardRow =
            cardRows("a", page(card("c1", "F", "1970-01-01T00:00:01Z", "1970-01-01T00:00:02Z")))
                .single()
        assertEquals(CachedCard("a", "c1", DECK, "F", "ma", 1000, 2000), cardRow)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineCacheTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun lessonsKeepServerOrderPerOwnerAcrossReopen() = runBlocking {
        val name = "offline-lessons.db"
        StudyDatabase.builder(context, name).build().withDatabase {
            val cache = it.offline()
            assertEquals(
                2,
                cache.storeLessons("a", page(lesson("z", "Work"), lesson("b", "Force")), 0),
            )
            assertEquals(1, cache.storeLessons("a", page(lesson("m", "Torque")), 2))
            cache.storeLessons("b", page(lesson("q", "Optics")), 0)
        }
        StudyDatabase.builder(context, name).build().withDatabase {
            val cache = it.offline()
            assertEquals(listOf("Work", "Force", "Torque"), cache.lessons("a").map { it.title })
            assertEquals(listOf("q"), cache.lessons("b").map { it.id })
            assertTrue(cache.lessons("c").isEmpty())
        }
    }

    @Test
    fun olderVersionsNeverReplaceNewerRows() = runBlocking {
        StudyDatabase.builder(context, "offline-versions.db").build().withDatabase {
            val cache = it.offline()
            val newer = card("c1", "new", "2026-02-01T00:00:00Z", "2026-01-02T00:00:00Z")
            val older = card("c1", "old", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z")
            assertEquals(1, cache.storeCards("a", page(newer)))
            assertEquals(0, cache.storeCards("a", page(older)))
            assertEquals("new", cache.cards("a", DECK).single().front)
            val same = card("c1", "edited", "2026-02-01T00:00:00Z", "2026-01-02T00:00:00Z")
            assertEquals(1, cache.storeCards("a", page(same)))
            assertEquals("edited", cache.cards("a", DECK).single().front)
            assertEquals(1, cache.storeCards("b", page(older)))
            assertEquals("old", cache.cards("b", DECK).single().front)

            cache.storeLessons("a", page(lesson("l", "Kept", "2026-01-02T00:00:00Z")), 0)
            assertEquals(0, cache.storeLessons("a", page(lesson("l", "Stale")), 0))
            assertEquals("Kept", cache.lessons("a").single().title)
        }
    }

    @Test
    fun malformedPagesStoreNothing() = runBlocking {
        StudyDatabase.builder(context, "offline-malformed.db").build().withDatabase {
            val cache = it.offline()
            val broken = """{"id":"x","title":"No topic"}"""
            assertTrue(
                runCatching { cache.storeLessons("a", page(lesson("ok", "Fine"), broken), 0) }
                    .isFailure
            )
            assertTrue(cache.lessons("a").isEmpty())
            val noVersion =
                """{"id":"c","deck_id":"$DECK","front":{"body":"f"},"back":{"body":"b"},"srs":{"due_at":"2026-01-01T00:00:00Z"}}"""
            assertTrue(runCatching { cache.storeCards("a", page(noVersion)) }.isFailure)
            assertTrue(cache.due("a", Long.MAX_VALUE).isEmpty())
        }
    }

    @Test
    fun dueCardsIncludeTheBoundaryAndSignOutClearsCaches() = runBlocking {
        StudyDatabase.builder(context, "offline-due.db").build().withDatabase {
            val cache = it.offline()
            cache.storeCards(
                "a",
                page(
                    card("late", "L", "1970-01-01T00:00:02Z", "1970-01-01T00:00:00Z"),
                    card("soon", "S", "1970-01-01T00:00:01Z", "1970-01-01T00:00:00Z"),
                ),
            )
            cache.storeLessons("a", page(lesson("l", "Force")), 0)
            assertEquals(emptyList<String>(), cache.due("a", 999).map { it.id })
            assertEquals(listOf("soon"), cache.due("a", 1000).map { it.id })
            assertEquals(listOf("soon", "late"), cache.due("a", 2000).map { it.id })
            it.signOut()
            assertTrue(cache.due("a", Long.MAX_VALUE).isEmpty())
            assertTrue(cache.lessons("a").isEmpty())
        }
    }

    @Test
    fun upgradeFromVersionSixKeepsDataAndAddsEmptyCaches() = runBlocking {
        val name = "offline-upgrade.db"
        val entities =
            Json.parseToJsonElement(File("schemas/dev.fifthbrain.StudyDatabase/6.json").readText())
                .jsonObject
                .getValue("database")
                .jsonObject
                .getValue("entities")
                .jsonArray
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            entities.forEach { entity ->
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                db.execSQL(
                    entity.jsonObject
                        .getValue("createSql")
                        .jsonPrimitive
                        .content
                        .replace("\${TABLE_NAME}", table)
                )
            }
            db.execSQL(
                "INSERT INTO cards(prompt,answer,dueAt,intervalDays) VALUES ('Force','ma',5,1)"
            )
            db.execSQL("INSERT INTO snapshots VALUES ('a','Lessons//','{}',1)")
            db.version = 6
        }
        StudyDatabase.builder(context, name).build().withDatabase {
            assertEquals(5L, it.cards().observe().first().single().dueAt)
            assertNotNull(it.worksheets().snapshot("a", "Lessons//"))
            assertTrue(it.offline().lessons("a").isEmpty())
            it.offline().storeLessons("a", page(lesson("l", "Force")), 0)
        }
        StudyDatabase.builder(context, name).build().withDatabase {
            assertEquals("Force", it.offline().lessons("a").single().title)
        }
    }
}
