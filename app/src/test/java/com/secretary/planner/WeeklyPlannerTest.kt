package com.secretary.planner
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class WeeklyPlannerTest {
    private val day=LocalDate.of(2026,12,11)
    @Test fun scheduledRecoveryUsesTheSameDailyBudgetAsWork() {
        val rest = Task(id="rest", title="Lunch", date=day, area=Area.REST, minutes=60)
        val work = Task(id="work", title="Study", date=day, minutes=90, unscheduled=true)
        val plan = WeeklyPlanner.create(State(tasks=listOf(rest, work)), day, 120, 8, recovery=30)
        assertEquals(60, plan.days.first().recoveryMinutes)
        assertEquals(day.plusDays(1), plan.assignments[work.id])
    }
    @Test fun protectsFixedTasksAndLimitsPriorities(){
        val fixed=Task(id="fixed",title="Appointment",date=day,time=LocalTime.of(9,0),minutes=120)
        val reminder=Task(id="r",title="Water",date=day,reminder=true)
        val repeating=Task(id="repeat",title="Routine",date=day,repeat=Repeat.DAILY,minutes=30)
        val work=(1..5).map{Task(id="t$it",title="Work $it",date=day,minutes=60)}
        val state=State(tasks=listOf(fixed,reminder,repeating)+work)
        val plan=WeeklyPlanner.create(state,day,300,8,1,45)
        assertEquals(5,plan.assignments.size)
        assertTrue(plan.days.all{it.tasks.size<=1})
        val applied=WeeklyPlanner.apply(state,plan)!!
        assertEquals(listOf(fixed,reminder,repeating),applied.tasks.take(3))
        assertTrue(applied.tasks.drop(3).all{it.time==null})
    }
    @Test fun respectsEnergyFutureDatesAndStalePreview(){
        val task=Task(id="future",title="Work",date=day.plusDays(2),minutes=100)
        val state=State(tasks=listOf(task),checkins=listOf(Checkin(day.plusDays(2),2,5,5.0,"")))
        val plan=WeeklyPlanner.create(state,day,240,8,1,45)
        assertEquals(day.plusDays(3),plan.assignments[task.id])
        assertNull(WeeklyPlanner.apply(state.copy(checkins=emptyList()),plan))
    }
    @Test fun reportsRetainedWorkAndProtectsActiveSessions(){
        val active=Task(id="active",title="Active",date=day,minutes=60)
        val large=Task(id="large",title="Too large",date=day,minutes=500)
        val small=Task(id="small",title="Small",date=day,minutes=60)
        val state=State(tasks=listOf(active,large,small))
        val plan=WeeklyPlanner.create(state,day,240,8,1,45,setOf(active.id))
        assertFalse(active.id in plan.assignments)
        assertEquals(60,plan.days.first().fixedMinutes)
        assertEquals(500,plan.days.first().retainedMinutes)
        assertTrue(plan.days.first().overBudget>0)
        assertEquals(active,WeeklyPlanner.apply(state,plan)!!.tasks.first())
    }
    @Test fun leavesUnassignedTasksAndPastTimedAppointmentsIntact(){
        val huge=Task(id="big",title="Large",date=day,minutes=900)
        val timed=Task(id="past",title="Past",date=day.minusDays(1),time=LocalTime.NOON)
        val state=State(tasks=listOf(huge,timed))
        val plan=WeeklyPlanner.create(state,day,360,6,2,45)
        assertEquals(listOf(huge),plan.deferred)
        assertTrue(plan.assignments.isEmpty())
        assertEquals(state,WeeklyPlanner.apply(state,plan))
        assertTrue(DailyPlanner.create(state,day,480,1200,360,8).slots.none{it.task==timed})
    }
}
