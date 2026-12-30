package dev.fifthbrain

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.Shape
import dev.fifthbrain.theme.Spacing

// The app shell after the Stitch shell reference (J0-01, audit A-01): content above a bottom bar
// of icon and label destinations with a filled pill on the selection, and a global mic FAB that
// opens the tutor and starts a voice question.

/** Counts the shown screens that keep their own action at the bottom edge, under the mic FAB. */
internal class ShellChrome {
    var covers by mutableIntStateOf(0)
}

internal val LocalShellChrome = staticCompositionLocalOf<ShellChrome?> { null }

/**
 * Hides the shell's mic FAB while the caller is shown, for screens whose pinned bottom action the
 * FAB would cover.
 */
@Composable
internal fun HideVoiceFab() {
    val chrome = LocalShellChrome.current ?: return
    DisposableEffect(chrome) {
        chrome.covers++
        onDispose { chrome.covers-- }
    }
}

/**
 * Shows [content] above the bottom bar. [voice] runs when the mic FAB is tapped; the FAB is left
 * out on the Tutor page, whose composer has its own mic, while [enabled] is false, and while a
 * screen calls [HideVoiceFab].
 */
@Composable
internal fun StudyShell(
    page: Page,
    enabled: Boolean,
    select: (Page) -> Unit,
    voice: () -> Unit,
    content: @Composable () -> Unit,
) {
    val chrome = remember { ShellChrome() }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalShellChrome provides chrome) { content() }
            if (enabled && page != Page.Tutor && chrome.covers == 0)
                VoiceFab(voice, Modifier.align(Alignment.BottomEnd).padding(Spacing.s4))
        }
        StudyNavBar(page, enabled, select)
    }
}

/** The global mic FAB: a 56 dp primary circle (radius `full`) with the mic icon. */
@Composable
internal fun VoiceFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick,
        modifier.size(FabSize).testTag("voice-fab"),
        shape = Shape.full,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(painterResource(R.drawable.mic), "Ask the tutor by voice")
    }
}

internal val FabSize = 56.dp

/**
 * The bottom bar on `surface-2`. Each destination fills an equal slot that is the touch target; the
 * selected one draws a `primary-container` pill (radius md) behind its icon and label. On a page
 * outside the bar, such as Account, no item is selected.
 */
@Composable
internal fun StudyNavBar(page: Page, enabled: Boolean, select: (Page) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer) {
        BoxWithConstraints {
            // Narrow phones and large fonts get a tighter pill so every label stays on one line.
            val slot = (maxWidth - Spacing.s2) / barPages.size / LocalDensity.current.fontScale
            val inset = if (slot < 72.dp) Spacing.s1 else Spacing.s3
            Row(
                Modifier.fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = Spacing.s1, vertical = Spacing.s2)
            ) {
                barPages.forEach { destination ->
                    val selected = destination == page
                    val tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                    Box(
                        Modifier.weight(1f)
                            .heightIn(min = NavItemHeight)
                            .clip(Shape.md)
                            .selectable(
                                selected = selected,
                                enabled = enabled,
                                role = Role.Tab,
                                onClick = { select(destination) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            Modifier.clip(Shape.md)
                                .background(
                                    if (selected) colors.primaryContainer else Color.Transparent
                                )
                                .padding(horizontal = inset, vertical = 6.dp)
                                .testTag("nav-pill-${destination.name}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(painterResource(destination.icon), null, tint = tint)
                            Text(
                                destination.label,
                                Modifier.padding(top = Spacing.s0_5),
                                color = tint,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal val NavItemHeight = 56.dp
