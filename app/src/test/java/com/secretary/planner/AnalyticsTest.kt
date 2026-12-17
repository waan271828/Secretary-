package com.secretary.planner
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*

class AnalyticsTest{
    private val d=LocalDate.of(2026,12,11)
    @Test fun separatesActualFromEstimatesAndPreservesLegacy(){
        val work=Task(id="w",title="Study",date=d,minutes=120,completed=setOf(d))
        val reminder=Task(id="r",title="Water",date=d,minutes=30,reminder=true)
        val rest=Task(id="b",title="Rest",date=d,minutes=45,area=Area.REST)
        val records=listOf(ActivityEntry("f",d,ActivityKind.POMODORO,25,"w"),ActivityEntry("m",d,ActivityKind.MANUAL_WORK,15,area=Area.STUDY),ActivityEntry("b",d,ActivityKind.BREAK,5))
        val report=Analytics.build(State(tasks=listOf(work,reminder,rest)),d,7,records,{if(it==d)35 else 0},{false})
        assertEquals(50,report.work)
        assertEquals(5,report.recovery)
        assertEquals(120,report.estimated)
        assertEquals(120,report.completedEstimate)
        assertEquals(45,report.estimatedRest)
        assertEquals(10,report.legacyFocus)
        assertEquals(1,report.observedDays)
        assertEquals(25,report.longestFocus)
    }
    @Test fun countsRecordedOccurrencesAndUnscheduledTasksWithoutRemindersOrRest(){
        val tasks=listOf(
            Task(title="Repeat",date=d.minusDays(1),repeat=Repeat.DAILY,completed=setOf(d.minusDays(1),d)),
            Task(title="Inbox",date=d,unscheduled=true,completed=setOf(d)),
            Task(title="Reminder",date=d,reminder=true,completed=setOf(d)),
            Task(title="Rest",date=d,area=Area.REST,completed=setOf(d)),
            Task(title="Skipped",date=d,completed=setOf(d),skipped=setOf(d)))
        val report=Analytics.build(State(tasks=tasks),d,2,emptyList(),{0},{false})
        assertEquals(listOf(1,2),report.days.map{it.completed})
        assertEquals(3,report.completedTasks)
    }
    @Test fun correlationsRequirePairedVariation(){
        assertNull(Analytics.correlation((1..6).map{it.toDouble() to it.toDouble()}))
        assertNull(Analytics.correlation((1..8).map{1.0 to it.toDouble()}))
        assertEquals(1.0,Analytics.correlation((1..8).map{it.toDouble() to it.toDouble()})!!,0.0001)
        assertEquals(-1.0,Analytics.correlation((1..8).map{it.toDouble() to -it.toDouble()})!!,0.0001)
    }
    @Test fun absentWorkDoesNotBecomeZeroObservation(){
        val check=Checkin(d,7,6,8.0,"",9)
        val report=Analytics.build(State(checkins=listOf(check)),d,7,emptyList(),{0},{false})
        assertTrue(report.pairs{it.concentration?.toDouble()}.isEmpty())
        assertEquals(0,report.observedDays)
        assertNull(report.longestFocus)
    }
}
