package dev.fifthbrain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrivacyTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val db by lazy {
        Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
    }
    private val origin = "https://example.invalid"
    private val email = "student@example.invalid"
    private val password = UUID.randomUUID().toString()

    @After
    fun close() {
        db.close()
    }

    @Test
    fun requiresExplicitAttestation() = runBlocking {
        var sent = false
        HttpClient(
                MockEngine {
                    sent = true
                    error("Unexpected request")
                }
            )
            .use {
                val failure =
                    runCatching { registerAdult(Backend(it, origin), email, password, false) }
                        .exceptionOrNull()
                assertTrue(failure is IllegalArgumentException)
                assertFalse(sent)
            }
    }

    @Test
    fun sendsAndroidAttestation() = runBlocking {
        val engine = MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/v1/auth/register", request.url.encodedPath)
            assertEquals(
                """{"email":"$email","password":"$password","age_attested":true,"client_surface":"android"}""",
                request.body.toByteArray().decodeToString(),
            )
            respond("""{"accepted":true}""", HttpStatusCode.Created)
        }
        HttpClient(engine).use {
            registerAdult(Backend(it, origin), email, password, true)
            assertEquals(1, engine.requestHistory.size)
        }
    }

    @Test
    fun deletionSurvivesRestartAndRestoreRequiresSuccess() = runBlocking {
        val deadline = "2030-04-05T10:15:30.123Z"
        val token = UUID.randomUUID().toString()
        var reject = true
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/account" -> {
                    assertEquals(HttpMethod.Delete, request.method)
                    assertEquals("Bearer $token", request.headers[HttpHeaders.Authorization])
                    respond("", HttpStatusCode.NoContent)
                }
                "/v1/auth/login" ->
                    respond(
                        """{"code":"UNAUTHORIZED","message":"Account scheduled for deletion. Restore before $deadline","details":{},"request_id":"${UUID.randomUUID()}"}""",
                        HttpStatusCode.Forbidden,
                    )
                "/v1/account/restore" -> {
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals(
                        """{"email":"$email","password":"$password"}""",
                        request.body.toByteArray().decodeToString(),
                    )
                    if (reject)
                        respond(
                            """{"code":"CONFLICT","message":"Denied","details":{},"request_id":"${UUID.randomUUID()}"}""",
                            HttpStatusCode.Conflict,
                        )
                    else respond("", HttpStatusCode.NoContent)
                }
                else -> error("Unexpected request")
            }
        }
        HttpClient(engine).use {
            val api = Backend(it, origin)
            val session = Session(api, LoginResponse(token, UUID.randomUUID().toString()))
            val account = StudyAccount(session, "$origin|student", db.worksheets(), email)
            db.worksheets()
                .saveGrade(Evaluation(account.owner, "request", "script", 1, feedback = "grade"))
            val privacy = Privacy(context, db)
            privacy.delete(account, api, password)
            assertTrue(db.worksheets().grades(account.owner).first().isEmpty())
            assertEquals(Pending(origin, Instant.parse(deadline)), privacy.pending)
            val reopened = Privacy(context, db)
            assertEquals(privacy.pending, reopened.pending)
            assertTrue(runCatching { reopened.restore(api, email, password) }.isFailure)
            assertNotNull(reopened.pending)
            reject = false
            reopened.restore(api, email, password)
            assertNull(reopened.pending)
            assertNull(Privacy(context, db).pending)
        }
    }

    @Test
    fun signOutClearsAllTables() = runBlocking {
        db.cards().add(Card("prompt", "answer"))
        val cache = db.worksheets()
        cache.saveGrade(Evaluation("a", "request", "script", 1, feedback = "grade"))
        cache.save(Worksheet("a", "request", "topic", 1))
        cache.store(Snapshot("b", "page", "data", 1))
        db.signOut()
        assertTrue(db.cards().observe().first().isEmpty())
        assertTrue(cache.grades("a").first().isEmpty())
        assertTrue(cache.observe("a").first().isEmpty())
        assertNull(cache.snapshot("b", "page"))
    }
}
