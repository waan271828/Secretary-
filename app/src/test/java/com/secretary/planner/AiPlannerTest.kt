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
    @Test fun rejectsUnknownIdAndRecurringScheduleChanges(){
        val s=State(tasks=listOf(task.copy(repeat=Repeat.DAILY)))
        val ctx=AiPlanner.context(s,setOf(AiScope.TODAY),day)
        for(id in listOf("a","unknown")){
            val p=AiPlanner.parse("""{"answer":"X","actions":[{"type":"update","id":"$id","title":"X","time":"12:00"}]}""",ctx,day)
            assertTrue(p.changes.isEmpty());assertNotNull(p.warning)
        }
    }
    @Test fun undoRestoresOnlyAffectedTasks(){
        val s=State(tasks=listOf(task))
        val p=AiPlanner.parse("""{"answer":"Plan","actions":[{"type":"update","id":"a","time":"10:00"}]}""",AiPlanner.context(s,setOf(AiScope.TODAY),day),day)
        val applied=AiPlanner.apply(s,p,setOf(0))!!
        assertEquals(s,AiPlanner.undo(applied,p.changes))
        assertNull(AiPlanner.undo(applied,p.changes,setOf("a")))
        assertNull(AiPlanner.apply(s,p,setOf(0),setOf("a")))
        assertNull(AiPlanner.undo(applied.copy(tasks=listOf(task.copy(minutes=70))),p.changes))
    }
    @Test fun weeklyScopeAndExplicitMemorySuggestion(){
        val future=task.copy(date=day.plusDays(2))
        val context=AiPlanner.context(State(tasks=listOf(future)),setOf(AiScope.WEEK),day)
        assertTrue(context.editable.containsKey("a"))
        assertFalse(context.data.has("tracked_activity"))
        val result=AiPlanner.parse("""{"answer":"Review this memory","actions":[],"memory_suggestion":"Prefer one priority per day"}""",context,day)
        assertEquals("Prefer one priority per day",result.memorySuggestion)
    }
    @Test fun undoAfterSheetsAcknowledgement(){
        val context=AiPlanner.context(State(),setOf(AiScope.TODAY),day)
        val create=AiPlanner.parse("""{"answer":"Test","actions":[{"type":"create","title":"Test task","date":null,"minutes":30}]}""",context,day)
        val after=AiPlanner.apply(State(),create,setOf(0))!!
        val task=after.tasks.single()
        val synced=task.copy(date=LocalDate.of(1970,1,1),source=mapOf("ID" to task.id))
        val syncedState=after.copy(tasks=listOf(synced))
        assertTrue(AiPlanner.undo(syncedState,create.changes)!!.tasks.isEmpty())
        assertNull(AiPlanner.undo(syncedState.copy(tasks=listOf(synced.copy(title="Edited"))),create.changes))
        val move=AiPlanner.parse("""{"answer":"Move","actions":[{"type":"update","id":"${task.id}","date":"2026-12-10"}]}""",AiPlanner.context(syncedState,setOf(AiScope.BACKLOG),day),day)
        val moved=AiPlanner.apply(syncedState,move,setOf(0))!!
        val acknowledged=moved.tasks.single().copy(source=mapOf("ID" to task.id,"Плановая дата" to day.toString()))
        val restored=AiPlanner.undo(moved.copy(tasks=listOf(acknowledged)),move.changes)!!.tasks.single()
        assertTrue(restored.unscheduled)
        assertEquals(acknowledged.source,restored.source)
    }
    @Test fun markdownDisplaysFormattingWithoutMarkers(){
        val rendered=formatAiMarkdown("**Work:** 30 min\n- *Rest*")
        assertEquals("Work: 30 min\n• Rest",rendered.text)
        assertTrue(rendered.spanStyles.isNotEmpty())
    }
    @Test fun widgetPostponeDoesNotMoveRecurringSeries(){
        val now=day.atTime(10,0)
        assertNull(widgetPostpone(task.copy(repeat=Repeat.DAILY),day,now))
        assertEquals(LocalTime.of(10,15),widgetPostpone(task,day,now)!!.time)
    }
    @Test fun bulkEditsAreUndoableAndRejectChangedOrFocusedTasks(){
        val tasks=List(75){task.copy(id="item-$it")}
        val state=State(tasks=tasks)
        val context=AiPlanner.context(state,setOf(AiScope.TODAY),day)
        val actions=tasks.mapIndexed{i,t->"""{"type":"update","id":"${t.id}","title":"New $i"}"""}
        val proposal=AiPlanner.parse("""{"answer":"OK","actions":[${actions.joinToString()}]}""",context,day)
        val all=tasks.indices.toSet()
        assertEquals(all,AiPlanner.eligible(state,proposal,emptySet()))
        val applied=AiPlanner.apply(state,proposal,all)!!
        assertEquals("New 74",applied.tasks.last().title)
        assertEquals(state,AiPlanner.undo(applied,proposal.changes))
        val changed=state.copy(tasks=tasks.drop(1))
        assertEquals(all-setOf(0,2),AiPlanner.eligible(changed,proposal,setOf("item-2")))
        assertNull(AiPlanner.apply(changed,proposal,all))
        assertNull(AiPlanner.apply(state,proposal,all,setOf("item-2")))
        assertTrue(AiPlanner.parse("""{"answer":false,"actions":[${actions.first()}]}""",context,day).changes.isEmpty())
    }
}
