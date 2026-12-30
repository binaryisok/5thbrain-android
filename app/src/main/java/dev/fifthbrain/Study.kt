package dev.fifthbrain

import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fifthbrain.theme.Spacing
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.websocket.*
import kotlinx.coroutines.*

/**
 * The shell destinations, bar items in bottom bar order. The bar labels follow the Stitch shell
 * reference: Practice opens the Assessment hub and Review opens the Library with flashcard review.
 * Account is not in the bar ([inBar]); Today's header button opens it (audit A-02).
 */
enum class Page(val label: String, @DrawableRes val icon: Int, val inBar: Boolean = true) {
    Today("Today", R.drawable.today),
    Learn("Learn", R.drawable.menu_book),
    Tutor("Tutor", R.drawable.mic),
    Assessment("Practice", R.drawable.edit_note),
    Library("Review", R.drawable.style),
    Account("Account", R.drawable.person, inBar = false),
}

/** The bottom bar items in order. */
internal val barPages = Page.entries.filter { it.inBar }

/**
 * The app root. [signedIn] starts the root with an account, for tests. [clock] drives Today's
 * greeting and due counts.
 */
@Composable
fun Study(
    db: StudyDatabase,
    signedIn: StudyAccount? = null,
    clock: () -> Long = System::currentTimeMillis,
) {
    val http = remember {
        HttpClient(OkHttp) {
            followRedirects = false
            install(WebSockets)
            engine { config { pingInterval(20, java.util.concurrent.TimeUnit.SECONDS) } }
            install(HttpTimeout) { requestTimeoutMillis = 15000 }
        }
    }
    DisposableEffect(http) { onDispose { http.close() } }
    val context = LocalContext.current
    val privacy = remember { Privacy(context, db) }
    var page by remember {
        mutableStateOf(if (privacy.pending != null) Page.Account else Page.Today)
    }
    var busy by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf(signedIn) }
    var assessment by rememberSaveable { mutableStateOf(AssessmentView.Worksheets) }
    var tutorDraft by remember { mutableStateOf("") }
    // Set by the mic FAB; the Tutor clears it once it has asked to record.
    var voice by remember { mutableStateOf(false) }
    // Set by Today's Start review; the Library clears it once the session is open.
    var review by remember { mutableStateOf(false) }
    // Bumped by the Tutor's New chat, which starts a fresh connection and thread.
    var chat by remember { mutableIntStateOf(0) }
    fun explain(prompt: String) {
        tutorDraft = prompt.take(6000)
        page = Page.Tutor
    }
    var topic by remember { mutableStateOf("") }
    // Keeps the Library's saveable state, such as an open review, while another tab is shown.
    val tabs = rememberSaveableStateHolder()
    val speak = {
        tutorDraft = ""
        voice = account != null
        page = Page.Tutor
    }
    val select = { it: Page ->
        tutorDraft = ""
        voice = false
        page = it
    }
    Box(Modifier.safeDrawingPadding()) {
        StudyShell(page, !busy, select, speak) {
            val current = account
            when (page) {
                Page.Today -> {
                    val deck by
                        remember { db.cards().observe() }
                            .collectAsStateWithLifecycle(initialValue = null)
                    val rows =
                        if (current == null) emptyList()
                        else
                            key(current) {
                                remember { current.cache.observe(current.owner) }
                                    .collectAsStateWithLifecycle(emptyList())
                                    .value
                            }
                    Today(
                        deck,
                        rows,
                        current != null,
                        clock,
                        { target ->
                            when (target) {
                                PlanTarget.Review -> {
                                    review = true
                                    select(Page.Library)
                                }
                                PlanTarget.Practice -> select(Page.Assessment)
                                PlanTarget.Tutor -> select(Page.Tutor)
                                PlanTarget.SignIn -> select(Page.Account)
                            }
                        },
                    ) {
                        select(Page.Account)
                    }
                }
                Page.Library ->
                    tabs.SaveableStateProvider(Page.Library.name) {
                        Library(
                            db.cards(),
                            current,
                            ::explain,
                            db.sessions(),
                            clock,
                            startReview = review,
                        ) {
                            review = false
                        }
                    }
                Page.Account ->
                    AccountPanel(http, db, current, privacy, busy, { busy = it }) {
                        account = it
                        topic = ""
                        tutorDraft = ""
                        assessment = AssessmentView.Worksheets
                        tabs.removeState(Page.Library.name)
                        chat = 0
                        if (it != null) page = Page.Today
                    }
                Page.Tutor ->
                    if (current == null)
                        SignInPrompt("Sign in to ask the tutor and save your chats.") {
                            page = Page.Account
                        }
                    else
                        key(current, chat) {
                            Tutor(
                                remember { TutorSocket().connection(http, current.session) },
                                tutorDraft,
                                db.sessions(),
                                startVoice = voice,
                                voiceStarted = { voice = false },
                                cards = db.cards(),
                                newChat = {
                                    tutorDraft = ""
                                    chat++
                                },
                            )
                        }
                else ->
                    if (current == null)
                        SignInPrompt("Sign in to request worksheets and track your topics.") {
                            page = Page.Account
                        }
                    else
                        key(current) {
                            val rows by
                                remember { current.cache.observe(current.owner) }
                                    .collectAsStateWithLifecycle(emptyList())
                            if (page == Page.Learn) {
                                Learn(rows, topic, { topic = it }, ::explain) {
                                    page = Page.Assessment
                                }
                            } else {
                                AssessmentHub(assessment, { assessment = it }) {
                                    when (it) {
                                        AssessmentView.Worksheets ->
                                            Assessment(current, rows, topic) { topic = it }
                                        AssessmentView.Grading -> Grading(current)
                                    }
                                }
                            }
                        }
            }
        }
    }
}

internal suspend fun attempt(report: (String) -> Unit, block: suspend () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ContractFailure) {
        report("Request failed (${e.error.code}). Reference ${e.error.request_id}")
    } catch (e: ApiFailure) {
        report("Request failed (${e.error.code}). Reference ${e.error.request_id}")
    } catch (e: Exception) {
        report("Couldn’t complete the request. Check the server and connection.")
    }
}

@Composable
internal fun Assessment(
    account: StudyAccount,
    rows: List<Worksheet>,
    topic: String,
    edit: (String) -> Unit,
) {
    var count by remember { mutableStateOf("10") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun runRequest(block: suspend () -> Unit) {
        busy = true
        message = ""
        scope.launch {
            attempt({ message = it }, block)
            busy = false
        }
    }
    val latest by rememberUpdatedState(rows)
    LaunchedEffect(account) {
        while (true) {
            latest
                .filter { it.jobId != null && it.needsSync(System.currentTimeMillis()) }
                .forEach { row ->
                    attempt({ message = "Showing saved status. Refresh failed." }) {
                        account.sync(row.requestKey, false)
                    }
                }
            delay(30000)
        }
    }
    LazyColumn(
        Modifier.imePadding(),
        contentPadding = PaddingValues(PageGutter),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        item {
            StudyCard {
                val qty = count.toIntOrNull()
                val valid = qty != null && qty in 1..50
                Text("Create a practice set", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    topic,
                    { if (it.length <= 160) edit(it) },
                    Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    label = { Text("Topic") },
                    placeholder = { Text("e.g. Laws of motion") },
                    shape = MaterialTheme.shapes.medium,
                )
                OutlinedTextField(
                    count,
                    { count = it },
                    Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Questions (1–50)") },
                    shape = MaterialTheme.shapes.medium,
                )
                if (!valid)
                    Text(
                        "Enter a whole number from 1 to 50.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                    shape = MaterialTheme.shapes.medium,
                    enabled = !busy && topic.isNotBlank() && valid,
                    onClick = {
                        val value = topic.trim()
                        runRequest { account.submit(value, requireNotNull(qty)) }
                    },
                ) {
                    Text("Request worksheet")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotEmpty())
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
            }
        }
        item { SectionHeader("Requests") }
        if (rows.isEmpty())
            item {
                StudyCard {
                    Text(
                        "No worksheet requests yet. Requests stay on this device for this account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        items(rows, key = { it.requestKey }) { row ->
            StudyCard {
                Text(row.topic, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${row.quantity} questions · ${row.status?:"Unconfirmed"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor(row.status),
                )
                Text(
                    "Saved " +
                        java.text.DateFormat.getDateTimeInstance()
                            .format(java.util.Date(row.updated)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    enabled = !busy,
                    onClick = { runRequest { account.sync(row.requestKey) } },
                ) {
                    Text(if (row.jobId == null) "Retry submission" else "Refresh status")
                }
            }
        }
    }
}

@Composable
internal fun statusColor(status: String?) =
    when (status) {
        "succeeded" -> MaterialTheme.colorScheme.tertiary
        "failed" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
