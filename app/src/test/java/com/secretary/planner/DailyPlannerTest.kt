package com.secretary.planner
import java.time.*
import org.junit.Test
import org.junit.Assert.*
class DailyPlannerTest{
    val day=LocalDate.of(2026,12,10)
    @Test fun preservesAppointmentsAndReferenceLists(){
        val fixed=Task(id="fixed",title="Appointment",date=day,time=LocalTime.of(9,0),minutes=60)
        val flexible=Task(id="a",title="Study",date=day,minutes=60,priority=3)
        val movie=newReferenceItem("映画","movies","Movie")
        val state=State(tasks=listOf(fixed,flexible,movie))
        val plan=DailyPlanner.create(state,day,540,720,240,8)
        assertEquals(600,plan.slots.first().start)
        assertEquals(listOf("a"),plan.slots.mapNotNull{it.task?.id})
        assertEquals(fixed,DailyPlanner.apply(state,plan)!!.tasks.first())
    }
    @Test fun energyReducesBudgetAndStalePlansRejected(){
        val state=State(tasks=listOf(Task(title="Work",date=day,minutes=120)))
        val plan=DailyPlanner.create(state,day,480,1200,180,2)
        assertTrue(plan.slots.isEmpty())
        assertEquals(90,plan.workLimit)
        assertNull(DailyPlanner.apply(state.copy(tasks=emptyList()),plan))
    }
    @Test fun orderPreservesOtherIds(){
        assertEquals(listOf("b","a","c"),moveList(listOf("a","b","c"),"a",1))
    }
}
