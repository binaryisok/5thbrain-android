package dev.fifthbrain

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.room.Entity
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

const val CREATE_SNAPSHOTS =
    """CREATE TABLE snapshots(owner TEXT NOT NULL, resource TEXT NOT NULL, payload TEXT NOT NULL, saved INTEGER NOT NULL, PRIMARY KEY(owner,resource))"""

@Entity(tableName = "snapshots", primaryKeys = ["owner", "resource"])
data class Snapshot(val owner: String, val resource: String, val payload: String, val saved: Long)

class Remote(val client: StudyClient, val owner: String, val cache: Worksheets) {
    suspend fun read(
        resource: String,
        refresh: Boolean,
        show: (JsonObject) -> Unit,
        fetch: suspend StudyClient.() -> JsonObject,
    ) {
        val old = cache.snapshot(owner, resource)
        if (old != null) {
            show(Json.parseToJsonElement(old.payload).jsonObject)
            if (!refresh && System.currentTimeMillis() - old.saved in 0L until 60000L) return
        }
        val fresh = client.fetch()
        cache.store(Snapshot(owner, resource, fresh.toString(), System.currentTimeMillis()))
        show(fresh)
    }
}

private enum class Section {
    Lessons,
    Lesson,
    Questions,
    Question,
    Assessments,
    Assessment,
    Decks,
    Cards,
    Due,
}

private data class Route(val section: Section, val id: String = "", val cursor: String? = null) {
    suspend fun load(client: StudyClient) =
        with(client) {
            when (section) {
                Section.Lessons -> listLessons(cursor)
                Section.Lesson -> getLesson(id)
                Section.Questions -> listQuestions(cursor)
                Section.Question -> getQuestion(id)
                Section.Assessments -> listAssessments(cursor)
                Section.Assessment -> getAssessment(id)
                Section.Decks -> listDecks(cursor)
                Section.Cards -> listCards(id, cursor)
                Section.Due -> listDueCards(cursor)
            }
        }
}

private fun JsonObject.string(key: String) = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.rich(key: String) = getValue(key).jsonObject.string("body")

private fun JsonObject.rows(key: String) = get(key)?.jsonArray?.map { it.jsonObject }.orEmpty()

@Composable
fun RemoteStudy(page: Page, remote: Remote, logout: () -> Unit) {
    val root =
        when (page) {
            Page.Account -> {
                Column(Modifier.padding(20.dp)) {
                    Text("Study v2 · " + remote.client.origin)
                    Button(logout) { Text("Sign out on this device") }
                }
                return
            }
            Page.Tutor -> {
                Tutor(remember { LiveTutor(remote.client) })
                return
            }
            Page.Today,
            Page.Learn -> Section.Lessons
            Page.Assessment -> Section.Assessments
            Page.Library -> Section.Questions
        }
    var stack by remember { mutableStateOf(listOf(Route(root))) }
    val route = stack.last()
    fun open(next: Route) {
        stack = stack + next
    }
    fun back() {
        stack = stack.dropLast(1)
    }
    BackHandler(stack.size > 1) { back() }
    Column {
        if (page == Page.Library)
            Row {
                listOf(Section.Questions, Section.Decks, Section.Due).forEach { section ->
                    TextButton({ stack = listOf(Route(section)) }) {
                        Text(if (section == Section.Due) "Due cards" else section.name)
                    }
                }
            }
        key(route) {
            var data by remember { mutableStateOf<JsonObject?>(null) }
            var refresh by remember { mutableIntStateOf(0) }
            var loading by remember { mutableStateOf(true) }
            var error by remember { mutableStateOf("") }
            LaunchedEffect(refresh) {
                loading = true
                error = ""
                attempt({ error = it }) {
                    remote.read(
                        "${route.section}/${route.id}/${route.cursor.orEmpty()}",
                        refresh > 0,
                        { data = it },
                    ) {
                        route.load(this)
                    }
                }
                loading = false
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row {
                        if (stack.size > 1) TextButton({ back() }) { Text("Back") }
                        TextButton({ refresh++ }, enabled = !loading) { Text("Refresh") }
                    }
                    Text(route.section.name, style = MaterialTheme.typography.headlineMedium)
                    if (loading) LinearProgressIndicator()
                    if (error.isNotEmpty())
                        Text(if (data == null) error else "Showing saved content. $error")
                }
                val content = data ?: return@LazyColumn
                val rows = content.rows("items")
                when (route.section) {
                    Section.Lesson -> {
                        item {
                            Text(
                                content.string("title"),
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        items(content.rows("sections")) { section ->
                            Text(
                                section.string("title"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(section.rich("content"))
                        }
                    }
                    Section.Assessment -> {
                        item {
                            Text(
                                content.string("title") +
                                    " · " +
                                    content.string("duration_minutes") +
                                    " min"
                            )
                        }
                        content.rows("sections").forEach { section ->
                            item {
                                Text(
                                    section.string("title"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            itemsIndexed(section.getValue("question_ids").jsonArray) { index, id ->
                                OutlinedButton({
                                    open(Route(Section.Question, id.jsonPrimitive.content))
                                }) {
                                    Text("Question ${index+1}")
                                }
                            }
                        }
                    }
                    Section.Question -> item { QuestionBody(content) }
                    else -> {
                        if (rows.isEmpty()) item { Text("No items available.") }
                        items(rows, key = { it.string("id") }) { row ->
                            val id = row.string("id")
                            when (route.section) {
                                Section.Cards,
                                Section.Due -> RemoteCard(remote, row) { refresh++ }
                                Section.Questions -> QuestionBody(row)
                                else -> {
                                    val target =
                                        when (route.section) {
                                            Section.Decks -> Section.Cards
                                            Section.Lessons -> Section.Lesson
                                            else -> Section.Assessment
                                        }
                                    ElevatedCard(
                                        onClick = { open(Route(target, id)) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(
                                                row.string("title"),
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                when (target) {
                                                    Section.Cards ->
                                                        row.string("card_count") +
                                                            " cards · " +
                                                            row.string("due_count") +
                                                            " due"
                                                    Section.Lesson ->
                                                        row.string("estimated_minutes") + " min"
                                                    else ->
                                                        row.string("question_count") + " questions"
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        content["page"]
                            ?.jsonObject
                            ?.get("next_cursor")
                            ?.jsonPrimitive
                            ?.contentOrNull
                            ?.let { cursor ->
                                item {
                                    Button({ open(route.copy(cursor = cursor)) }) {
                                        Text("Next page")
                                    }
                                }
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionBody(row: JsonObject) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(row.rich("stem"), style = MaterialTheme.typography.titleMedium)
            row.rows("options").forEach { Text(it.string("label") + " · " + it.rich("content")) }
        }
    }
}

@Composable
private fun RemoteCard(remote: Remote, row: JsonObject, refresh: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<V2CardReviewCreate?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(row.rich("front"), style = MaterialTheme.typography.titleMedium)
            if (!revealed) TextButton({ revealed = true }) { Text("Reveal answer") }
            else {
                Text(row.rich("back"))
                Row {
                    listOf("again", "good").forEach { rating ->
                        TextButton(
                            enabled = !busy && (pending == null || pending?.rating == rating),
                            onClick = {
                                val review =
                                    pending
                                        ?: V2CardReviewCreate(
                                            UUID.randomUUID().toString(),
                                            rating,
                                            Instant.now().toString(),
                                        )
                                pending = review
                                busy = true
                                scope.launch {
                                    error = ""
                                    attempt({ error = it }) {
                                        remote.client.reviewCard(row.string("id"), review)
                                        remote.cache.invalidateCards(remote.owner)
                                        pending = null
                                        revealed = false
                                        refresh()
                                    }
                                    busy = false
                                }
                            },
                        ) {
                            Text(
                                if (pending?.rating == rating) "Retry $rating"
                                else rating.replaceFirstChar { it.uppercase() }
                            )
                        }
                    }
                }
                if (error.isNotEmpty()) Text(error)
            }
        }
    }
}
