package dev.fifthbrain

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fifthbrain.theme.Shape
import dev.fifthbrain.theme.Spacing
import dev.fifthbrain.theme.StudyType
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** Flashcard review session laid out after the Stitch reference (J7-02). */
@Composable
fun Review(
    dao: Cards,
    cards: List<Card>?,
    clock: () -> Long = System::currentTimeMillis,
    exit: () -> Unit,
) {
    BackHandler(onBack = exit)
    // The grading buttons sit at the bottom edge, where the mic FAB would cover Good.
    HideVoiceFab()
    val now = rememberNow(clock)
    var reviewed by rememberSaveable { mutableIntStateOf(0) }
    val due = cards?.count { it.dueAt <= now } ?: 0
    val card = cards?.nextDue(now)
    Column(
        Modifier.fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = Spacing.s4, vertical = Spacing.s2),
        verticalArrangement = Arrangement.spacedBy(Spacing.s4),
    ) {
        ReviewBar(reviewed, reviewed + due, exit)
        DeckChip("My flashcards")
        when {
            cards == null ->
                SkeletonCard(
                    Modifier.heightIn(min = (LocalConfiguration.current.screenHeightDp * 0.6f).dp),
                    lines = 3,
                    label = "Loading cards",
                    shape = MaterialTheme.shapes.large,
                )
            card == null ->
                StudyCard {
                    Text("All caught up", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        nextDue(cards, now),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        exit,
                        Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Back to library")
                    }
                }
            else -> key(card.id, card.dueAt) { ReviewCard(dao, card, now, clock) { reviewed += 1 } }
        }
    }
}

/** The current time from [clock], refreshed every second so due counts stay current. */
@Composable
internal fun rememberNow(clock: () -> Long): Long {
    val ticks =
        remember(clock) {
            flow {
                while (true) {
                    emit(clock())
                    delay(1000)
                }
            }
        }
    return ticks.collectAsStateWithLifecycle(initialValue = clock()).value
}

/** Library entry to a review session (J7-01): the due count and time, or the next due time. */
@Composable
internal fun ReviewEntry(cards: List<Card>, clock: () -> Long, start: () -> Unit) {
    val now = rememberNow(clock)
    val due = cards.count { it.dueAt <= now }
    LevelCard {
        if (due > 0) {
            Text(dueSummary(due), style = MaterialTheme.typography.titleMedium)
            Button(
                start,
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Start review")
            }
        } else {
            Text("All caught up", style = MaterialTheme.typography.titleMedium)
            Text(
                nextDue(cards, now),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Seconds a review usually takes per card, for the "~M min" estimate. */
private const val SECONDS_PER_CARD = 10

/** "1 card due · ~1 min", rounding the estimate up to whole minutes. */
internal fun dueSummary(due: Int): String {
    val minutes = maxOf(1, (due * SECONDS_PER_CARD + 59) / 60)
    return "$due ${if (due == 1) "card" else "cards"} due · ~$minutes min"
}

/** When the next card falls due, for the caught-up states. */
internal fun nextDue(cards: List<Card>, now: Long): String {
    val next = cards.filter { it.dueAt > now }.minOfOrNull { it.dueAt }
    return if (next == null) "No cards are due right now."
    else "Next card due in ${interval(next - now)}."
}

/** Close button, session progress bar and a tabular "reviewed / total" count. */
@Composable
private fun ReviewBar(reviewed: Int, total: Int, exit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(exit, Modifier.size(Spacing.s12)) {
            Icon(
                painterResource(R.drawable.close),
                "Close review",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        LinearProgressIndicator(
            progress = { if (total == 0) 1f else reviewed.toFloat() / total },
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.s3),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.surfaceContainer,
            drawStopIndicator = {},
        )
        Text(
            "$reviewed / $total",
            style = StudyType.numeric,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DeckChip(name: String) {
    Surface(
        shape = Shape.full,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            Modifier.heightIn(min = 32.dp).padding(horizontal = Spacing.s3),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(Spacing.s2)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape)
            )
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ColumnScope.ReviewCard(
    dao: Cards,
    card: Card,
    now: Long,
    clock: () -> Long,
    graded: () -> Unit,
) {
    var revealed by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun submit(grade: Grade) {
        if (saving) return
        saving = true
        scope.launch {
            val next = card.scheduled(grade, clock())
            try {
                if (dao.grade(card.id, card.dueAt, next.dueAt, next.intervalDays) > 0) graded()
                // Room invalidation replaces this card and its saving state.
            } catch (e: SQLiteException) {
                saving = false
                error = true
            }
        }
    }
    val minHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val area = maxHeight
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = area),
            verticalArrangement = Arrangement.Center,
        ) {
            Flashcard(card, revealed, Modifier.heightIn(min = minHeight.coerceAtMost(area))) {
                revealed = true
            }
        }
    }
    if (error)
        Text(
            "Couldn’t save review. Try again.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    val tall = Modifier.heightIn(min = 56.dp)
    if (!revealed) {
        Button({ revealed = true }, tall.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
            Text("Reveal answer", style = MaterialTheme.typography.titleSmall)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s2)) {
            val again = MaterialTheme.colorScheme.error
            OutlinedButton(
                { submit(Grade.AGAIN) },
                tall.weight(1f),
                enabled = !saving,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = again),
            ) {
                GradeLabel("Again", interval(card.scheduled(Grade.AGAIN, now).dueAt - now))
            }
            Button(
                { submit(Grade.GOOD) },
                tall.weight(1f),
                enabled = !saving,
                shape = MaterialTheme.shapes.medium,
            ) {
                GradeLabel("Good", interval(card.scheduled(Grade.GOOD, now).dueAt - now))
            }
        }
    }
}

/** The card itself: labelled prompt, and the labelled answer under a divider once revealed. */
@Composable
private fun Flashcard(card: Card, revealed: Boolean, modifier: Modifier, reveal: () -> Unit) {
    Surface(
        reveal,
        modifier.fillMaxWidth(),
        enabled = !revealed,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(Spacing.s5),
            verticalArrangement = Arrangement.spacedBy(Spacing.s2, Alignment.CenterVertically),
        ) {
            Text(
                "Prompt",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(card.prompt, style = StudyType.reading)
            if (revealed) {
                HorizontalDivider(
                    Modifier.padding(vertical = Spacing.s4),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    "Answer",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(card.answer, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun GradeLabel(grade: String, interval: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(grade, style = MaterialTheme.typography.titleSmall)
        Text(interval, style = MaterialTheme.typography.labelMedium)
    }
}

/** Short interval label for a grade button, such as "10m", "5h" or "2d". */
internal fun interval(millis: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis).coerceAtLeast(1)
    return when {
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        else -> "${minutes / (24 * 60)}d"
    }
}
