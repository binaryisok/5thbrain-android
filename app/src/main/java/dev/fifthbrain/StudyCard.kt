package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.Spacing

/**
 * Page spacing from design-system.md "Spacing and layout" (audit A-17): the compact screen gutter,
 * the gap between cards in a list and the gap between sections. Medium and expanded widths (24 and
 * 32 dp gutters) wait for the adaptive navigation work.
 */
internal val PageGutter = Spacing.s4
internal val CardGap = Spacing.s3
internal val SectionGap = Spacing.s8

/**
 * A static card, drawn as the design-system Card (audit A-16): elevation 1, which in both schemes
 * is surface with a 1 dp border, and the md shape. Pass [border] to outline it in another colour,
 * for example the error colour.
 */
@Composable
internal fun StudyCard(
    border: BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = border,
    ) {
        StudyCardBody(content)
    }
}

/** A tappable card for list rows, such as a saved session, with the same level 1 style. */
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
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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

/**
 * A level 1 card from the Stitch references: surface, a 1 dp border and the md shape, with the 16
 * dp card padding.
 */
@Composable
internal fun LevelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        StudyCardBody(content)
    }
}

/** A tappable level 1 card. */
@Composable
internal fun LevelCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        onClick,
        modifier.fillMaxWidth(),
        enabled = enabled,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, border),
    ) {
        StudyCardBody(content)
    }
}

/** A page title with an optional muted line under it, marked as a heading. */
@Composable
internal fun PageTitle(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A section heading in title medium with an optional muted count at the end, like "Recent
 * bookmarks" in the Library reference. Its top padding plus the 12 dp list gap gives the 32 dp
 * [SectionGap] between sections.
 */
@Composable
internal fun SectionHeader(title: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = SectionGap - CardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (trailing != null)
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    }
}

/**
 * A loading placeholder in the shape of a level 1 list card (audit A-18): a short label bar over
 * [lines] text bars in surface-3. Pass [shape] to match a card with another radius. It does not
 * animate, so it needs no reduced-motion variant. TalkBack reads it once as a loading indicator.
 */
@Composable
internal fun SkeletonCard(
    modifier: Modifier = Modifier,
    lines: Int = 2,
    label: String = "Loading",
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.medium,
) {
    Surface(
        modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        StudyCardBody {
            SkeletonBar(0.4f, Spacing.s3)
            repeat(lines) { SkeletonBar(if (it == lines - 1) 0.7f else 1f, Spacing.s4) }
        }
    }
}

@Composable
private fun SkeletonBar(width: Float, height: Dp) {
    Box(
        Modifier.fillMaxWidth(width)
            .height(height)
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                MaterialTheme.shapes.extraSmall,
            )
    )
}
