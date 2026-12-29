package dev.fifthbrain

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cards")
data class Card(
    val prompt: String,
    val answer: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "0") val dueAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val intervalDays: Int = 0,
) {
    companion object {
        fun draft(prompt: String, answer: String): Card? =
            if (prompt.isBlank() || answer.isBlank()) null else Card(prompt.trim(), answer.trim())
    }
}

@Dao
interface Cards {
    @Query("SELECT * FROM cards ORDER BY id DESC") fun observe(): Flow<List<Card>>

    @Query(
        "UPDATE cards SET dueAt = :due, intervalDays = :days WHERE id = :id AND dueAt = :previous"
    )
    suspend fun grade(id: Long, previous: Long, due: Long, days: Int): Int

    @Insert suspend fun add(card: Card): Long
}

@Database(
    entities =
        [
            Card::class,
            Worksheet::class,
            Evaluation::class,
            Snapshot::class,
            SavedSession::class,
            CachedLesson::class,
            CachedCard::class,
        ],
    version = 7,
)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun worksheets(): Worksheets

    abstract fun sessions(): SavedSessions

    abstract fun cards(): Cards

    abstract fun offline(): OfflineCache

    companion object {
        fun open(context: Context) = encryptedDatabase(context)

        internal fun builder(context: Context, name: String) =
            Room.databaseBuilder(context.applicationContext, StudyDatabase::class.java, name)
                .addMigrations(
                    androidx.room.migration.Migration(1, 2) { db ->
                        db.execSQL("ALTER TABLE cards ADD COLUMN dueAt INTEGER NOT NULL DEFAULT 0")
                        db.execSQL(
                            "ALTER TABLE cards ADD COLUMN intervalDays INTEGER NOT NULL DEFAULT 0"
                        )
                    },
                    androidx.room.migration.Migration(2, 3) { db -> db.execSQL(CREATE_WORKSHEETS) },
                    androidx.room.migration.Migration(3, 4) { db ->
                        db.execSQL(CREATE_EVALUATIONS)
                    },
                    androidx.room.migration.Migration(4, 5) { db -> db.execSQL(CREATE_SNAPSHOTS) },
                    androidx.room.migration.Migration(5, 6) { db -> db.execSQL(CREATE_SESSIONS) },
                    androidx.room.migration.Migration(6, 7) { db ->
                        db.execSQL(CREATE_CACHED_LESSONS)
                        db.execSQL(CREATE_CACHED_CARDS)
                    },
                )
    }
}
