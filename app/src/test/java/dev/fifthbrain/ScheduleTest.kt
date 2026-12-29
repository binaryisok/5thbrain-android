package dev.fifthbrain

import org.junit.Assert.*
import org.junit.Test

class ScheduleTest {
    private val card = Card("q", "a", 1, dueAt = 100)

    @Test
    fun dueBoundaryAndStableOrder() {
        val cards = listOf(card.copy(id = 2), card, card.copy(id = 3, dueAt = 101))
        assertNull(cards.nextDue(99))
        assertEquals(card, cards.nextDue(100))
        assertEquals(card, cards.nextDue(102))
    }

    @Test
    fun goodDoublesToThirtyDays() {
        var current = card
        for (days in listOf(1, 2, 4, 8, 16, 30, 30)) {
            val now = current.dueAt
            current = current.scheduled(Grade.GOOD, now)
            assertEquals(days, current.intervalDays)
            assertEquals(now + days * 86400000L, current.dueAt)
        }
    }

    @Test
    fun lapseRestartsProgress() {
        val failed = card.copy(intervalDays = 16).scheduled(Grade.AGAIN, 200)
        assertEquals(600200L, failed.dueAt)
        assertEquals(0, failed.intervalDays)
        assertEquals(1, failed.scheduled(Grade.GOOD, failed.dueAt).intervalDays)
    }
}
