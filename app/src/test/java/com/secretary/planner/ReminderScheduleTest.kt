package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class ReminderScheduleTest {
    @Test fun delayedDeliveryAcrossMidnightAndPostponementUseDistinctSlots() {
        val date = LocalDate.of(2026, 12, 11)
        val task = Task(title="Review", date=date, time=LocalTime.of(23, 55))
        val now = date.plusDays(1).atTime(0, 5)
        val millis = now.toInstant(ZoneOffset.UTC).toEpochMilli()
        fun slots(t: Task) = DeviceFeatures.due(State(tasks=listOf(t)), millis, ZoneOffset.UTC)
        val late = slots(task).single()
        assertEquals(600_000L, millis - late.ms)
        val postponed = widgetPostpone(task, date, now)!!
        assertNotEquals(late.key, slots(postponed).single().key)
        assertTrue(slots(task.toggle(date)).isEmpty())
    }
}
