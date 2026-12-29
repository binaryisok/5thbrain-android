// The legacy autofill tree API is experimental in Compose 1.7.
@file:OptIn(ExperimentalComposeUiApi::class)

package dev.fifthbrain

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import dev.fifthbrain.theme.Spacing

// Credential fields and the deletion notice for the signed-out Account (audit A-31, A-33).

/**
 * Registers a field with the platform autofill service, so a password manager can offer the saved
 * email or password. Compose 1.7 has no semantic autofill, so this uses the autofill tree.
 */
@Composable
private fun rememberAutofill(type: AutofillType, onFill: (String) -> Unit): Modifier {
    val fill by rememberUpdatedState(onFill)
    val node = remember(type) { AutofillNode(listOf(type), onFill = { fill(it) }) }
    val autofill = LocalAutofill.current
    val tree = LocalAutofillTree.current
    DisposableEffect(tree, node) {
        tree += node
        onDispose { tree.children.remove(node.id) }
    }
    return Modifier.onGloballyPositioned { node.boundingBox = it.boundsInWindow() }
        .onFocusChanged {
            if (autofill == null || node.boundingBox == null) return@onFocusChanged
            if (it.isFocused) autofill.requestAutofillForNode(node)
            else autofill.cancelAutofillForNode(node)
        }
}

/** Email with the email keyboard, no autocorrect, email autofill and Next to the password. */
@Composable
internal fun EmailField(value: String, onValueChange: (String) -> Unit, enabled: Boolean) {
    OutlinedTextField(
        value,
        onValueChange,
        Modifier.fillMaxWidth().then(rememberAutofill(AutofillType.EmailAddress, onValueChange)),
        enabled = enabled,
        singleLine = true,
        label = { Text("Email") },
        shape = MaterialTheme.shapes.medium,
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
    )
}

/**
 * Password with password autofill, a show and hide toggle and an IME Done action. [submit] runs the
 * form's primary action and returns false when it is not available yet, so Done then does nothing.
 * Clearing the field, as every request does, hides the password again.
 */
@Composable
internal fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    submit: () -> Boolean,
) {
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(value.isEmpty()) { if (value.isEmpty()) shown = false }
    OutlinedTextField(
        value,
        onValueChange,
        Modifier.fillMaxWidth().then(rememberAutofill(AutofillType.Password, onValueChange)),
        enabled = enabled,
        singleLine = true,
        label = { Text("Password") },
        shape = MaterialTheme.shapes.medium,
        visualTransformation =
            if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        keyboardActions =
            KeyboardActions(onDone = { if (submit()) defaultKeyboardAction(ImeAction.Done) }),
        trailingIcon = {
            IconButton({ shown = !shown }, enabled = enabled) {
                Icon(
                    painterResource(
                        if (shown) R.drawable.visibility_off else R.drawable.visibility
                    ),
                    if (shown) "Hide password" else "Show password",
                )
            }
        },
    )
}

/**
 * The notice for an account scheduled for deletion: a card outlined in the error colour with the
 * restore deadline and a full-width Export data button. Export needs the email and password, which
 * the fields under the card supply.
 */
@Composable
internal fun DeletionNotice(deadline: String, exportEnabled: Boolean, export: () -> Unit) {
    AccountCard(border = MaterialTheme.colorScheme.error) {
        AccountCardBody {
            Text(
                "Account scheduled for deletion",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                "Sign-in is blocked during the $GRACE_DAYS-day grace period.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                deadline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Your data is available for export until permanent deletion. Enter your email and password below, then save the file somewhere private.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                export,
                Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                enabled = exportEnabled,
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Export data")
            }
        }
    }
}
