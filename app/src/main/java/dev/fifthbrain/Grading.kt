package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Entity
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
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Answer grading", style = MaterialTheme.typography.headlineMedium) }
        item {
            OutlinedTextField(
                script,
                { script = it },
                enabled = !busy,
                label = { Text("Question and worked answer") },
                minLines = 4,
            )
        }
        item {
            val size = script.toByteArray().size
            Text("$size / 8000 bytes · Saved on this device")
            Button(
                enabled = !busy && script.isNotBlank() && size <= 8000,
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
            Text(message)
        }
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
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(row.script)
                    Text(row.status ?: "Unconfirmed", style = MaterialTheme.typography.labelLarge)
                    row.feedback?.let { Text(it) }
                    if (row.jobId == null)
                        TextButton(enabled = !busy, onClick = { send(row) }) {
                            Text("Retry submission")
                        }
                    if (failure.isNotEmpty()) {
                        Text(failure)
                        TextButton({ retry++ }) { Text("Retry grading status") }
                    }
                }
            }
        }
    }
}
