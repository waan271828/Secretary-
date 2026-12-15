package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class ScheduleRulesTest {
    private val sunday=LocalDate.of(2026,12,13)
    private val weekly=Task(id="weekly",title="Review",date=sunday.minusWeeks(8),repeat=Repeat.WEEKLY)
    private val daily=Task(title="Japanese Anki",date=sunday,time=LocalTime.of(13,0),repeat=Repeat.DAILY)
    private val due=sunday.plusDays(3)
    private val homework=Task(title="Programming homework",date=due).withExtra(Extras(deadline=due.toString()))

    @Test fun sundayStaysOverdueOnlyUntilNextSunday(){
        assertNull(weekly.overdueOn(sunday))
        for(i in 1L..6L)assertEquals(sunday,weekly.overdueOn(sunday.plusDays(i)))
        assertNull(weekly.overdueOn(sunday.plusWeeks(1)))
        assertEquals(sunday.plusWeeks(1),weekly.overdueOn(sunday.plusDays(8)))
        assertNull(weekly.toggle(sunday).overdueOn(sunday.plusDays(2)))
        assertNull(weekly.skipOccurrence(sunday)!!.overdueOn(sunday.plusDays(2)))
        assertNull(weekly.copy(until=sunday).overdueOn(sunday.plusDays(2)))
        assertNull(weekly.copy(maxOccurrences=8).overdueOn(sunday.plusDays(1)))
        assertNull(daily.overdueOn(sunday.plusDays(1)))
    }

    @Test fun slotsRespectIntervalsMonthEndsAndMultipleWeekdays(){
        val monday=sunday.plusDays(1)
        val multi=weekly.copy(date=monday,weekdays=setOf(1,3),interval=2)
        assertEquals(monday,multi.overdueOn(monday.plusDays(1)))
        assertEquals(monday.plusDays(2),multi.overdueOn(monday.plusDays(13)))
        val month=weekly.copy(date=LocalDate.of(2024,1,31),repeat=Repeat.MONTHLY)
        assertEquals(LocalDate.of(2024,2,29),month.overdueOn(LocalDate.of(2024,3,1)))
        val fifth=month.copy(monthWeek=5,monthWeekday=1,date=LocalDate.of(2024,1,1))
        assertEquals(LocalDate.of(2024,1,29),fifth.overdueOn(LocalDate.of(2024,3,1)))
        val leap=month.copy(date=LocalDate.of(2024,2,29),repeat=Repeat.YEARLY)
        assertEquals(LocalDate.of(2025,2,28),leap.overdueOn(LocalDate.of(2025,3,1)))
        assertEquals(sunday,daily.copy(interval=2).overdueOn(monday))
    }

    @Test fun backlogAndSuggestionsUseMissedOccurrence(){
        val day=sunday.plusDays(3)
        val state=State(tasks=listOf(weekly))
        assertEquals(sunday,suggestedTasks(state.tasks,day,LocalTime.NOON,emptyList()).single().occurrence)
        val ctx=AiPlanner.context(state,setOf(AiScope.BACKLOG),day)
        assertEquals(sunday.toString(),ctx.data.getJSONArray("backlog").getJSONObject(0).getString("overdue_occurrence"))
        val p=AiPlanner.parse("""{"answer":"OK","actions":[{"type":"complete","id":"weekly"}]}""",ctx,day)
        assertEquals(setOf(sunday),p.changes.single().after.completed)
    }

    @Test fun postponeOntoScheduledDayKeepsOneSeries(){
        val tomorrow=sunday.plusDays(1)
        val kept=reschedule(daily,sunday,tomorrow).single()
        assertEquals(daily.copy(skipped=setOf(sunday)),kept)
        assertEquals(kept,daily.postpone(sunday,tomorrow.atTime(13,0)).single())
        assertTrue(kept.occurs(tomorrow))
        assertTrue(kept.occurs(tomorrow.plusDays(1)))
        val moved=daily.postpone(sunday,tomorrow.atTime(14,0))
        assertEquals(LocalTime.of(14,0),tasksOn(moved,tomorrow).single().time)
        assertEquals(daily.time,tasksOn(moved,tomorrow.plusDays(1)).single().time)
        assertTrue(tasksOn(moved,sunday).isEmpty())
        assertEquals(2,reschedule(weekly,sunday,tomorrow).size)
    }

    @Test fun homeworkUsesPreviousDayAndKeepsDeadline(){
        val prep=due.minusDays(1)
        val state=State(tasks=listOf(homework))
        val week=WeeklyPlanner.create(state,sunday,240,8)
        val inbox=State(tasks=listOf(homework.copy(unscheduled=true)))
        assertEquals(prep,WeeklyPlanner.create(inbox,sunday,240,8).days.single{it.tasks.isNotEmpty()}.date)
        assertEquals(prep,week.days.single{it.tasks.isNotEmpty()}.date)
        val plan=DailyPlanner.create(state,prep,540,720,240,8)
        val scheduled=DailyPlanner.apply(state,plan)!!.tasks.single()
        assertEquals(prep,scheduled.date)
        assertEquals(due,DailyPlanner.deadline(scheduled))
        assertEquals(sunday,homework.copy(date=sunday).prepareHomework(sunday).date)
        assertEquals(due,homework.copy(title="Class").prepareHomework(sunday).date)
        assertEquals(due,homework.prepareHomework(due).date)
        assertEquals(prep,homework.copy(title="Read",source=mapOf("Список" to "宿題")).prepareHomework(sunday).date)
        val ctx=AiPlanner.context(State(),emptySet(),sunday)
        val p=AiPlanner.parse("""{"answer":"OK","actions":[{"type":"create","title":"Math homework","date":"$due","deadline":"$due"}]}""",ctx,sunday)
        assertEquals(prep,p.changes.single().after.date)
    }

    @Test fun snoozedDailyCopyMovedToTomorrowUsesExistingOccurrence(){
        val tomorrow=sunday.plusDays(1)
        val rows=daily.postpone(sunday,sunday.atTime(14,0))
        val copy=rows.last()
        assertEquals(daily.id,TaskDetails.read(copy.details.json()).extra.postponedFrom)
        val state=State(tasks=rows)
        val dayMove=state.replaceScheduledTask(copy,reschedule(copy,sunday,tomorrow))
        val timeMove=state.replaceScheduledTask(copy,copy.postpone(sunday,tomorrow.atTime(15,0)))
        for(result in listOf(dayMove,timeMove)){
            assertEquals(listOf(rows.first()),tasksOn(result.tasks,tomorrow))
            assertEquals(copy,result.trash.single().task)
        }
        val context=AiPlanner.context(state,setOf(AiScope.TODAY),sunday)
        val proposal=AiPlanner.parse("""{"answer":"Ready","actions":[{"type":"move","id":"${copy.id}","date":"$tomorrow"}]}""",context,sunday)
        val applied=AiPlanner.apply(state,proposal,setOf(0))!!
        assertEquals(dayMove,applied)
        assertEquals(state,proposal.operations.single().reverse?.invoke(applied))
        val legacy=copy.copy(date=tomorrow,time=daily.time).withExtra(copy.extra.copy(postponedFrom=""))
        assertTrue(legacy.postponedDuplicateOf(rows.first()))
        assertFalse(legacy.withExtra(Extras()).postponedDuplicateOf(rows.first()))
        assertFalse(legacy.copy(completed=setOf(tomorrow)).postponedDuplicateOf(rows.first()))
    }
}
