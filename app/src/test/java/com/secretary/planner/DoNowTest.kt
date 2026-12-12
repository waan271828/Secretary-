package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class DoNowTest {
    private val day = LocalDate.of(2026,12,12)
    private val morning = LocalTime.of(10,32)
    private val study = Task(title="Calculus",date=day,minutes=0)
    private val timed = Task(title="Review",date=day,time=LocalTime.of(13,0),repeat=Repeat.DAILY)

    @Test fun flexibleWorkBeforeAppointmentThenScheduledTaskAtStart() {
        val tasks = listOf(timed,timed.copy(reminder=true,id="bell"),study)
        assertEquals(study,suggestedTasks(tasks,day,morning,listOf(timed.id)).first().task)
        assertEquals(timed,suggestedTasks(tasks,day,LocalTime.NOON.plusHours(1),listOf(study.id)).first().task)
        val later = suggestedTasks(listOf(study.toggle(day),timed),day,morning,emptyList()).single()
        assertTrue(later.upcoming)
    }

    @Test fun shorterTaskFitsBeforeReminderAndNoCompletedOrRestSuggestions() {
        val short = study.copy(id="short",minutes=10)
        val tasks = listOf(study,short,timed.copy(reminder=true,time=morning.plusMinutes(15)))
        assertEquals(short,suggestedTasks(tasks,day,morning,listOf(study.id)).first().task)
        assertTrue(suggestedTasks(listOf(study.toggle(day),short.copy(area=Area.REST),
            timed.copy(reminder=true),study.copy(date=day.plusDays(1))),day,morning,emptyList()).isEmpty())
    }

    @Test fun useActualOccurrenceForRecurringAndBacklogCompletion() {
        val yesterday = day.minusDays(1)
        val series = timed.copy(date=yesterday,completed=setOf(yesterday))
        assertEquals(day,suggestedTasks(listOf(series),day,morning,emptyList()).single().occurrence)
        for (task in listOf(study.copy(date=yesterday),study.copy(date=LocalDate.EPOCH,unscheduled=true))) {
            val pick = suggestedTasks(listOf(task),day,morning,emptyList()).single()
            assertEquals(task.date,pick.occurrence)
            assertTrue(suggestedTasks(listOf(task.toggle(pick.occurrence)),day,morning,emptyList()).isEmpty())
        }
    }
}
