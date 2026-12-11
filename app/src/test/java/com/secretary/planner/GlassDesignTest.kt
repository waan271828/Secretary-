package com.secretary.planner
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
class GlassDesignTest{
    @Test fun streakUsesOnlyConsecutiveRecordedDays(){
        val today=LocalDate.of(2026,12,11)
        val minutes=mapOf(today.minusDays(1) to 20,today.minusDays(2) to 10,today.minusDays(4) to 60)
        assertEquals(2,focusStreak(today){minutes[it]?:0})
        assertEquals(3,focusStreak(today){if(it==today)5 else minutes[it]?:0})
        assertEquals(0,focusStreak(today){0})
    }
}
