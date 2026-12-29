package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.fifthbrain.theme.Spacing

@Composable
internal fun Learn(
    rows: List<Worksheet>,
    topic: String,
    edit: (String) -> Unit,
    explain: (String) -> Unit,
    practice: () -> Unit,
) {
    LazyColumn(
        Modifier.imePadding(),
        contentPadding = PaddingValues(Spacing.s5),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                Text("Study topics", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Ask for a lesson or choose a previous topic for more practice.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            StudyCard {
                OutlinedTextField(
                    topic,
                    { if (it.length <= 160) edit(it) },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Topic") },
                    placeholder = { Text("e.g. Rotational motion") },
                    shape = MaterialTheme.shapes.medium,
                )
                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                    shape = MaterialTheme.shapes.medium,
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
        }
        item { Text("Previous topics", style = MaterialTheme.typography.titleMedium) }
        val topics = rows.distinctBy { it.topic }
        if (topics.isEmpty())
            item { EmptyCard("No topics yet. Request a worksheet to see its topic here.") }
        items(topics, key = { it.requestKey }) { row ->
            StudyCard({ edit(row.topic) }) {
                Text(row.topic, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${row.quantity} questions · ${row.status ?: "Unconfirmed"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = statusColor(row.status),
                )
            }
        }
        item {
            OutlinedButton(
                practice,
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Practice with a worksheet")
            }
        }
    }
}
