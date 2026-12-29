package dev.fifthbrain

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun Library(
    dao: Cards,
    account: StudyAccount? = null,
    explain: (String) -> Unit = {},
    sessions: SavedSessions? = null,
) {
    var browsing by rememberSaveable { mutableStateOf(false) }
    if (sessions != null && browsing) {
        SessionLibrary(sessions) { browsing = false }
        return
    }
    val history =
        if (account == null) emptyList()
        else
            key(account) {
                remember { account.cache.observe(account.owner) }
                    .collectAsStateWithLifecycle(emptyList())
                    .value
            }
    val cards by remember(dao) { dao.observe() }.collectAsStateWithLifecycle(initialValue = null)
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var prompt by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val draft = Card.draft(prompt, answer)
    val width = Modifier.fillMaxWidth()
    Surface(Modifier.fillMaxSize()) {
        if (reviewing) {
            Review(dao, cards) { reviewing = false }
            return@Surface
        }
        LazyColumn(
            Modifier.safeDrawingPadding().imePadding(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("JEE study", style = MaterialTheme.typography.headlineLarge)
                Text("My flashcards", style = MaterialTheme.typography.titleMedium)
                if (!cards.isNullOrEmpty())
                    OutlinedButton(onClick = { reviewing = true }) { Text("Review cards") }
            }
            item {
                OutlinedTextField(
                    prompt,
                    { prompt = it },
                    width,
                    enabled = !saving,
                    label = { Text("Question") },
                )
            }
            item {
                OutlinedTextField(
                    answer,
                    { answer = it },
                    width,
                    enabled = !saving,
                    label = { Text("Answer") },
                )
            }
            item {
                Button(
                    enabled = draft != null && !saving,
                    onClick = {
                        draft ?: return@Button
                        saving = true
                        scope.launch {
                            try {
                                dao.add(draft)
                                prompt = ""
                                answer = ""
                                error = false
                            } catch (e: SQLiteException) {
                                error = true
                            } finally {
                                saving = false
                            }
                        }
                    },
                ) {
                    Text("Save card")
                }
                if (error) Text("Couldn’t save. Check storage and try again.")
            }
            if (sessions != null)
                item { TextButton({ browsing = true }) { Text("Saved sessions") } }
            if (history.isNotEmpty()) {
                item {
                    Text("Worksheet topics", style = MaterialTheme.typography.titleMedium)
                    Text("Use a topic to draft a new device-only flashcard.")
                }
                items(history.distinctBy { it.topic }, key = { it.requestKey }) { row ->
                    OutlinedButton(
                        enabled = prompt.isEmpty() && !saving,
                        onClick = { prompt = row.topic },
                    ) {
                        Text(row.topic + " · " + (row.status ?: "Unconfirmed"))
                    }
                }
                item { Text("Saved cards", style = MaterialTheme.typography.titleMedium) }
            }
            val deck = cards
            when {
                deck == null -> item { CircularProgressIndicator() }
                deck.isEmpty() -> item { Text("Add your first card to study offline.") }
                else ->
                    items(deck, key = { it.id }) { card ->
                        ElevatedCard(width) {
                            Column(Modifier.padding(16.dp)) {
                                Text(card.prompt, style = MaterialTheme.typography.titleMedium)
                                Text(card.answer)
                                if (account != null)
                                    TextButton({ explain(card.prompt) }) { Text("Ask tutor") }
                            }
                        }
                    }
            }
        }
    }
}
