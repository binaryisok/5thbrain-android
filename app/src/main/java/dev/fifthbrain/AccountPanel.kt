package dev.fifthbrain

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.fifthbrain.theme.Spacing
import io.ktor.client.HttpClient
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal fun validServer(origin: String) =
    origin == BuildConfig.API_BASE_URL ||
        runCatching {
                val u = URI(origin)
                u.scheme == "https" &&
                    u.host != null &&
                    u.rawAuthority == u.authority &&
                    u.userInfo == null &&
                    u.path.isEmpty() &&
                    u.fragment == null &&
                    u.query == null
            }
            .getOrDefault(false)

private fun Instant.display() =
    atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss z"))

@Composable
internal fun AccountPanel(
    http: HttpClient,
    db: StudyDatabase,
    current: StudyAccount?,
    privacy: Privacy,
    busy: Boolean,
    setBusy: (Boolean) -> Unit,
    change: (StudyAccount?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pending = privacy.pending
    var server by remember { mutableStateOf(pending?.origin ?: BuildConfig.API_BASE_URL) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var registering by remember { mutableStateOf(false) }
    var adult by remember { mutableStateOf(false) }
    var confirming by remember(current) { mutableStateOf(false) }
    val origin = current?.owner?.substringBefore('|') ?: server.trim().trimEnd('/')
    val api = remember(origin) { Backend(http, origin) }
    val blocked =
        pending?.takeIf {
            it.origin == origin &&
                current == null &&
                !registering &&
                (email.isBlank() || privacy.matches(email))
        }
    val ready = !busy && validServer(origin) && email.isNotBlank() && password.isNotEmpty()

    fun request(block: suspend () -> Unit) {
        setBusy(true)
        message = ""
        scope.launch {
            try {
                attempt({ message = it }, block)
            } finally {
                password = ""
                setBusy(false)
            }
        }
    }
    val context = LocalContext.current
    val export =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri != null)
                request {
                    val data =
                        if (current != null)
                            Json.encodeToString(current.session.call { export(it) })
                        else
                            Json.encodeToString(
                                api.exportPending(ExportPendingRequest(email.trim(), password))
                            )
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri))
                            .bufferedWriter()
                            .use { it.write(data) }
                    }
                    message = "Export saved."
                }
        }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(Spacing.s5),
        verticalArrangement = Arrangement.spacedBy(Spacing.s3),
    ) {
        Text("Study account", style = MaterialTheme.typography.headlineMedium)
        if (blocked != null) {
            Text(
                "Account scheduled for deletion. Sign-in is blocked during the $GRACE_DAYS-day grace period."
            )
            Text(
                when {
                    blocked.closed -> "The restore window has closed."
                    blocked.deadline != null -> "Restore before ${blocked.deadline.display()}."
                    else ->
                        "Enter your credentials and check the deadline to see the exact restore date."
                }
            )
        }
        if (current == null) {
            Text(
                if (origin.startsWith("http://"))
                    "Local emulator connection is unencrypted. Use test accounts only."
                else "Use your trusted HTTPS server. Sign-in lasts until this activity closes."
            )
            OutlinedTextField(
                server,
                {
                    server = it
                    password = ""
                    adult = false
                },
                enabled = !busy,
                singleLine = true,
                label = { Text("Server URL") },
            )
            OutlinedTextField(
                email,
                {
                    email = it
                    adult = false
                },
                enabled = !busy,
                singleLine = true,
                label = { Text("Email") },
            )
        } else {
            StudyCard {
                Text(
                    "Signed in as",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(current.email, style = MaterialTheme.typography.titleMedium)
                HorizontalDivider()
                Text(
                    "Server URL",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(origin, style = MaterialTheme.typography.bodyLarge)
            }
            if (!confirming) {
                StudyCard {
                    Text("Save your data", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Save a copy of your account data as a JSON file somewhere private.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { export.launch("account.json") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Export data")
                    }
                }
                StudyCard {
                    Text(
                        "Signing out or deleting your account removes all saved study data on this device, including local cards.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.s12),
                        shape = MaterialTheme.shapes.medium,
                        enabled = !busy,
                        onClick = {
                            request {
                                withContext(NonCancellable) {
                                    db.signOut()
                                    change(null)
                                    attempt({
                                        message = "Signed out locally. Server logout failed."
                                    }) {
                                        current.session.call { logout(it) }
                                    }
                                }
                            }
                        },
                    ) {
                        Text("Sign out")
                    }
                    TextButton(
                        enabled = !busy,
                        onClick = { confirming = true },
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                    ) {
                        Text("Delete account")
                    }
                }
            } else {
                Text(
                    "Deletion signs you out everywhere. You have $GRACE_DAYS days to restore your account before permanent deletion. If requested now, the estimated deadline is ${Instant.now().plus(GRACE_DAYS,ChronoUnit.DAYS).display()}."
                )
                Text("Enter your password to retrieve the exact deadline after deletion.")
            }
        }
        if (current == null || confirming) {
            OutlinedTextField(
                password,
                { password = it },
                enabled = !busy,
                singleLine = true,
                label = { Text("Password") },
                visualTransformation = PasswordVisualTransformation(),
            )
        }
        if (current != null && confirming) {
            Button(
                enabled = !busy && password.isNotEmpty(),
                onClick = {
                    request {
                        server = origin
                        email = current.email
                        privacy.delete(current, api, password) { change(null) }
                    }
                },
            ) {
                Text("Confirm deletion")
            }
            TextButton(
                enabled = !busy,
                onClick = {
                    confirming = false
                    password = ""
                },
            ) {
                Text("Cancel")
            }
        }
        if (busy) LinearProgressIndicator()
        if (message.isNotEmpty()) Text(message)
        if (current == null && !registering) {
            if (
                blocked != null &&
                    !blocked.closed &&
                    blocked.deadline?.isAfter(Instant.now()) != false
            ) {
                Button(
                    enabled = ready,
                    onClick = {
                        request {
                            privacy.restore(api, email.trim(), password)
                            message = "Account restored. Sign in again."
                        }
                    },
                ) {
                    Text("Restore")
                }
            }
            Button(
                enabled = ready,
                onClick = {
                    request {
                        val login =
                            privacy.login(api, origin, email.trim(), password) ?: return@request
                        val session = Session(api, login)
                        val me = session.call { me(it) }
                        change(StudyAccount(session, "$origin|${me.id}", db.worksheets(), me.email))
                    }
                },
            ) {
                Text(if (blocked == null) "Sign in" else "Check deadline or sign in")
            }
            TextButton(
                enabled = !busy,
                onClick = {
                    registering = true
                    adult = false
                    message = ""
                },
            ) {
                Text("Create account")
            }
        }
        if (blocked != null) {
            Text(
                "Your data is available for export until permanent deletion. Save the file somewhere private."
            )
            OutlinedButton(enabled = ready, onClick = { export.launch("account.json") }) {
                Text("Export data")
            }
        }
        Text("Privacy and retention", style = MaterialTheme.typography.titleLarge)
        Text(
            "We store your questions, uploaded scripts, voice audio and generated documents to run the service. You can delete them at any time."
        )
        Text(
            "We delete derived files and data $RETENTION_DAYS days after creation. This includes scripts, scans, extracted text, voice transcripts, generated audio and PDFs, uploaded documents, their search data and chat attachments. Chat messages stay until you delete the conversation or account."
        )
        if (registering) {
            Row {
                Checkbox(adult, { adult = it }, enabled = !busy)
                Text("I confirm I am 18 or older.", Modifier.padding(top = Spacing.s3))
            }
            Button(
                enabled = ready && adult,
                onClick = {
                    request {
                        registerAdult(api, email.trim(), password, adult)
                        registering = false
                        adult = false
                        message = "Registration submitted. Sign in to continue."
                    }
                },
            ) {
                Text("Register")
            }
            TextButton(
                enabled = !busy,
                onClick = {
                    registering = false
                    adult = false
                    password = ""
                },
            ) {
                Text("Back to sign in")
            }
        }
    }
}
