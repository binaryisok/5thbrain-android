package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.*
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.UUID

internal const val COMPOSER_PLACEHOLDER = "Ask anything"

internal class Starter(val subject: String, val dark: Color, val light: Color, val prompt: String)

internal val starters =
    listOf(
        Starter(
            "Physics",
            DarkColors.subjectPhysics,
            LightColors.subjectPhysics,
            "Explain projectile motion with an example",
        ),
        Starter(
            "Chemistry",
            DarkColors.subjectChemistry,
            LightColors.subjectChemistry,
            "Why is benzene so stable?",
        ),
        Starter(
            "Maths",
            DarkColors.subjectMaths,
            LightColors.subjectMaths,
            "How do I integrate x·eˣ by parts?",
        ),
    )

internal val followUps = listOf("Explain step by step", "Try a harder one")

/** What the student reads after a failed turn, and whether the same turn can be sent again. */
internal class TurnProblem(val message: String, val retry: Boolean, val reference: String = "")

/** Maps tutor socket error codes (network/tutor/server.json) to student-facing text. */
internal fun TutorError.problem(): TurnProblem {
    val (text, retry) =
        when (code) {
            "QUOTA" -> "You’ve reached the tutor limit for now. Try again later." to false
            "BUSY" -> "The tutor is busy. Try again in a moment." to true
            "BAD_REQUEST" ->
                "The tutor couldn’t read that question. Edit it and send again." to false
            "CONFLICT" -> "The tutor is still on another question here. Try again." to true
            else -> "The tutor ran into a problem. Try again." to true
        }
    return TurnProblem(text, retry, request_id)
}

internal val failedTurn = TurnProblem("The tutor stopped before finishing this answer.", true)

internal const val OFFLINE_WAITING =
    "You’re offline. Your question will be sent when you reconnect."

/** True when the socket failed because the device has no route to the server. */
internal fun isOffline(e: Throwable): Boolean =
    generateSequence(e) { it.cause }
        .take(8)
        .any {
            it is UnknownHostException || it is ConnectException || it is NoRouteToHostException
        }

internal fun connectionProblem(e: Throwable, waiting: Boolean): String {
    val offline = isOffline(e)
    return when {
        offline && waiting -> OFFLINE_WAITING
        offline -> "You’re offline. Check your connection, then tap Reconnect."
        else -> "Connection lost. Reconnect or sign in again."
    }
}

/** The same question under a new id, so the server treats it as a new turn. */
internal fun Question.again(): Question =
    when (this) {
        is TextTurn -> TextTurn(text, UUID.randomUUID().toString())
        is VoiceTurn -> VoiceTurn(audio, UUID.randomUUID().toString())
    }

@Composable
internal fun TutorProblem(message: String, reference: String, onRetry: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
        Text(message, color = colors.error, style = StudyType.bodySm)
        if (reference.isNotBlank())
            Text("Reference $reference", color = colors.onSurfaceVariant, style = StudyType.caption)
        if (onRetry != null)
            OutlinedButton(
                onRetry,
                Modifier.padding(top = Spacing.s1).heightIn(min = Spacing.s12),
                shape = Shape.md,
            ) {
                Text("Try again")
            }
    }
}

/** Starter prompts for an empty conversation, one per subject (J2-01). */
@Composable
internal fun TutorStarters(dark: Boolean, enabled: Boolean, ask: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
        Text("Start with a question", style = StudyType.title)
        Text(
            "Pick one or type your own below.",
            style = StudyType.bodySm,
            color = colors.onSurfaceVariant,
        )
        starters.forEach { starter ->
            Surface(
                { ask(starter.prompt) },
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                enabled = enabled,
                shape = Shape.md,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column(
                    Modifier.padding(horizontal = Spacing.s4, vertical = Spacing.s3),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s1),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.s2),
                    ) {
                        Box(
                            Modifier.size(8.dp)
                                .background(if (dark) starter.dark else starter.light, CircleShape)
                        )
                        Text(
                            starter.subject,
                            style = StudyType.labelSm,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Text(starter.prompt, style = StudyType.body)
                }
            }
        }
    }
}

/** Follow-up suggestion chips above the composer once an answer is complete (J2-02). */
@Composable
internal fun TutorFollowUps(enabled: Boolean, ask: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s2)) {
        followUps.forEach { text ->
            SuggestionChip(
                { ask(text) },
                { Text(text, style = StudyType.label) },
                enabled = enabled,
                shape = Shape.full,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            )
        }
    }
}

/** A borderless field for the composer: no indicator line and a placeholder, not a label. */
@Composable
internal fun ComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    readOnly: Boolean,
    placeholderColor: Color,
    modifier: Modifier = Modifier,
) {
    val clear = Color.Transparent
    TextField(
        value,
        onValueChange,
        modifier,
        readOnly = readOnly,
        placeholder = { Text(COMPOSER_PLACEHOLDER, color = placeholderColor) },
        maxLines = 4,
        shape = Shape.xl,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = clear,
                unfocusedContainerColor = clear,
                disabledContainerColor = clear,
                errorContainerColor = clear,
                focusedIndicatorColor = clear,
                unfocusedIndicatorColor = clear,
                disabledIndicatorColor = clear,
                errorIndicatorColor = clear,
            ),
    )
}

/** The student's question: a right-aligned primary-container bubble, at most 80% wide. */
@Composable
internal fun ColumnScope.QuestionBubble(text: String) {
    Surface(
        Modifier.align(Alignment.End).fillMaxWidth(0.8f).wrapContentWidth(Alignment.End),
        shape = Shape.lg,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(text, Modifier.padding(Spacing.s3))
    }
}

/**
 * A tutor answer: a full-width surface card in the reading style, outlined in dark and lifted by a
 * shadow in light. Numbered steps and display math get their own rows (see [answerBlocks]).
 * [textModifier] tags the text, or the merged block column when there is more than one block.
 */
@Composable
internal fun AnswerCard(text: String, textModifier: Modifier = Modifier) {
    val dark = LocalStudyDark.current
    val blocks = answerBlocks(text)
    Surface(
        Modifier.fillMaxWidth(),
        shape = Shape.md,
        color = MaterialTheme.colorScheme.surface,
        border = if (dark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        shadowElevation = if (dark) 0.dp else 1.dp,
    ) {
        val single = blocks.singleOrNull() as? AnswerBlock.Paragraph
        if (single != null || blocks.isEmpty())
            Text(
                single?.text ?: text,
                Modifier.padding(Spacing.s4).then(textModifier),
                style = StudyType.reading,
            )
        else
            Column(
                Modifier.padding(Spacing.s4)
                    .semantics(mergeDescendants = true) {}
                    .then(textModifier),
                verticalArrangement = Arrangement.spacedBy(Spacing.s3),
            ) {
                blocks.forEach { AnswerBlockRow(it, dark) }
            }
    }
}

/** One answer block: a paragraph, a step with its number in text-3, or a math block. */
@Composable
private fun AnswerBlockRow(block: AnswerBlock, dark: Boolean) {
    when (block) {
        is AnswerBlock.Paragraph -> Text(block.text, style = StudyType.reading)
        is AnswerBlock.Step ->
            Row(
                Modifier.testTag("answer-step"),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
            ) {
                Text(
                    "${block.number}",
                    Modifier.widthIn(min = Spacing.s5).testTag("answer-step-number"),
                    style = StudyType.reading.copy(fontFeatureSettings = "tnum"),
                    color = if (dark) DarkColors.text3 else LightColors.text3,
                )
                Text(block.text, Modifier.weight(1f), style = StudyType.reading)
            }
        is AnswerBlock.Math ->
            Surface(
                Modifier.fillMaxWidth().testTag("answer-math"),
                shape = Shape.sm,
                color = if (dark) DarkColors.mathBlockBg else LightColors.mathBlockBg,
                contentColor = if (dark) DarkColors.mathInk else LightColors.mathInk,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    block.text,
                    Modifier.padding(horizontal = Spacing.s4, vertical = Spacing.s3),
                    style = StudyType.reading,
                    textAlign = TextAlign.Center,
                )
            }
    }
}

/**
 * The action row under a finished answer (J2-02). Make flashcard saves the question and answer to
 * the device deck; the other reference actions need tutor frames the v1 socket does not have.
 */
@Composable
internal fun AnswerActions(saved: Boolean, enabled: Boolean, makeFlashcard: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s2)) {
        AssistChip(
            makeFlashcard,
            { Text(if (saved) "Flashcard saved" else "Make flashcard", style = StudyType.label) },
            Modifier.heightIn(min = Spacing.s12),
            enabled = enabled && !saved,
            leadingIcon = { Icon(painterResource(R.drawable.style), null, Modifier.size(18.dp)) },
            shape = Shape.full,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        )
    }
}
