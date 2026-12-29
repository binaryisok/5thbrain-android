package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.*
import dev.fifthbrain.theme.Spacing
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.Flow

const val CREATE_SESSIONS =
    "CREATE TABLE saved_sessions(id TEXT NOT NULL PRIMARY KEY, transcript TEXT NOT NULL, saved INTEGER NOT NULL)"

@Entity(tableName = "saved_sessions")
data class SavedSession(@PrimaryKey val id: String, val transcript: String, val saved: Long)

@Dao
interface SavedSessions {
    @Query("SELECT * FROM saved_sessions ORDER BY saved DESC, id")
    fun observe(): Flow<List<SavedSession>>

    @Upsert suspend fun save(session: SavedSession)
}

@Composable
internal fun SessionLibrary(dao: SavedSessions, back: () -> Unit) {
    val sessions by remember(dao) { dao.observe() }.collectAsStateWithLifecycle(null)
    var selected by remember { mutableStateOf<String?>(null) }
    val current = sessions?.find { it.id == selected }
    Column(Modifier.padding(Spacing.s5), verticalArrangement = Arrangement.spacedBy(Spacing.s3)) {
        TextButton({ if (current == null) back() else selected = null }) {
            Text(if (current == null) "Back to library" else "All sessions")
        }
        Text("Saved sessions", style = MaterialTheme.typography.headlineMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.s3)) {
            when {
                sessions == null -> item { CircularProgressIndicator() }
                current != null ->
                    item {
                        StudyCard {
                            SelectionContainer {
                                Text(current.transcript, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                sessions.isNullOrEmpty() ->
                    item { EmptyCard("Save a completed tutor chat to read it offline.") }
                else ->
                    items(sessions.orEmpty(), key = { it.id }) { session ->
                        StudyCard({ selected = session.id }) {
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(session.saved)),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                session.transcript.trim().take(120),
                                maxLines = 2,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
            }
        }
    }
}
