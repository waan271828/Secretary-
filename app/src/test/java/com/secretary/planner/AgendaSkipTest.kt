package com.secretary.planner

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AgendaSkipTest {
    private val day=LocalDate.of(2026,12,16)
    private val lesson=Task(id="lesson",title="Class",date=day,minutes=60)
    private val daily=lesson.copy(id="daily",title="Daily study",repeat=Repeat.DAILY)

    @Test fun cancelledLessonAndReminderStayOutOfTheAgendaAndStatistics() {
        val reminder=lesson.copy(id="reminder",reminder=true)
        val tasks=listOf(lesson,reminder,daily).map{it.skipOccurrence(day)!!}
        val state=Store.decode(Store.encode(State(tasks=tasks)))
        assertTrue(tasksOn(state.tasks,day).isEmpty())
        assertEquals(listOf("daily"),tasksOn(state.tasks,day.plusDays(1)).map{it.id})
        val report=Analytics.build(state,day,1,emptyList(),{0},{false}).days.single()
        assertEquals(0,report.scheduled)
        assertEquals(0,report.completed)
        assertEquals(0,report.estimatedCompleted)
        assertEquals(lesson,state.tasks.first().unskip(day))
    }

    @Test fun skippedUndatedTaskSurvivesAChangeOfStorageAnchor() {
        val task=lesson.copy(unscheduled=true).skipOccurrence(day)!!
        val synced=task.copy(date=LocalDate.ofEpochDay(0))
        assertTrue(synced.skippedOneOff())
        assertEquals(synced,synced.toggle(synced.date))
        assertTrue(focusChoices(listOf(synced),day).isEmpty())
        assertFalse(synced.unskip(synced.date).skippedOneOff())
    }

    @Test fun skippingAnUpcomingBreakAdvancesWithoutCompletingItsTasks() {
        val first=lesson.copy(minutes=20)
        val second=daily.copy(minutes=20)
        val third=lesson.copy(id="third",minutes=60)
        val agenda=listOf(first,second,third)
        val next=AgendaBreak.next(agenda,day,emptySet())!!
        assertEquals(listOf(first,second),next.remaining)
        val acknowledged=next.remaining.map{it.id}.toSet()
        assertEquals(listOf(third),AgendaBreak.next(agenda,day,acknowledged)!!.remaining)
        assertTrue(agenda.none{it.isDone(day)||it.isSkipped(day)})
    }
}
