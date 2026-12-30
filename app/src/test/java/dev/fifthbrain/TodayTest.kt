package dev.fifthbrain

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.fifthbrain.theme.StudyTheme
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Today as the first screen of the app, rendered through the app root (audit A-02). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h1200dp-mdpi", application = TestStudyApp::class)
class TodayTest {
    @get:Rule val ui = createComposeRule()
    private val db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StudyDatabase::class.java,
            )
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    private val http = HttpClient(MockEngine { error("Offline") })
    private val origin = "https://example.org"
    private val account =
        StudyAccount(
            Session(
                Backend(http, origin),
                LoginResponse(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
            ),
            "$origin|student",
            db.worksheets(),
            "student@example.org",
        )
    /** Tuesday 29 December 2026, 09:30 on the device clock. */
    private val morning =
        LocalDateTime.of(2026, 12, 29, 9, 30)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @After
    fun close() {
        http.close()
        db.close()
    }

    private fun render(signedIn: StudyAccount? = null, now: Long = morning) {
        ui.setContent { StudyTheme { Study(db, signedIn) { now } } }
        ui.waitForIdle()
    }

    private fun tab(label: String) = ui.onNode(hasText(label) and isSelectable())

    private fun waitFor(text: String) =
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun greetingFollowsTheDeviceHour() {
        assertEquals("Good morning", greeting(5))
        assertEquals("Good morning", greeting(11))
        assertEquals("Good afternoon", greeting(12))
        assertEquals("Good afternoon", greeting(16))
        assertEquals("Good evening", greeting(17))
        assertEquals("Good evening", greeting(0))
    }

    @Test
    fun planPutsDueCardsFirstAndOffersSignInWhenSignedOut() {
        val pending = Worksheet("o", "k", "Optics", 10, status = "running")
        val done = pending.copy(status = "succeeded")
        assertEquals(
            listOf("Review 2 due cards", "Sign in to practise"),
            todayPlan(2, null, false).map { it.title },
        )
        assertEquals(
            listOf("Check your Optics worksheet", "Ask the tutor one question"),
            todayPlan(0, pending, true).map { it.title },
        )
        assertEquals(
            listOf("Request a practice set", "Ask the tutor one question"),
            todayPlan(0, done, true).map { it.title },
        )
        assertEquals(PlanTarget.Practice, todayPlan(0, pending, true).first().go)
    }

    @Test
    fun appOpensOnTodayWithGreetingDateAndDueCards() {
        runBlocking {
            db.cards().add(Card("Force", "ma"))
            db.cards().add(Card("Power", "watt", dueAt = morning + TimeUnit.DAYS.toMillis(3)))
        }
        render()
        waitFor("1 card due · ~1 min")
        tab("Today").assertIsSelected()
        ui.onNode(isHeading() and hasText("Good morning")).assertIsDisplayed()
        ui.onNodeWithText("Tuesday, 29 December").assertIsDisplayed()
        ui.onNodeWithText("Review 1 due card").assertIsDisplayed()
        // The worksheet screen is no longer the first thing a student sees.
        ui.onNodeWithText("Create a practice set").assertDoesNotExist()
        // Start review opens the session in the Review tab.
        ui.onNode(hasText("Start review") and hasClickAction()).performClick()
        waitFor("Reveal answer")
        tab("Review").assertIsSelected()
        ui.onNodeWithText("Force").assertIsDisplayed()
    }

    /**
     * MainActivity renders `Study(db)` without a clock, so Today must read the device clock rather
     * than a fixed date such as the screenshot scenes' Monday, 5 January.
     */
    @Test
    fun appRootWithoutAnInjectedClockShowsTheDeviceDate() {
        fun deviceDate() =
            DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US)
                .format(
                    Instant.ofEpochMilli(System.currentTimeMillis()).atZone(ZoneId.systemDefault())
                )
        val before = deviceDate()
        ui.setContent { StudyTheme { Study(db) } }
        waitFor("Today’s plan")
        val shown =
            listOf(before, deviceDate()).distinct().filter {
                ui.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()
            }
        assertEquals("Today shows the device date ($before)", 1, shown.size)
        if (shown.single() != "Monday, 5 January")
            ui.onNodeWithText("Monday, 5 January").assertDoesNotExist()
    }

    @Test
    fun anInjectedClockFixesTheDateAndTheGreeting() {
        val evening = LocalDateTime.of(2027, 3, 1, 19, 0).atZone(ZoneId.systemDefault()).toInstant()
        render(now = evening.toEpochMilli())
        waitFor("Today’s plan")
        ui.onNodeWithText("Monday, 1 March").assertIsDisplayed()
        ui.onNode(isHeading() and hasText("Good evening")).assertIsDisplayed()
    }

    @Test
    fun emptyDeckSaysSoAndCaughtUpShowsTheNextDueTime() {
        render()
        waitFor("No flashcards yet")
        runBlocking { db.cards().add(Card("Power", "watt", dueAt = morning + 60_000)) }
        waitFor("All caught up")
        ui.onNodeWithText("Next card due in", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Start review").assertDoesNotExist()
    }

    @Test
    fun accountSitsBehindTheHeaderButtonAndSignInStepOpensIt() {
        render()
        tab("Account").assertDoesNotExist()
        ui.onNodeWithContentDescription("Account").assertHasClickAction().performClick()
        ui.waitForIdle()
        ui.onNode(hasText("Server URL") and hasSetTextAction()).assertIsDisplayed()
        for (page in barPages) tab(page.label).assertIsNotSelected()

        tab("Today").performClick()
        ui.onNode(hasText("Sign in to practise") and hasClickAction()).performClick()
        ui.waitForIdle()
        ui.onNode(hasText("Server URL") and hasSetTextAction()).assertIsDisplayed()
    }

    @Test
    fun signedInShowsTheLatestWorksheetAndThePlanOpensItsScreens() {
        runBlocking {
            db.worksheets().save(Worksheet(account.owner, "a", "Optics", 10, "j1", "succeeded", 1))
            db.worksheets().save(Worksheet(account.owner, "b", "Thermodynamics", 5, "j2", null, 2))
        }
        render(account)
        waitFor("Continue learning")
        ui.onNodeWithText("Thermodynamics").assertIsDisplayed()
        ui.onNodeWithText("5 questions · Unconfirmed").assertIsDisplayed()
        ui.onNodeWithText("Check your Thermodynamics worksheet").assertIsDisplayed()

        ui.onNode(hasText("Thermodynamics") and hasClickAction()).performClick()
        ui.waitForIdle()
        tab("Practice").assertIsSelected()
        ui.onNodeWithText("Create a practice set").assertIsDisplayed()

        tab("Today").performClick()
        ui.onNode(hasText("Ask the tutor one question") and hasClickAction()).performClick()
        ui.waitForIdle()
        tab("Tutor").assertIsSelected()
        ui.onNodeWithTag("tutor-composer").assertIsDisplayed()
    }

    @Test
    fun theAppBarComesFirstAndTheFirstCardSitsInTheGutterUnderTheGreeting() {
        render()
        waitFor("No flashcards yet")
        val bar = ui.onNode(isHeading() and hasText("Today")).fetchSemanticsNode()
        val header = ui.onNode(isHeading() and hasText("Good morning")).fetchSemanticsNode()
        val card = ui.onNodeWithText("No flashcards yet").fetchSemanticsNode()
        assertTrue(bar.boundsInRoot.top < 48f)
        assertTrue(header.boundsInRoot.top >= bar.boundsInRoot.bottom)
        // The Account button sits at the end of the app bar row, at least 48 dp square.
        val button = ui.onNodeWithContentDescription("Account").fetchSemanticsNode().boundsInRoot
        assertEquals(400f - 16f, button.right, 0.5f)
        assertTrue(button.width >= 48f && button.height >= 48f)
        assertTrue(button.top < bar.boundsInRoot.bottom && button.bottom > bar.boundsInRoot.top)
        // 16 dp gutter plus 16 dp card padding.
        assertEquals(32f, card.boundsInRoot.left, 0.5f)
        assertTrue(card.boundsInRoot.top > header.boundsInRoot.bottom)
    }

    @Test
    fun cardsFollowTheReferenceOrderWithStartReviewBesideTheCount() {
        runBlocking {
            db.cards().add(Card("Force", "ma"))
            db.worksheets().save(Worksheet(account.owner, "b", "Thermodynamics", 5, "j2", null, 2))
        }
        render(account)
        waitFor("Continue learning")
        waitFor("Flashcards due")
        fun top(text: String) = ui.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        val greeting = top("Good morning")
        val learning = top("Continue learning")
        val flashcards = top("Flashcards due")
        val plan =
            ui.onNode(isHeading() and hasText("Today’s plan")).fetchSemanticsNode().boundsInRoot
        assertTrue(greeting.bottom < learning.top)
        assertTrue(learning.bottom < flashcards.top)
        assertTrue(flashcards.bottom < plan.top)
        // Start review sits on the count's row, at its end, rather than below it.
        // The plan's first row repeats the count, so take the card's, which is above it.
        val count =
            ui.onAllNodesWithText("1 card due · ~1 min")[0].fetchSemanticsNode().boundsInRoot
        val start = ui.onNode(hasText("Start review") and hasClickAction()).fetchSemanticsNode()
        val button = start.boundsInRoot
        assertTrue(button.left > count.right)
        assertTrue(button.top < count.bottom && button.bottom > count.top)
        assertTrue(button.height >= 48f)
        // The plan is one card: each step is a row of at least 48 dp under the plan title, in
        // order, sharing the title's left edge.
        val rows =
            listOf(
                    "Review 1 due card",
                    "Check your Thermodynamics worksheet",
                    "Ask the tutor one question",
                )
                .map {
                    ui.onNode(hasText(it) and hasClickAction()).fetchSemanticsNode().boundsInRoot
                }
        assertTrue(rows.first().top > plan.bottom)
        rows.zipWithNext().forEach { (a, b) -> assertTrue(a.bottom <= b.top) }
        rows.forEach {
            assertTrue(it.height >= 48f)
            assertEquals(plan.left, it.left, 0.5f)
        }
    }
}
