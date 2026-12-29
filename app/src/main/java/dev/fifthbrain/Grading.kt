package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Entity
import dev.fifthbrain.theme.Spacing
import dev.fifthbrain.theme.StudyType
import java.util.UUID
import kotlinx.coroutines.*

const val CREATE_EVALUATIONS =
    """CREATE TABLE evaluations (
owner TEXT NOT NULL, requestKey TEXT NOT NULL, script TEXT NOT NULL,
created INTEGER NOT NULL, jobId TEXT, status TEXT, feedback TEXT,
PRIMARY KEY(owner,requestKey))"""

@Entity(tableName = "evaluations", primaryKeys = ["owner", "requestKey"])
data class Evaluation(
    val owner: String,
    val requestKey: String,
    val script: String,
    val created: Long,
    val jobId: String? = null,
    val status: String? = null,
    val feedback: String? = null,
)

suspend fun StudyAccount.grade(row: Evaluation) {
    require(owner == row.owner)
    val fresh =
        if (row.jobId == null) {
            val response =
                session.call { evaluations(it, row.requestKey, EvaluationsRequest(row.script)) }
            row.copy(jobId = response.id, status = response.status.name)
        } else {
            val response = session.call { evaluation(it, row.jobId) }
            check(response.id == row.jobId)
            row.copy(status = response.status.name, feedback = response.result?.feedback)
        }
    cache.saveGrade(fresh)
}

@Composable
fun Grading(account: StudyAccount) {
    val rows by
        remember(account) { account.cache.grades(account.owner) }
            .collectAsStateWithLifecycle(emptyList())
    var script by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun send(row: Evaluation, newSubmission: Boolean = false) {
        busy = true
        scope.launch {
            message = ""
            attempt({ message = it }) {
                account.cache.saveGrade(row)
                if (newSubmission) script = ""
                account.grade(row)
            }
            busy = false
        }
    }
    LazyColumn(
        Modifier.imePadding(),
        contentPadding = PaddingValues(Spacing.s5),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        item { Text("Answer grading", style = MaterialTheme.typography.headlineMedium) }
        item {
            StudyCard {
                val length = scriptLength(script)
                val tooLong = length > SCRIPT_LIMIT
                Text("Submit an answer", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    script,
                    { script = it },
                    Modifier.fillMaxWidth(),
                    enabled = !busy,
                    isError = tooLong,
                    label = { Text("Question and worked answer") },
                    minLines = 4,
                    shape = MaterialTheme.shapes.medium,
                )
                Text(
                    if (tooLong) "${counter(length)} · Shorten the answer to submit."
                    else "${counter(length)} · Saved on this device",
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (tooLong) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                    shape = MaterialTheme.shapes.medium,
                    enabled = !busy && script.isNotBlank() && !tooLong,
                    onClick = {
                        send(
                            Evaluation(
                                account.owner,
                                UUID.randomUUID().toString(),
                                script,
                                System.currentTimeMillis(),
                            ),
                            true,
                        )
                    },
                ) {
                    Text("Submit for grading")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotEmpty()) ErrorText(message)
            }
        }
        item { Text("Submissions", style = MaterialTheme.typography.titleMedium) }
        if (rows.isEmpty())
            item { EmptyCard("No answers submitted yet. Submissions stay on this device.") }
        items(rows, key = { it.requestKey }) { row ->
            var retry by remember { mutableIntStateOf(0) }
            var failure by remember { mutableStateOf("") }
            LaunchedEffect(row.jobId, row.status, row.feedback, retry) {
                if (row.jobId != null && row.status != "failed" && row.feedback == null) {
                    while (true) {
                        failure = ""
                        attempt({ failure = it }) { account.grade(row) }
                        if (failure.isNotEmpty()) break
                        delay(10000)
                    }
                }
            }
            StudyCard {
                Text(
                    row.script,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    row.status ?: "Unconfirmed",
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor(row.status),
                )
                row.feedback?.let { Text(it, style = StudyType.reading) }
                if (failure.isNotEmpty()) ErrorText(failure)
                if (row.jobId == null)
                    RetryButton("Retry submission", enabled = !busy) { send(row) }
                else if (failure.isNotEmpty()) RetryButton("Retry grading status") { retry++ }
            }
        }
    }
}

/** Length as the contract counts it: JSON Schema maxLength counts code points. */
internal fun scriptLength(script: String) = script.codePointCount(0, script.length)

/** The OpenAPI maxLength for an answer script. */
internal const val SCRIPT_LIMIT = 8000

private fun counter(length: Int) =
    "%,d / %,d characters".format(java.util.Locale.ROOT, length, SCRIPT_LIMIT)

@Composable
private fun ErrorText(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)

@Composable
private fun RetryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedButton(
        onClick,
        Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(label)
    }
