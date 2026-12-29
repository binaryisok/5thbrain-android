package dev.fifthbrain

import android.content.Context
import androidx.compose.runtime.*
import java.time.Instant
import kotlinx.coroutines.*

const val RETENTION_DAYS = 90
const val GRACE_DAYS = 30L
private const val scheduled = "Account scheduled for deletion. Restore before "

data class Pending(val origin: String, val deadline: Instant?, val closed: Boolean = false)

class Privacy(context: Context, private val db: StudyDatabase) {
    private val prefs = context.getSharedPreferences("deletion", Context.MODE_PRIVATE)
    var pending by
        mutableStateOf(
            prefs.getString("origin", null)?.let {
                Pending(
                    it,
                    prefs.getString("deadline", null)?.let(Instant::parse),
                    prefs.getBoolean("closed", false),
                )
            }
        )
        private set

    private fun accountKey(email: String) =
        android.util.Base64.encodeToString(
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(email.trim().lowercase().toByteArray()),
            android.util.Base64.NO_WRAP,
        )

    fun matches(email: String) = prefs.getString("account", null) == accountKey(email)

    private suspend fun save(value: Pending?, email: String? = null) {
        withContext(Dispatchers.IO) {
            check(
                prefs
                    .edit()
                    .clear()
                    .putString("origin", value?.origin)
                    .putString("account", email?.let(::accountKey))
                    .putString("deadline", value?.deadline?.toString())
                    .putBoolean("closed", value?.closed == true)
                    .commit()
            )
        }
        pending = value
    }

    suspend fun login(
        api: Backend,
        origin: String,
        email: String,
        password: String,
    ): LoginResponse? {
        try {
            val result = api.login(LoginRequest(email, password))
            if (pending?.origin == origin && matches(email)) save(null)
            return result
        } catch (e: ApiFailure) {
            val message = e.error.message
            if (e.status != 403 || e.error.code != ApiErrorCode.UNAUTHORIZED) throw e
            val state =
                when {
                    message.startsWith(scheduled) ->
                        Pending(origin, Instant.parse(message.removePrefix(scheduled)))
                    message == "Account scheduled for deletion. Restore window closed." ->
                        Pending(origin, null, true)
                    else -> throw e
                }
            withContext(NonCancellable) {
                val alreadyPending = pending?.origin == origin && matches(email)
                save(state, email)
                if (!alreadyPending) db.signOut()
            }
            return null
        }
    }

    suspend fun delete(
        account: StudyAccount,
        api: Backend,
        password: String,
        signedOut: () -> Unit = {},
    ) =
        withContext(NonCancellable) {
            val origin = account.owner.substringBefore('|')
            account.session.call { deleteAccount(it) }
            // DELETE returns 204. Persist the block even if the deadline lookup fails.
            try {
                save(Pending(origin, null), account.email)
            } finally {
                signedOut()
                db.signOut()
            }
            try {
                login(api, origin, account.email, password)?.let { api.logout(it.access_token) }
            } catch (_: Exception) {
                // A later sign-in attempt can retrieve the authoritative deadline.
            }
        }

    suspend fun restore(api: Backend, email: String, password: String) =
        withContext(NonCancellable) {
            check(pending?.closed == false && matches(email))
            api.restore(RestoreRequest(email, password))
            save(null)
        }
}

suspend fun registerAdult(api: Backend, email: String, password: String, adult: Boolean) {
    require(adult)
    check(
        api.register(RegisterRequest(email, password, adult, RegisterRequestClient_Surface.android))
            .accepted
    )
}
