package dev.fifthbrain

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.fifthbrain.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Today after the Stitch home reference (J0-02 `01-home-today.png`, audit A-02): the first screen
// after launch and sign-in. It shows what the app knows on the device: due flashcards, the latest
// worksheet request and a short plan, in the reference's card order. Streak, days to the exam and
// mastery rings have no source in
// the active backend contract yet, so they are left out rather than drawn with made-up values.

/** "Good morning" before noon, "Good afternoon" before 17:00, then "Good evening". */
internal fun greeting(hour: Int) =
    when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

/** One row of Today's plan and where it leads. */
internal data class PlanStep(val title: String, val detail: String, val go: PlanTarget)

internal enum class PlanTarget {
    Review,
    Practice,
    Tutor,
    SignIn,
}

/** Today's plan from local state: due cards, an unfinished worksheet, then a tutor question. */
internal fun todayPlan(due: Int, latest: Worksheet?, signedIn: Boolean): List<PlanStep> =
    buildList {
        if (due > 0)
            add(PlanStep("Review ${count(due, "due card")}", dueSummary(due), PlanTarget.Review))
        if (signedIn) {
            if (latest != null && latest.status !in listOf("succeeded", "failed"))
                add(
                    PlanStep(
                        "Check your ${latest.topic} worksheet",
                        "Requested ${count(latest.quantity, "question")}",
                        PlanTarget.Practice,
                    )
                )
            else
                add(
                    PlanStep(
                        "Request a practice set",
                        "Pick a topic and a size",
                        PlanTarget.Practice,
                    )
                )
            add(PlanStep("Ask the tutor one question", "Text or voice", PlanTarget.Tutor))
        } else
            add(
                PlanStep(
                    "Sign in to practise",
                    "Worksheets, answer grading and the tutor",
                    PlanTarget.SignIn,
                )
            )
    }

/**
 * The Today screen. [cards] is null while the deck loads. [go] opens a plan step's destination and
 * [account] opens Account, which sits behind the app bar button instead of a bottom bar slot.
 *
 * The order follows the reference: an app bar titled Today, the greeting, Continue learning, the
 * Flashcards due card with Start review beside the count, then Today's plan as one card of divided
 * rows. The plan rows have no completion state on the device, so they open their screen with a
 * chevron instead of drawing checkboxes.
 */
@Composable
internal fun Today(
    cards: List<Card>?,
    worksheets: List<Worksheet>,
    signedIn: Boolean,
    clock: () -> Long,
    go: (PlanTarget) -> Unit,
    account: () -> Unit,
) {
    val now = rememberNow(clock)
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(now).atZone(zone)
    val latest = worksheets.maxByOrNull { it.updated }
    val due = cards?.count { it.dueAt <= now } ?: 0
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(PageGutter),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        item { TodayBar(account) }
        item {
            Column(
                Modifier.padding(top = Spacing.s3, bottom = Spacing.s3),
                verticalArrangement = Arrangement.spacedBy(Spacing.s1),
            ) {
                Text(
                    greeting(date.hour),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()).format(date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (signedIn && latest != null) {
            item {
                LevelCard({ go(PlanTarget.Practice) }) {
                    Text(
                        "Continue learning",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(latest.topic, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${count(latest.quantity, "question")} · ${latest.status ?: "Unconfirmed"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor(latest.status),
                    )
                }
            }
        }
        item {
            when {
                cards == null -> SkeletonCard(lines = 1, label = "Loading cards")
                cards.isEmpty() ->
                    LevelCard {
                        Text("No flashcards yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Add cards in Review to study them offline.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                else -> DueCard(due, cards, now) { go(PlanTarget.Review) }
            }
        }
        item { PlanCard(todayPlan(due, latest, signedIn), go) }
    }
}

/** The app bar: the 5thbrain mark, the Today title and the Account button at the end. */
@Composable
private fun TodayBar(account: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.school), null, tint = MaterialTheme.colorScheme.primary)
        Text(
            "Today",
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        IconButton(account, Modifier.size(Spacing.s12)) {
            Icon(
                painterResource(R.drawable.person),
                "Account",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Flashcards due" with the count and estimate, and Start review at the end of the row. */
@Composable
private fun DueCard(due: Int, cards: List<Card>, now: Long, start: () -> Unit) {
    LevelCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                Text(
                    if (due > 0) "Flashcards due" else "All caught up",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (due > 0) dueSummary(due) else nextDue(cards, now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (due > 0)
                Button(
                    start,
                    Modifier.heightIn(min = Spacing.s12),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text("Start review")
                }
        }
    }
}

/** Today's plan as one card: a title, then one tappable row per step with dividers between. */
@Composable
private fun PlanCard(steps: List<PlanStep>, go: (PlanTarget) -> Unit) {
    LevelCard {
        Text(
            "Today’s plan",
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Column {
            steps.forEachIndexed { index, step ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = Spacing.s12)
                        .clickable { go(step.go) }
                        .padding(vertical = Spacing.s3),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s1),
                    ) {
                        Text(step.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            step.detail,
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
    }
}
