package com.secretary.planner
import java.time.*
import org.junit.Test
import org.junit.Assert.*
import androidx.activity.compose.setContent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
class DailyPlannerTest{
    val day=LocalDate.of(2026,12,10)
    @Test fun reservesRecoveryGapsWithoutCreatingRestTasks(){
        val tasks = (1..4).map { index ->
            Task(id = "task$index", title = "Task $index", date = day, minutes = 25,
                details = TaskDetails(difficulty = if (index == 3) 3 else 1))
        }
        val state = State(tasks = tasks)
        val plan = DailyPlanner.create(state, day, 480, 720, 240, 8)
        assertEquals(listOf(480, 505, 540, 585), plan.slots.map { it.start })
        assertEquals(tasks.map { it.id }, DailyPlanner.apply(state, plan)!!.tasks.map { it.id })
    }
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
    @Test fun fullBudgetExplainsProtectedAndDeferredWork(){
        val fixed=Task(id="fixed",title="Class",date=day,minutes=240,time=LocalTime.of(8,0))
        val flex=Task(id="flex",title="Study",date=day,minutes=60)
        val state=State(tasks=listOf(fixed,flex))
        val full=DailyPlanner.create(state,day,480,1200,240,6)
        assertEquals(240,full.fixedWork)
        assertEquals(listOf(fixed),full.fixedTasks)
        assertEquals(listOf(flex),full.deferred)
        assertTrue(full.slots.isEmpty())
        assertEquals(state,DailyPlanner.apply(state,full))
        val extra=DailyPlanner.create(state,day,480,1200,300,6)
        assertEquals(listOf("flex"),extra.slots.mapNotNull{it.task?.id})
        assertEquals(LocalTime.NOON,DailyPlanner.apply(state,extra)!!.tasks.find{it.id=="flex"}!!.time)
    }
    @Test fun confirmsExistingScheduleAboveLimitAndRejectsStaleCheckin(){
        val work=Task(id="fixed",title="Class",date=day,time=LocalTime.of(8,0),minutes=360)
        val flex=Task(id="flex",title="Study",date=day,minutes=0)
        val state=State(tasks=listOf(work,flex))
        val plan=DailyPlanner.create(state,day,480,1200,240,6)
        assertTrue(plan.slots.isEmpty())
        assertEquals(state,DailyPlanner.apply(state,plan))
        assertNull(DailyPlanner.apply(state.copy(checkins=listOf(Checkin(day,5,5,8.0,""))),plan))
        val estimated=DailyPlanner.create(state,day,480,1200,480,6)
        assertEquals(1,estimated.estimatedCount)
    }
    @Test fun activeFocusIsNotRescheduled(){
        val active=Task(id="active",title="Active",date=day,minutes=60)
        val plan=DailyPlanner.create(State(tasks=listOf(active)),day,480,1200,240,6,protectedIds=setOf(active.id))
        assertEquals(listOf(active),plan.fixedTasks)
        assertTrue(plan.slots.isEmpty())
    }
    @Test fun orderPreservesOtherIds(){
        assertEquals(listOf("b","a","c"),moveList(listOf("a","b","c"),"a",1))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CaptureTestApp::class,qualifiers="w411dp-h891dp")
class FullBudgetPlannerUiTest{
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun applyButtonConfirmsAnAlreadyFullDay(){
        val day=LocalDate.now().plusDays(1)
        val fixed=Task(id="fixed",title="Class",date=day,time=LocalTime.of(8,0),minutes=360)
        val flexible=Task(id="flex",title="Study",date=day,minutes=60)
        val state=State(tasks=listOf(fixed,flexible))
        var applied:DailyPlan?=null
        val activity=ui.activity
        ui.runOnUiThread{
            activity.setContent{DailyPlanDialog(state,day,dismiss={},apply={applied=it})}
        }
        ui.waitUntil(15000){ui.onAllNodes(hasText("Preview") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Preview").performClick()
        ui.onNodeWithText("Apply plan").assertIsEnabled().performClick()
        ui.runOnIdle{
            val result=checkNotNull(applied)
            assertTrue(result.slots.isEmpty())
            assertEquals(state,DailyPlanner.apply(state,result))
        }
    }
}
