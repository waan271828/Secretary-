package com.secretary.planner
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class AdaptiveEngineTest {
    private val day=LocalDate.of(2026,12,11)
    private val now=LocalTime.of(15,0)
    private fun task(id:String)=Task(id=id,title=id,date=day,minutes=60)
    @Test fun unknownWithoutObservations(){
        assertEquals(LoadLevel.UNKNOWN,AdaptiveEngine.estimate(State(),day,emptyList()).level)
    }
    @Test fun lowEnergyAndLiveFocus(){
        val s=State(checkins=listOf(Checkin(day,3,5,5.0,"")))
        val l=AdaptiveEngine.estimate(s,day,emptyList(),activeMinutes=140)
        assertEquals(LoadLevel.HIGH,l.level);assertEquals(10,l.remaining)
    }
    @Test fun protectsFixedUrgentAndActive(){
        val s=State(tasks=listOf(task("active"),task("due").copy(source=mapOf("Дедлайн" to day.toString())),task("appointment").copy(time=LocalTime.of(17,0)),task("repeat").copy(repeat=Repeat.DAILY),task("reminder").copy(reminder=true),task("flex")),checkins=listOf(Checkin(day,3,5,5.0,"")))
        val l=AdaptiveEngine.estimate(s,day,emptyList(),activeMinutes=140)
        val plan=AdaptiveEngine.plan(s,day,now,l,emptyList(),setOf("active"))
        assertEquals(listOf("active"),plan.priorities)
        assertEquals(setOf("flex"),plan.moves.keys)
        assertNotNull(AdaptiveEngine.apply(s,plan,day,emptySet()))
        assertNull(AdaptiveEngine.apply(s,plan,day,setOf("flex")))
        assertNull(AdaptiveEngine.apply(s.copy(tasks=s.tasks.dropLast(1)),plan,day,emptySet()))
    }
    @Test fun noMoveWithoutCheckin(){
        val s=State(tasks=listOf(task("first"),task("second")))
        val l=LoadEstimate(LoadLevel.HIGH,150,150,0,0,emptyList())
        assertTrue(AdaptiveEngine.plan(s,day,now,l,emptyList(),emptySet()).moves.isEmpty())
    }
    @Test fun patternsCountOpenSessionsOnly(){
        val records=listOf(ActivityEntry("a",day,ActivityKind.OPEN_FOCUS,120,"project"),ActivityEntry("b",day,ActivityKind.POMODORO,120,"project"))
        val p=AdaptiveEngine.patterns(State(tasks=listOf(task("project").copy(area=Area.PROJECT))),records,day,7)
        assertEquals(1,p.extended);assertEquals(1,p.sessions);assertEquals(Area.PROJECT,p.area)
    }
}
