package dev.fifthbrain

import androidx.room.*
import java.time.OffsetDateTime
import kotlinx.serialization.json.*

const val CREATE_CACHED_LESSONS =
    """CREATE TABLE cached_lessons (
owner TEXT NOT NULL, id TEXT NOT NULL, topicId TEXT NOT NULL, title TEXT NOT NULL,
origin TEXT NOT NULL, level TEXT NOT NULL, estimatedMinutes INTEGER NOT NULL,
position INTEGER NOT NULL, version INTEGER NOT NULL, PRIMARY KEY(owner, id))"""

const val CREATE_CACHED_CARDS =
    """CREATE TABLE cached_cards (
owner TEXT NOT NULL, id TEXT NOT NULL, deckId TEXT NOT NULL, front TEXT NOT NULL,
back TEXT NOT NULL, dueAt INTEGER NOT NULL, version INTEGER NOT NULL,
PRIMARY KEY(owner, id))"""

/**
 * A row of the v2 `LessonSummary` list. [version] is `created_at` in epoch milliseconds, because
 * the contract has no `updated_at` for lessons. [position] keeps the server order across pages.
 */
@Entity(tableName = "cached_lessons", primaryKeys = ["owner", "id"])
data class CachedLesson(
    val owner: String,
    val id: String,
    val topicId: String,
    val title: String,
    val origin: String,
    val level: String,
    val estimatedMinutes: Int,
    val position: Int,
    val version: Long,
)

/** A v2 `Card`. [version] is `updated_at` and [dueAt] is `srs.due_at`, both in epoch ms. */
@Entity(tableName = "cached_cards", primaryKeys = ["owner", "id"])
data class CachedCard(
    val owner: String,
    val id: String,
    val deckId: String,
    val front: String,
    val back: String,
    val dueAt: Long,
    val version: Long,
)

/**
 * Owner-scoped cache of server lessons and flashcards. A write replaces a row only when its version
 * is at least the stored one, so a late response cannot roll back a newer copy.
 */
@Dao
abstract class OfflineCache {
    @Query("SELECT * FROM cached_lessons WHERE owner=:owner ORDER BY position, id")
    abstract suspend fun lessons(owner: String): List<CachedLesson>

    @Query("SELECT * FROM cached_cards WHERE owner=:owner AND deckId=:deckId ORDER BY dueAt, id")
    abstract suspend fun cards(owner: String, deckId: String): List<CachedCard>

    @Query("SELECT * FROM cached_cards WHERE owner=:owner AND dueAt<=:now ORDER BY dueAt, id")
    abstract suspend fun due(owner: String, now: Long): List<CachedCard>

    @Query("SELECT version FROM cached_lessons WHERE owner=:owner AND id=:id")
    protected abstract suspend fun lessonVersion(owner: String, id: String): Long?

    @Query("SELECT version FROM cached_cards WHERE owner=:owner AND id=:id")
    protected abstract suspend fun cardVersion(owner: String, id: String): Long?

    @Upsert protected abstract suspend fun putLesson(row: CachedLesson)

    @Upsert protected abstract suspend fun putCard(row: CachedCard)

    /** Stores a `LessonSummaryPage`; [start] is the list position of its first item. */
    @Transaction
    open suspend fun storeLessons(owner: String, page: JsonObject, start: Int): Int =
        lessonRows(owner, page, start).count { row ->
            val stored = lessonVersion(owner, row.id)
            (stored == null || row.version >= stored).also { if (it) putLesson(row) }
        }

    /** Stores a `CardPage` from a deck or the due list. */
    @Transaction
    open suspend fun storeCards(owner: String, page: JsonObject): Int =
        cardRows(owner, page).count { row ->
            val stored = cardVersion(owner, row.id)
            (stored == null || row.version >= stored).also { if (it) putCard(row) }
        }
}

private fun JsonObject.text(key: String) =
    requireNotNull(get(key)?.jsonPrimitive?.takeIf { it.isString }?.content) { "missing $key" }

private fun JsonObject.instant(key: String) =
    OffsetDateTime.parse(text(key)).toInstant().toEpochMilli()

private fun JsonObject.items() = getValue("items").jsonArray.map { it.jsonObject }

/** Maps every item before any write, so a page that breaks the contract stores nothing. */
internal fun lessonRows(owner: String, page: JsonObject, start: Int) =
    page.items().mapIndexed { index, item ->
        CachedLesson(
            owner,
            item.text("id"),
            item.text("topic_id"),
            item.text("title"),
            item.text("origin"),
            item.text("level"),
            requireNotNull(item["estimated_minutes"]?.jsonPrimitive?.intOrNull) {
                "missing estimated_minutes"
            },
            start + index,
            item.instant("created_at"),
        )
    }

internal fun cardRows(owner: String, page: JsonObject) =
    page.items().map { item ->
        CachedCard(
            owner,
            item.text("id"),
            item.text("deck_id"),
            item.getValue("front").jsonObject.text("body"),
            item.getValue("back").jsonObject.text("body"),
            item.getValue("srs").jsonObject.instant("due_at"),
            item.instant("updated_at"),
        )
    }
