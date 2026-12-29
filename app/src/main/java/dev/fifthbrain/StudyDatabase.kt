package dev.fifthbrain

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cards")
data class Card(
    val prompt: String,
    val answer: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
) {
    companion object {
        fun draft(prompt: String, answer: String): Card? =
            if (prompt.isBlank() || answer.isBlank()) null else Card(prompt.trim(), answer.trim())
    }
}

@Dao
interface Cards {
    @Query("SELECT * FROM cards ORDER BY id DESC") fun observe(): Flow<List<Card>>

    @Insert suspend fun add(card: Card): Long
}

@Database(entities = [Card::class], version = 1)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun cards(): Cards

    companion object {
        fun open(context: Context, name: String = "study.db") =
            Room.databaseBuilder(context.applicationContext, StudyDatabase::class.java, name)
                .build()
    }
}
