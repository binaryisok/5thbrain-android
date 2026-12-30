package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.*
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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

/** One saved exchange: the question as the student sent it and the tutor's answer. */
@Serializable internal data class SavedTurn(val question: String, val answer: String)

@Serializable private data class SavedThread(val version: Int, val turns: List<SavedTurn>)

private val threadJson = Json { ignoreUnknownKeys = true }

/**
 * Stores a chat in the `transcript` column as JSON, so a reopened session keeps its turn boundaries
 * (audit A-25) and pasted text cannot pose as a new turn.
 */
internal fun encodeThread(turns: List<SavedTurn>): String =
    threadJson.encodeToString(SavedThread(1, turns))

/**
 * The turns of a saved chat. Rows saved before the JSON format hold the raw transcript, where each
 * question starts a "You · " line; those are split on that marker, and text with no marker reads as
 * one answer.
 */
internal fun savedTurns(transcript: String): List<SavedTurn> {
    if (transcript.startsWith("{"))
        runCatching { threadJson.decodeFromString<SavedThread>(transcript) }
            .getOrNull()
            ?.let {
                return it.turns
            }
    val marker = Regex("^You · (.*)$", RegexOption.MULTILINE)
    val matches = marker.findAll(transcript).toList()
    val turns = mutableListOf<SavedTurn>()
    val before = transcript.substring(0, matches.firstOrNull()?.range?.first ?: transcript.length)
    if (before.isNotBlank()) turns += SavedTurn("", before.trim())
    matches.forEachIndexed { i, m ->
        val end = matches.getOrNull(i + 1)?.range?.first ?: transcript.length
        turns += SavedTurn(m.groupValues[1], transcript.substring(m.range.last + 1, end).trim())
    }
    return turns
}

/** The list preview of a saved chat: its first question, or the start of its first answer. */
internal fun sessionPreview(turns: List<SavedTurn>): String =
    turns.firstOrNull()?.let { it.question.ifBlank { it.answer } }.orEmpty().trim().take(120)

@Composable
internal fun SessionLibrary(dao: SavedSessions, back: () -> Unit) {
    val sessions by remember(dao) { dao.observe() }.collectAsStateWithLifecycle(null)
    var selected by remember { mutableStateOf<String?>(null) }
    val current = sessions?.find { it.id == selected }
    Column(Modifier.padding(PageGutter), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        TextButton({ if (current == null) back() else selected = null }) {
            Text(if (current == null) "Back to library" else "All sessions")
        }
        Text("Saved sessions", style = MaterialTheme.typography.headlineMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(CardGap)) {
            when {
                sessions == null ->
                    items(3) { SkeletonCard(lines = 2, label = "Loading saved sessions") }
                current != null ->
                    item {
                        // The reopened chat reads like the live thread: bubbles and answer cards.
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
                                savedTurns(current.transcript).forEach { turn ->
                                    if (turn.question.isNotBlank()) QuestionBubble(turn.question)
                                    if (turn.answer.isNotBlank()) AnswerCard(turn.answer)
                                }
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
                                sessionPreview(savedTurns(session.transcript)),
                                maxLines = 2,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
            }
        }
    }
}
