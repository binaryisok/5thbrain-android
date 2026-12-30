package dev.fifthbrain

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fifthbrain.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun Library(
    dao: Cards,
    account: StudyAccount? = null,
    explain: (String) -> Unit = {},
    sessions: SavedSessions? = null,
    clock: () -> Long = System::currentTimeMillis,
    startReview: Boolean = false,
    reviewStarted: () -> Unit = {},
) {
    var browsing by rememberSaveable { mutableStateOf(false) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    // Today's Start review opens the session here once.
    LaunchedEffect(startReview) {
        if (!startReview) return@LaunchedEffect
        reviewStarted()
        browsing = false
        reviewing = true
    }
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
    val scope = rememberCoroutineScope()
    var prompt by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val draft = Card.draft(prompt, answer)
    val width = Modifier.fillMaxWidth()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (reviewing) {
            Review(dao, cards, clock) { reviewing = false }
            return@Surface
        }
        LazyColumn(
            Modifier.safeDrawingPadding().imePadding(),
            contentPadding = PaddingValues(PageGutter),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            item { PageTitle("Library", "My flashcards, worksheet topics and saved chats") }
            cards
                ?.takeIf { it.isNotEmpty() }
                ?.let { deck -> item { ReviewEntry(deck, clock) { reviewing = true } } }
            item {
                LevelCard {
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
            if (sessions != null) item { SavedSessionsRow { browsing = true } }
            val topics = history.distinctBy { it.topic }
            if (topics.isNotEmpty()) {
                item {
                    SectionHeader("Worksheet topics", count(topics.size, "topic"))
                    Text(
                        "Tap a topic to draft a new device-only flashcard.",
                        Modifier.padding(top = Spacing.s1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Two columns of collection cards, as in the Library reference (J4-07).
                items(topics.chunked(2), key = { it.first().requestKey }) { pair ->
                    Row(
                        Modifier.height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
                    ) {
                        pair.forEach { row ->
                            TopicCard(
                                row,
                                Modifier.weight(1f).fillMaxHeight(),
                                prompt.isEmpty() && !saving,
                            ) {
                                prompt = row.topic
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            val deck = cards
            item { SectionHeader("Saved cards", deck?.let { count(it.size, "card") }) }
            when {
                deck == null -> items(2) { SkeletonCard(lines = 2, label = "Loading cards") }
                deck.isEmpty() -> item { EmptyCard("Add your first card to study offline.") }
                else ->
                    items(deck, key = { it.id }) { card ->
                        SavedCard(card, clock, if (account != null) explain else null)
                    }
            }
        }
    }
}

/** "1 card" or "3 cards". */
internal fun count(n: Int, noun: String) = "$n ${if (n == 1) noun else noun + "s"}"

/** When a saved card is next due: "Due now" or "Due in 3d". */
internal fun dueLabel(card: Card, now: Long) =
    if (card.dueAt <= now) "Due now" else "Due in ${interval(card.dueAt - now)}"

/** Full-width row that opens saved tutor chats, with a chevron like the reference list rows. */
@Composable
private fun SavedSessionsRow(open: () -> Unit) {
    LevelCard(open) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                Text(
                    "Saved sessions",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Read saved tutor chats offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painterResource(R.drawable.chevron_right),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A worksheet topic as a collection card: title, question count and status. */
@Composable
private fun TopicCard(row: Worksheet, modifier: Modifier, enabled: Boolean, use: () -> Unit) {
    LevelCard(use, modifier, enabled) {
        Text(
            row.topic,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            count(row.quantity, "question"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            row.status ?: "Unconfirmed",
            style = MaterialTheme.typography.labelMedium,
            color = statusColor(row.status),
        )
    }
}

/** A saved flashcard as a bookmark row: a muted due label, the prompt, then the answer. */
@Composable
private fun SavedCard(card: Card, clock: () -> Long, explain: ((String) -> Unit)?) {
    LevelCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
            Text(
                dueLabel(card, rememberNow(clock)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                card.prompt,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                card.answer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (explain != null)
            TextButton(
                { explain(card.prompt) },
                Modifier.heightIn(min = Spacing.s12),
                contentPadding = PaddingValues(horizontal = Spacing.s0),
            ) {
                Text("Ask tutor")
            }
    }
}
