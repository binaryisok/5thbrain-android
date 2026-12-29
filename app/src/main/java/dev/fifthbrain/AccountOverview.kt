package dev.fifthbrain

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fifthbrain.theme.Shape
import dev.fifthbrain.theme.Spacing

// Signed-in Account laid out after the Stitch reference (J8-02, `12-account.png`): a profile
// card, then labelled Sign-in, Data and Session sections, then a danger card for deletion.
// The API has no name, phone or linked Google account, so those rows are not shown.

/** A level 1 card: surface, 1 dp border and the md shape. Rows supply their own padding. */
@Composable
internal fun AccountCard(
    border: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, border),
    ) {
        Column(content = content)
    }
}

/** Card content with the 16 dp card padding, for cards that are not split into rows. */
@Composable
internal fun AccountCardBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.s4),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
        content = content,
    )
}

/** The page title, profile card and Sign-in section. */
@Composable
internal fun AccountIdentity(email: String, origin: String) {
    Text(
        "Account",
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    AccountCard {
        Row(
            Modifier.padding(Spacing.s4),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                Modifier.size(Spacing.s12).clearAndSetSemantics {},
                shape = Shape.full,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        initial(email),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    email,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Signed in until you close the app",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    AccountSection("Sign-in") {
        InfoRow("Sign-in method", "Email and password")
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        InfoRow("Server URL", origin)
    }
}

/** Data and Session sections and the danger card that starts deletion. */
@Composable
internal fun AccountActions(
    enabled: Boolean,
    export: () -> Unit,
    signOut: () -> Unit,
    delete: () -> Unit,
) {
    AccountSection("Data") {
        ActionRow(
            "Export my data",
            "Your account data as a JSON file. Save it somewhere private.",
            enabled,
            export,
            R.drawable.download,
        )
    }
    AccountSection("Session") {
        ActionRow(
            "Sign out",
            "Removes all saved study data on this device, including local cards.",
            enabled,
            signOut,
        )
    }
    AccountCard(border = MaterialTheme.colorScheme.error) {
        AccountCardBody {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
                Text(
                    "Delete account",
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    "Signs you out everywhere and removes your account after a $GRACE_DAYS-day grace period. Export your data first. You will confirm with your password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val error = MaterialTheme.colorScheme.error
            OutlinedButton(
                delete,
                Modifier.heightIn(min = Spacing.s12),
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, if (enabled) error else error.copy(alpha = 0.38f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = error),
            ) {
                Text("Delete account")
            }
        }
    }
}

/** First letter of the email for the avatar, or "?" when there is none. */
internal fun initial(email: String): String =
    email.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

/** A small section label above its card. */
@Composable
private fun AccountSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
        Text(
            title,
            Modifier.padding(horizontal = Spacing.s1).semantics { heading() },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AccountCard(content = content)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.s4),
        verticalArrangement = Arrangement.spacedBy(Spacing.s0_5),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A full-width tappable row with a title, optional detail line and optional trailing icon. */
@Composable
private fun ActionRow(
    title: String,
    detail: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: Int? = null,
) {
    val alpha = if (enabled) 1f else 0.38f
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Spacing.s12)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(Spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s4),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s1)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            if (detail != null)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
        }
        if (icon != null)
            Icon(
                painterResource(icon),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            )
    }
}
