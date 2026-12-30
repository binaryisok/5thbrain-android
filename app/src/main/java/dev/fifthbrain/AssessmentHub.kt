package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.fifthbrain.theme.Spacing

/** The views under the Assessment tab, in tab order. */
enum class AssessmentView(val label: String) {
    Worksheets("Worksheets"),
    Grading("Answer grading"),
}

/**
 * The Assessment screen after the tests hub reference (audit A-05, A-06): one "Assessment" title,
 * then a secondary tab row whose primary underline marks the open view. The caller owns [view] so
 * the choice survives leaving the Assessment tab.
 */
@Composable
internal fun AssessmentHub(
    view: AssessmentView,
    select: (AssessmentView) -> Unit,
    content: @Composable (AssessmentView) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            "Assessment",
            Modifier.padding(start = Spacing.s5, end = Spacing.s5, top = Spacing.s5).semantics {
                heading()
            },
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
        )
        // A secondary tab row: the underline spans the selected tab, as Material 3 draws secondary
        // tabs, on the page background rather than a raised bar.
        TabRow(
            selectedTabIndex = view.ordinal,
            containerColor = colors.background,
            contentColor = colors.primary,
            indicator = { tabs ->
                with(TabRowDefaults) {
                    SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabs[view.ordinal]),
                        color = colors.primary,
                    )
                }
            },
            divider = { HorizontalDivider(color = colors.outlineVariant) },
        ) {
            AssessmentView.entries.forEach { tab ->
                Tab(
                    selected = tab == view,
                    onClick = { select(tab) },
                    selectedContentColor = colors.primary,
                    unselectedContentColor = colors.onSurfaceVariant,
                ) {
                    Box(Modifier.heightIn(min = Spacing.s12), contentAlignment = Alignment.Center) {
                        Text(tab.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        content(view)
    }
}

/** The signed-out state of a screen: one line saying why, and a full-width 48 dp Sign in. */
@Composable
internal fun SignInPrompt(reason: String, signIn: () -> Unit) {
    Column(Modifier.padding(Spacing.s5)) {
        StudyCard {
            Text(reason, style = MaterialTheme.typography.bodyLarge)
            Button(
                signIn,
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Sign in")
            }
        }
    }
}
