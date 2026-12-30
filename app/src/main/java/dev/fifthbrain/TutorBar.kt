package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.*

// The Tutor app bar after `02-tutor-chat.png` (audit A-11): the title, a chip naming what the
// conversation is about, and an overflow menu, in one 56 dp row above the thread.

internal val TutorBarHeight = 56.dp

/** What the context chip says: the starter's subject, the first question, or "New chat". */
internal fun tutorContext(firstQuestion: String?): String {
    val question = firstQuestion?.trim().orEmpty()
    if (question.isEmpty()) return "New chat"
    return starters.firstOrNull { it.prompt == question }?.subject
        ?: question.lineSequence().first()
}

/**
 * The Tutor app bar. [newChat] clears the thread from the overflow menu; it is disabled while
 * [canReset] is false.
 */
@Composable
internal fun TutorBar(context: String, canReset: Boolean, newChat: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = TutorBarHeight).testTag("tutor-bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        Text(
            "Tutor",
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
        )
        Box(Modifier.weight(1f)) {
            Surface(
                // One node for TalkBack, so the question text is not found twice on screen.
                Modifier.testTag("tutor-context").clearAndSetSemantics {
                    contentDescription = "Chat topic: $context"
                },
                shape = Shape.full,
                color = colors.surfaceContainer,
                contentColor = colors.onSurfaceVariant,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Text(
                    context,
                    Modifier.padding(horizontal = Spacing.s3, vertical = Spacing.s1),
                    style = StudyType.labelSm,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (newChat != null)
            Box {
                IconButton({ menu = true }, Modifier.size(Spacing.s12)) {
                    Icon(
                        painterResource(R.drawable.more_vert),
                        "More options",
                        tint = colors.onSurfaceVariant,
                    )
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        { Text("New chat") },
                        {
                            menu = false
                            newChat()
                        },
                        enabled = canReset,
                    )
                }
            }
    }
}
