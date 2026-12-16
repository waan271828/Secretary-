package com.secretary.planner

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AgendaBreakTest {
    private val day = LocalDate.of(2026, 12, 16)
    private val easy = task("easy", difficulty = 1)
    private val moderate = task("moderate", difficulty = 2)
    private val hard = task("hard", difficulty = 3)
    private val another = task("another", difficulty = 1)

    private fun task(id: String, difficulty: Int) =
        Task(id = id, title = id, date = day, details = TaskDetails(difficulty = difficulty))

    @Test fun oneCardWaitsForTwoOrdinaryTasksThenMovesToTheHardTask() {
        val reminder = task("reminder", difficulty = 3).copy(reminder = true)
        val agenda = listOf(easy, reminder, moderate, hard, another)
        val start = AgendaBreak.next(agenda, day, emptySet())!!
        assertEquals(listOf(easy, moderate), start.remaining)
        assertFalse(start.ready)

        val firstDone = AgendaBreak.next(listOf(easy.toggle(day)) + agenda.drop(1), day, emptySet())!!
        assertEquals(listOf(moderate), firstDone.remaining)
        assertFalse(firstDone.ready)

        val bothDone = listOf(easy.toggle(day), reminder, moderate.toggle(day), hard, another)
        val ready = AgendaBreak.next(bothDone, day, emptySet())!!
        assertTrue(ready.ready)
        assertEquals(10, ready.minutes)
        val next = AgendaBreak.next(bothDone, day, ready.completed.map { it.id }.toSet())!!
        assertEquals(listOf(hard), next.remaining)
        assertEquals(20, next.minutes)
    }

    @Test fun hardTasksStandAloneAndExcessCompletionsDoNotQueueMoreBreaks() {
        assertEquals(listOf(easy), AgendaBreak.next(listOf(easy, hard), day, emptySet())!!.remaining)
        assertEquals(listOf(hard), AgendaBreak.next(listOf(hard, another), day, emptySet())!!.remaining)
        val allDone = listOf(easy, moderate, hard).map { it.toggle(day) }
        val ready = AgendaBreak.next(allDone, day, emptySet())!!
        assertTrue(ready.ready)
        assertNull(AgendaBreak.next(allDone, day, ready.completed.map { it.id }.toSet()))
        assertNull(AgendaBreak.next(allDone, day.plusDays(1), emptySet()))
    }

    @Test fun ignoresRemindersScheduledRestAndReferenceItems() {
        val items = listOf(
            hard.copy(reminder = true),
            moderate.copy(area = Area.REST),
            easy.copy(source = mapOf("Список" to "Movies")),
            another.copy(details = TaskDetails(exclude = true))
        )
        assertNull(AgendaBreak.next(items, day, emptySet()))
    }

    @Test fun onlyOlderPlannerGeneratedRestIsIdentifiedAsLegacy() {
        val legacy = easy.copy(title = "Rest", area = Area.REST)
        val personal = moderate.copy(title = "Rest", area = Area.REST)
        val tasks = listOf(legacy, personal)
        val audit = TaskAudit.diff(emptyList(), listOf(legacy), "Daily plan") +
            TaskAudit.diff(emptyList(), listOf(personal), "Manual")
        assertEquals(setOf(legacy.id), State(tasks = tasks, taskAudit = audit).legacyPlannerBreakIds())
    }
}
