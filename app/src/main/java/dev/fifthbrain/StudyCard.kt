package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.fifthbrain.theme.Spacing

/** A static card. Pass [border] to outline it, for example in the error colour. */
@Composable
internal fun StudyCard(border: BorderStroke? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = border,
    ) {
        StudyCardBody(content)
    }
}

/** A tappable card for list rows, such as a previous topic. */
@Composable
internal fun StudyCard(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        onClick,
        Modifier.fillMaxWidth(),
        enabled = enabled,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        StudyCardBody(content)
    }
}

/** Empty list state: one muted line on a card. */
@Composable
internal fun EmptyCard(text: String) {
    StudyCard {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StudyCardBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(Spacing.s4),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        content = content,
    )
}
