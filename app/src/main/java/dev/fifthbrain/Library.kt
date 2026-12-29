package dev.fifthbrain

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fifthbrain.theme.Spacing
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
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (reviewing) {
            Review(dao, cards) { reviewing = false }
            return@Surface
        }
        LazyColumn(
            Modifier.safeDrawingPadding().imePadding(),
            contentPadding = PaddingValues(Spacing.s5),
            verticalArrangement = Arrangement.spacedBy(Spacing.s4),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                    Text("JEE study", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "My flashcards",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!cards.isNullOrEmpty())
                item {
                    Button(
                        { reviewing = true },
                        width.heightIn(min = Spacing.s12),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Review cards")
                    }
                }
            item {
                StudyCard {
                    Text("New card", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        prompt,
                        { prompt = it },
                        width,
                        enabled = !saving,
                        label = { Text("Question") },
                        shape = MaterialTheme.shapes.medium,
                    )
                    OutlinedTextField(
                        answer,
                        { answer = it },
                        width,
                        enabled = !saving,
                        label = { Text("Answer") },
                        shape = MaterialTheme.shapes.medium,
                    )
                    Button(
                        modifier = width.heightIn(min = Spacing.s12),
                        shape = MaterialTheme.shapes.medium,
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
                    if (error)
                        Text(
                            "Couldn’t save. Check storage and try again.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                }
            }
            if (sessions != null)
                item { TextButton({ browsing = true }) { Text("Saved sessions") } }
            if (history.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                        Text("Worksheet topics", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Use a topic to draft a new device-only flashcard.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(history.distinctBy { it.topic }, key = { it.requestKey }) { row ->
                    StudyCard({ prompt = row.topic }, enabled = prompt.isEmpty() && !saving) {
                        Text(row.topic, style = MaterialTheme.typography.titleSmall)
                        Text(
                            row.status ?: "Unconfirmed",
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor(row.status),
                        )
                    }
                }
                item { Text("Saved cards", style = MaterialTheme.typography.titleMedium) }
            }
            val deck = cards
            when {
                deck == null -> item { CircularProgressIndicator() }
                deck.isEmpty() -> item { EmptyCard("Add your first card to study offline.") }
                else ->
                    items(deck, key = { it.id }) { card ->
                        StudyCard {
                            Text(card.prompt, style = MaterialTheme.typography.titleMedium)
                            Text(
                                card.answer,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (account != null)
                                TextButton({ explain(card.prompt) }) { Text("Ask tutor") }
                        }
                    }
            }
        }
    }
}
