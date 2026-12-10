package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.*
class AiPlannerTest{
    val day=LocalDate.of(2026,12,10)
    val task=Task(id="a",title="Study",date=day,minutes=30,source=mapOf("private" to "SECRET"))
    @Test fun contextDoesNotExposeRawRowsOrCheckinNotes(){
        val s=State(tasks=listOf(task),checkins=listOf(Checkin(day,5,5,7.0,"PRIVATE NOTE")))
        val data=AiPlanner.context(s,setOf(AiScope.TODAY,AiScope.CHECKINS),day).data.toString()
        assertFalse(data.contains("SECRET"));assertFalse(data.contains("PRIVATE NOTE"))
    }
    @Test fun proposalNeedsSelectionAndRejectsStaleEdits(){
        val s=State(tasks=listOf(task));val ctx=AiPlanner.context(s,setOf(AiScope.TODAY),day)
        val p=AiPlanner.parse("""{"answer":"Study","actions":[{"type":"update","id":"a","time":"10:00","reason":"Focus"}]}""",ctx,day)
        assertEquals(1,p.changes.size)
        assertNull(AiPlanner.apply(s,p,emptySet()))
        assertNull(AiPlanner.apply(s.copy(tasks=listOf(task.copy(minutes=45))),p,setOf(0)))
        assertEquals(LocalTime.of(10,0),AiPlanner.apply(s,p,setOf(0))!!.tasks.single().time)
        assertNull(s.tasks.single().time)
    }
    @Test fun rejectsUnknownIdAndRecurringUpdate(){
        val s=State(tasks=listOf(task.copy(repeat=Repeat.DAILY)))
        val ctx=AiPlanner.context(s,setOf(AiScope.TODAY),day)
        for(id in listOf("a","unknown")){
            val p=AiPlanner.parse("""{"answer":"X","actions":[{"type":"update","id":"$id","title":"X"}]}""",ctx,day)
            assertTrue(p.changes.isEmpty());assertNotNull(p.warning)
        }
    }
    @Test fun widgetPostponeDoesNotMoveRecurringSeries(){
        val now=day.atTime(10,0)
        assertNull(widgetPostpone(task.copy(repeat=Repeat.DAILY),day,now))
        assertEquals(LocalTime.of(10,15),widgetPostpone(task,day,now)!!.time)
    }
}
