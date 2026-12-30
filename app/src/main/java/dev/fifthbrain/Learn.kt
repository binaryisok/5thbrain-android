package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.Shape
import dev.fifthbrain.theme.Spacing

// Learn laid out after the Stitch roadmap and lesson reader references (J3-01 `04-lesson-roadmap`,
// J3-04 `10-learn-lesson-reader`). The app has no chapters or lessons yet, so the roadmap path
// lists the student's worksheet topics and the reader's bottom action bar holds the practice
// action.

@Composable
internal fun Learn(
    rows: List<Worksheet>,
    topic: String,
    edit: (String) -> Unit,
    explain: (String) -> Unit,
    practice: () -> Unit,
) {
    val topics = rows.distinctBy { it.topic }
    // The pinned practice bar sits where the mic FAB would float.
    HideVoiceFab()
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(PageGutter),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            item {
                PageTitle("Learn", "Ask for a lesson or choose a previous topic for more practice.")
            }
            item {
                LevelCard {
                    Text("Ask for a lesson", style = MaterialTheme.typography.titleMedium)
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
            item {
                SectionHeader(
                    "Previous topics",
                    topics.size.takeIf { it > 0 }?.let { count(it, "topic") },
                )
            }
            if (topics.isEmpty())
                item { EmptyCard("No topics yet. Request a worksheet to see its topic here.") }
            items(topics, key = { it.requestKey }) { row ->
                TopicNode(row, last = row === topics.last()) { edit(row.topic) }
            }
        }
        // The reader's bottom action bar: a top divider and one full-width action.
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(Spacing.s4)
        ) {
            OutlinedButton(
                practice,
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text("Practice with a worksheet")
                Spacer(Modifier.width(Spacing.s2))
                Icon(painterResource(R.drawable.chevron_right), null)
            }
        }
    }
}

/**
 * One step of the roadmap path: a 32 dp node in the status colour joined to the next node by a
 * line, and a card with the topic, a question-count chip and the status.
 */
@Composable
private fun TopicNode(row: Worksheet, last: Boolean, use: () -> Unit) {
    val tone = statusColor(row.status)
    Row(
        Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        Column(
            Modifier.width(Spacing.s8).fillMaxHeight().clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                Modifier.size(Spacing.s8),
                shape = Shape.full,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, tone),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(Modifier.size(Spacing.s2).background(tone, Shape.full))
                }
            }
            if (!last)
                Box(
                    Modifier.width(1.dp)
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
        }
        LevelCard(use, Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.topic,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    row.status ?: "Unconfirmed",
                    style = MaterialTheme.typography.labelLarge,
                    color = tone,
                )
            }
            Surface(
                shape = Shape.full,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text(
                    count(row.quantity, "question"),
                    Modifier.padding(horizontal = Spacing.s3, vertical = Spacing.s1),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
