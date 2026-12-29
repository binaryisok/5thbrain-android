package dev.fifthbrain

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.websocket.*
import java.net.URI
import kotlinx.coroutines.*
import kotlinx.serialization.json.jsonPrimitive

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
    var page by remember { mutableStateOf(Page.Library) }
    var remote by remember { mutableStateOf<Remote?>(null) }
    var account by remember { mutableStateOf<StudyAccount?>(null) }
    var tutorDraft by remember { mutableStateOf("") }
    fun explain(prompt: String) {
        tutorDraft = prompt.take(6000)
        page = Page.Tutor
    }
    var topic by remember { mutableStateOf("") }
    Column(Modifier.safeDrawingPadding()) {
        ScrollableTabRow(page.ordinal, edgePadding = 0.dp) {
            Page.entries.forEach {
                Tab(
                    selected = it == page,
                    onClick = {
                        tutorDraft = ""
                        page = it
                    },
                    text = { Text(it.name) },
                )
            }
        }
        val current = account
        val connected = remote
        if (connected != null)
            key(connected, page) {
                RemoteStudy(page, connected) {
                    remote = null
                    page = Page.Library
                }
            }
        else
            when (page) {
                Page.Library -> Library(db.cards(), current, ::explain)
                Page.Account ->
                    AccountPanel(
                        http,
                        db,
                        current,
                        {
                            remote = it
                            page = Page.Learn
                        },
                    ) {
                        account = it
                        topic = ""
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
private fun AccountPanel(
    http: HttpClient,
    db: StudyDatabase,
    current: StudyAccount?,
    connect: (Remote) -> Unit,
    change: (StudyAccount?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var v2 by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Study account", style = MaterialTheme.typography.headlineMedium)
        if (current == null) {
            Text("Use your trusted HTTPS server. Sign-in lasts until this activity closes.")
            OutlinedTextField(
                server,
                { server = it },
                singleLine = true,
                label = { Text("Server URL") },
            )
            Row {
                Checkbox(
                    v2,
                    {
                        v2 = it
                        password = ""
                    },
                    enabled = !busy,
                )
                Text("Tutor v2 and study catalogue (Supabase)", Modifier.padding(top = 10.dp))
            }
            if (!v2)
                OutlinedTextField(
                    email,
                    { email = it },
                    singleLine = true,
                    label = { Text("Email") },
                )
            OutlinedTextField(
                password,
                { password = it },
                singleLine = true,
                label = { Text(if (v2) "Supabase access token" else "Password") },
                visualTransformation = PasswordVisualTransformation(),
            )
            val origin = server.trim().trimEnd('/')
            val valid =
                runCatching {
                        val u = URI(origin)
                        u.scheme == "https" &&
                            u.host != null &&
                            u.rawAuthority == u.authority &&
                            u.userInfo == null &&
                            u.path.isEmpty() &&
                            u.fragment == null &&
                            u.query == null
                    }
                    .getOrDefault(false)
            Button(
                enabled = !busy && valid && (v2 || email.isNotBlank()) && password.isNotEmpty(),
                onClick = {
                    busy = true
                    scope.launch {
                        attempt({ message = it }) {
                            if (v2) {
                                val client = StudyClient(http, origin, password.trim())
                                val owner = client.getMe().getValue("id").jsonPrimitive.content
                                password = ""
                                connect(Remote(client, "$origin|$owner", db.worksheets()))
                                return@attempt
                            }
                            val api = Backend(http, origin)
                            val session =
                                Session(api, api.login(LoginRequest(email.trim(), password)))
                            password = ""
                            val me = session.call { me(it) }
                            change(StudyAccount(session, "$origin|${me.id}", db.worksheets()))
                        }
                        busy = false
                    }
                },
            ) {
                Text("Sign in")
            }
        } else {
            Text("Signed in to " + current.owner.substringBefore('|'))
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        attempt({ message = "Signed out locally. Server logout failed." }) {
                            current.session.call { logout(it) }
                        }
                        change(null)
                        busy = false
                    }
                },
            ) {
                Text("Sign out")
            }
        }
        if (busy) LinearProgressIndicator()
        Text(message)
    }
}

@Composable
private fun Assessment(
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
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Worksheets", style = MaterialTheme.typography.headlineMedium) }
        item {
            OutlinedTextField(topic, { if (it.length <= 160) edit(it) }, label = { Text("Topic") })
        }
        item {
            OutlinedTextField(
                count,
                { count = it },
                singleLine = true,
                label = { Text("Questions (1–50)") },
            )
        }
        item {
            val qty = count.toIntOrNull()
            Button(
                enabled = !busy && topic.isNotBlank() && qty != null && qty in 1..50,
                onClick = {
                    val value = topic.trim()
                    runRequest { account.submit(value, requireNotNull(qty)) }
                },
            ) {
                Text("Request worksheet")
            }
            if (busy) LinearProgressIndicator()
            if (message.isNotEmpty()) Text(message)
        }
        items(rows, key = { it.requestKey }) { row ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(row.topic, style = MaterialTheme.typography.titleMedium)
                    Text("${row.quantity} questions · ${row.status?:"Unconfirmed"}")
                    Text(
                        "Saved " +
                            java.text.DateFormat.getDateTimeInstance()
                                .format(java.util.Date(row.updated))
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
}
