package dev.fifthbrain

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fifthbrain.theme.Spacing
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.websocket.*
import kotlinx.coroutines.*

enum class Page {
    Library,
    Learn,
    Assessment,
    Tutor,
    Account,
}

@Composable
fun Study(db: StudyDatabase) {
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
        mutableStateOf(if (privacy.pending != null) Page.Account else Page.Library)
    }
    var busy by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf<StudyAccount?>(null) }
    var tutorDraft by remember { mutableStateOf("") }
    fun explain(prompt: String) {
        tutorDraft = prompt.take(6000)
        page = Page.Tutor
    }
    var topic by remember { mutableStateOf("") }
    Column(Modifier.safeDrawingPadding()) {
        StudyTabs(page, !busy) {
            tutorDraft = ""
            page = it
        }
        val current = account
        when (page) {
            Page.Library -> Library(db.cards(), current, ::explain, db.sessions())
            Page.Account ->
                AccountPanel(http, db, current, privacy, busy, { busy = it }) {
                    account = it
                    topic = ""
                    tutorDraft = ""
                    if (it != null) page = Page.Assessment
                }
            Page.Tutor ->
                if (current == null)
                    Button({ page = Page.Account }, Modifier.padding(20.dp)) {
                        Text("Sign in to chat")
                    }
                else
                    Tutor(
                        remember(current) { TutorSocket().connection(http, current.session) },
                        tutorDraft,
                        db.sessions(),
                    )
            else ->
                if (current == null) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Sign in to request worksheets and track your topics.")
                        Button({ page = Page.Account }) { Text("Sign in") }
                    }
                } else
                    key(current) {
                        val rows by
                            remember { current.cache.observe(current.owner) }
                                .collectAsStateWithLifecycle(emptyList())
                        if (page == Page.Learn) {
                            LazyColumn(contentPadding = PaddingValues(20.dp)) {
                                item {
                                    Text(
                                        "Study topics",
                                        style = MaterialTheme.typography.headlineMedium,
                                    )
                                    Text(
                                        "Ask for a lesson or choose a previous topic for more practice."
                                    )
                                    OutlinedTextField(
                                        topic,
                                        { if (it.length <= 160) topic = it },
                                        label = { Text("Topic") },
                                    )
                                    Button(
                                        enabled = topic.isNotBlank(),
                                        onClick = {
                                            explain(
                                                "Teach me $topic for JEE with a worked example and a practice question."
                                            )
                                        },
                                    ) {
                                        Text("Draft tutor question")
                                    }
                                }
                                items(rows.distinctBy { it.topic }) { row ->
                                    OutlinedButton({ topic = row.topic }) { Text(row.topic) }
                                }
                                item {
                                    Button({ page = Page.Assessment }) {
                                        Text("Practice with a worksheet")
                                    }
                                }
                            }
                        } else {
                            var grading by remember { mutableStateOf(false) }
                            Column {
                                Row {
                                    TextButton({ grading = false }) { Text("Worksheets") }
                                    TextButton({ grading = true }) { Text("Answer grading") }
                                }
                                if (grading) Grading(current)
                                else Assessment(current, rows, topic) { topic = it }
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
        contentPadding = PaddingValues(Spacing.s5),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        item { Text("Worksheets", style = MaterialTheme.typography.headlineMedium) }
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
        item { Text("Requests", style = MaterialTheme.typography.titleMedium) }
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

@Composable
internal fun StudyTabs(page: Page, enabled: Boolean, select: (Page) -> Unit) {

    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer, shadowElevation = 3.dp) {
        BoxWithConstraints {
            val scaledWidth =
                maxWidth.value / androidx.compose.ui.platform.LocalDensity.current.fontScale
            val compact = scaledWidth < 380
            val scroll = scaledWidth < 320
            Row(
                Modifier.fillMaxWidth()
                    .selectableGroup()
                    .then(
                        if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                    )
            ) {
                Page.entries.forEach { destination ->
                    val weight =
                        when (destination) {
                            Page.Assessment -> 1.8f
                            Page.Account -> 1.3f
                            Page.Library -> 1.2f
                            else -> 1f
                        }
                    val selected = destination == page
                    Tab(
                        selected = selected,
                        enabled = enabled,
                        onClick = { select(destination) },
                        selectedContentColor = colors.primary,
                        unselectedContentColor = colors.onSurfaceVariant,
                        modifier =
                            if (scroll) Modifier.widthIn(min = Spacing.s12)
                            else Modifier.weight(weight),
                    ) {
                        Box(
                            Modifier.heightIn(min = Spacing.s12)
                                .then(
                                    if (scroll) Modifier.padding(horizontal = Spacing.s3)
                                    else Modifier.fillMaxWidth()
                                ),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            Text(
                                destination.name,
                                style =
                                    if (compact) MaterialTheme.typography.labelMedium
                                    else MaterialTheme.typography.labelLarge,
                            )
                            if (selected)
                                HorizontalDivider(
                                    Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
                                    thickness = Spacing.s0_5,
                                    color = colors.primary,
                                )
                        }
                    }
                }
            }
        }
    }
}
