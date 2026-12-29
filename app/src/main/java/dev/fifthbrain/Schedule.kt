package dev.fifthbrain

import java.util.concurrent.TimeUnit

enum class Grade {
    AGAIN,
    GOOD,
}

fun Card.scheduled(grade: Grade, now: Long): Card {
    val days =
        when (grade) {
            Grade.AGAIN -> 0
            Grade.GOOD -> (intervalDays * 2).coerceIn(1, 30)
        }
    val delay =
        if (days == 0) TimeUnit.MINUTES.toMillis(10) else TimeUnit.DAYS.toMillis(days.toLong())
    return copy(intervalDays = days, dueAt = now + delay)
}

fun List<Card>.nextDue(now: Long) =
    asSequence().filter { it.dueAt <= now }.minWithOrNull(compareBy(Card::dueAt, Card::id))
