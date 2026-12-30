package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/** 2026-01-05 09:30 UTC. Every clock and saved timestamp in the scenes derives from it. */
internal const val SHOT_NOW = 1_767_605_400_000L

/**
 * Fixed data for screenshot scenes: an in-memory database with cards, worksheets, submissions and
 * saved chats, a signed-in account whose HTTP calls never complete, and a UTC clock.
 */
internal class ShotScene(val ui: ComposeContentTestRule, val dark: Boolean) : AutoCloseable {
    private val zone = TimeZone.getDefault()
    private val release = CompletableDeferred<Unit>()
    val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    val http =
        HttpClient(
            MockEngine {
                release.await()
                error("Offline")
            }
        )
    val account =
        StudyAccount(
            Session(
                Backend(http, ORIGIN),
                LoginResponse(
                    "00000000-0000-4000-8000-000000000001",
                    "00000000-0000-4000-8000-000000000002",
                ),
            ),
            "$ORIGIN|student",
            db.worksheets(),
            "student@example.org",
        )
    val privacy by lazy { Privacy(ApplicationProvider.getApplicationContext(), db) }
    val clock = { SHOT_NOW }
    private lateinit var view: View

    init {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    override fun close() {
        release.complete(Unit)
        http.close()
        db.close()
        TimeZone.setDefault(zone)
    }

    /** Signed-out Account shows the build's server URL; the goldens use the default origin. */
    fun assumeDefaultOrigin() =
        assumeTrue(
            "Goldens expect the default API_BASE_URL",
            BuildConfig.API_BASE_URL == "http://10.0.2.2:8080",
        )

    fun seedCards() = runBlocking {
        db.cards().add(Card("State Newton's second law", "F = ma"))
        db.cards().add(Card("Unit of work", "joule (N·m)"))
        db.cards()
            .add(
                Card("Ideal gas equation", "pV = nRT", dueAt = SHOT_NOW + TimeUnit.DAYS.toMillis(3))
            )
        Unit
    }

    val worksheets =
        listOf(
            Worksheet(account.owner, "w1", "Laws of motion", 10, "job-1", "succeeded", day(1)),
            Worksheet(account.owner, "w2", "Thermodynamics", 15, "job-2", "failed", day(2)),
            Worksheet(account.owner, "w3", "Organic chemistry", 20, null, null, day(3)),
        )

    fun seedWorksheets() = runBlocking { worksheets.forEach { db.worksheets().save(it) } }

    fun seedGrades() = runBlocking {
        val owner = account.owner
        db.worksheets()
            .saveGrade(
                Evaluation(
                    owner,
                    "g1",
                    "A ball is thrown up at 20 m/s. Max height: v² = u² − 2gh, so h = 20 m.",
                    day(1),
                    "job-g1",
                    "succeeded",
                    "Correct method and answer. State g = 10 m/s² before substituting.",
                )
            )
        db.worksheets()
            .saveGrade(
                Evaluation(owner, "g2", "Find the pH of 0.01 M HCl.", day(2), "job-g2", "failed")
            )
        db.worksheets().saveGrade(Evaluation(owner, "g3", "Integrate x·eˣ by parts.", day(3)))
    }

    fun seedSessions() = runBlocking {
        db.sessions()
            .save(
                SavedSession(
                    "s1",
                    encodeThread(
                        listOf(
                            SavedTurn(
                                "What is Newton's second law?",
                                "Force equals mass times acceleration, F = ma. Doubling the " +
                                    "force doubles the acceleration.",
                            )
                        )
                    ),
                    day(1),
                )
            )
        db.sessions()
            .save(SavedSession("s2", "\nYou · Define entropy\nA measure of disorder.", day(2)))
    }

    /** Renders [content] in the theme under test, in the app shell when [page] is set. */
    fun show(page: Page?, content: @Composable () -> Unit) {
        ui.setContent {
            view = LocalView.current
            StudyTheme(dark) {
                if (page == null) content() else StudyShell(page, true, {}, {}) { content() }
            }
        }
        ui.waitForIdle()
    }

    /** Opens Account from the button in Today's header. */
    fun openAccount() {
        ui.waitUntil(5000) {
            ui.onAllNodesWithContentDescription("Account").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithContentDescription("Account").performClick()
        ui.waitForIdle()
    }

    fun await(text: String, substring: Boolean = false) =
        ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty()
        }

    /** Clicks the control labelled [text], scrolling to it first when [scroll] is set. */
    fun click(text: String, substring: Boolean = false, scroll: Boolean = false) {
        await(text, substring)
        val node = ui.onNode(hasText(text, substring) and hasClickAction())
        if (scroll) node.performScrollTo()
        node.performClick()
        ui.waitForIdle()
    }

    /** Text nodes whose content depends on the wall clock; [capture] paints them grey. */
    private val masks = mutableListOf<String>()

    /** Masks the text node containing [text], for content the app derives from `Instant.now()`. */
    fun mask(text: String) {
        masks += text
    }

    fun capture(): Pixels {
        val boxes =
            masks.map {
                ui.onNodeWithText(it, substring = true, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .boundsInRoot
            }
        return ui.runOnIdle {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            Pixels.of(bitmap).also { pixels ->
                for (box in boxes) {
                    for (y in
                        box.top.toInt().coerceAtLeast(0) until
                            box.bottom.toInt().coerceAtMost(pixels.height)) {
                        for (x in
                            box.left.toInt().coerceAtLeast(0) until
                                box.right.toInt().coerceAtMost(pixels.width)) {
                            pixels[x, y] = MASK
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val ORIGIN = "https://example.org"
        const val MASK = 0xFF808080.toInt()

        private fun day(n: Int) = SHOT_NOW - TimeUnit.DAYS.toMillis(n.toLong())
    }
}

/** A tutor that answers every question with [events]. */
private fun replying(vararg events: (String) -> Reply) = TutorConnection { questions, emit ->
    for (turn in questions) events.forEach { emit(it(turn.client_message_id)) }
    awaitCancellation()
}

/**
 * Every screen the app can show, each in a fixed state. The suite renders each one in the dark and
 * the light scheme. Signed-out screens render the real app root; signed-in screens render in the
 * app shell because the root cannot be signed in without a network.
 */
internal enum class Screen(val setup: ShotScene.() -> Unit) {
    TodaySignedOut({
        show(null) { Study(db, clock = clock) }
        await("Today’s plan")
    }),
    Today({
        val deck = listOf(Card("Newton's second law", "F = ma"), Card("Unit of power", "watt"))
        show(Page.Today) { Today(deck, worksheets, true, clock, {}, {}) }
        await("Today’s plan")
    }),
    LibraryEmpty({
        show(null) { Study(db) }
        click("Review")
    }),
    LearnSignedOut({
        show(null) { Study(db) }
        click("Learn")
    }),
    WorksheetsSignedOut({
        show(null) { Study(db) }
        click("Practice")
    }),
    TutorSignedOut({
        show(null) { Study(db) }
        click("Tutor")
    }),
    AccountSignedOut({
        assumeDefaultOrigin()
        show(null) { Study(db) }
        openAccount()
        await("Server URL")
    }),
    AccountRegister({
        assumeDefaultOrigin()
        show(null) { Study(db) }
        openAccount()
        click("Create account", scroll = true)
        await("Register")
    }),
    Library({
        seedCards()
        seedWorksheets()
        show(Page.Library) { Library(db.cards(), account, {}, db.sessions(), clock) }
        await("Start review")
    }),
    ReviewPrompt({
        seedCards()
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Start review")
        await("Reveal answer")
    }),
    ReviewAnswer({
        seedCards()
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Start review")
        click("Reveal answer")
    }),
    ReviewDone({
        seedCards()
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Start review")
        repeat(2) {
            click("Reveal answer")
            click("Good")
        }
        await("All caught up")
    }),
    SavedSessionsEmpty({
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Saved sessions")
        await("Save a completed tutor chat to read it offline.")
    }),
    SavedSessions({
        seedSessions()
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Saved sessions")
        await("Define entropy", substring = true)
    }),
    SavedTranscript({
        seedSessions()
        show(Page.Library) { Library(db.cards(), null, {}, db.sessions(), clock) }
        click("Saved sessions")
        click("What is Newton's second law?")
        await("All sessions")
    }),
    Learn({ show(Page.Learn) { Learn(worksheets, "", {}, {}) {} } }),
    Worksheets({
        show(Page.Assessment) {
            AssessmentHub(AssessmentView.Worksheets, {}) { Assessment(account, worksheets, "") {} }
        }
    }),
    WorksheetsEmpty({
        show(Page.Assessment) {
            AssessmentHub(AssessmentView.Worksheets, {}) { Assessment(account, emptyList(), "") {} }
        }
    }),
    Grading({
        seedGrades()
        show(Page.Assessment) { AssessmentHub(AssessmentView.Grading, {}) { Grading(account) } }
        // The bottom bar leaves the third submission and its retry button below the fold.
        await("Correct method and answer", substring = true)
    }),
    TutorStart({
        show(Page.Tutor) { Tutor(replying(), sessions = db.sessions()) }
        await("Start with a question")
    }),
    TutorAnswer({
        val reply =
            "Force equals mass times acceleration, F = ma. Doubling the net force doubles " +
                "the acceleration of the same mass."
        show(Page.Tutor) {
            Tutor(
                replying({ Delta(1, it, reply) }, { Done(2, it) }),
                "What is Newton's second law?",
                db.sessions(),
            )
        }
        click("Send")
        await(reply)
    }),
    TutorSteps({
        val reply =
            "Use the kinetic energy formula.\n\nStep 1: Write $\\frac{1}{2}mv^2$.\n" +
                "Step 2: Put in m = 2 kg and v = 3 m/s.\n\n$$\\frac{1}{2} \\times 2 \\times 3^2 = 9$$"
        show(Page.Tutor) {
            Tutor(
                replying({ Delta(1, it, reply) }, { Done(2, it) }),
                "Kinetic energy of 2 kg at 3 m/s?",
                db.sessions(),
                cards = db.cards(),
            )
        }
        click("Send")
        await("Make flashcard")
    }),
    TutorFailed({
        show(Page.Tutor) {
            Tutor(replying({ Failed(1, it) }), "What is Newton's second law?", db.sessions())
        }
        click("Send")
        await("Try again")
    }),
    Account({
        show(Page.Account) { AccountPanel(http, db, account, privacy, false, {}) {} }
        await("Delete account")
    }),
    AccountDelete({
        show(Page.Account) { AccountPanel(http, db, account, privacy, false, {}) {} }
        click("Delete account", scroll = true)
        await("Confirm deletion")
        // The estimated deadline is now + 30 days from Instant.now(), which tests cannot fix.
        mask("the estimated deadline is")
    }),
}
