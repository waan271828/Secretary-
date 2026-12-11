package com.secretary.planner

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceLimitTest {
    @Test fun limitedSeriesMatchesTheFirstScheduledOccurrences() {
        val anchor = LocalDate.of(2020, 2, 29)
        val candidates = (0L..2300L).map(anchor::plusDays)
        for (repeat in listOf(Repeat.DAILY, Repeat.WEEKLY, Repeat.YEARLY)) {
            val base = Task(title="Study", date=anchor, repeat=repeat, interval=2, weekdays=setOf(1, 5, 7))
            val expected = candidates.filter(base::occurs).take(3)
            val limited = base.copy(maxOccurrences=3)
            assertEquals(expected, candidates.filter(limited::occurs))
            val skipped = limited.copy(skipped=setOf(expected.first()))
            assertEquals(expected.drop(1), candidates.filter(skipped::occurs))
        }
    }
}
