package com.secretary.planner

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class AiToolsTest {
    private val day=LocalDate.of(2026,12,13)
    private val a=Task(id="a",title="Review",date=day,repeat=Repeat.DAILY,completed=setOf(day.minusDays(1)))
    private val b=Task(id="b",title="Practice",date=day,details=TaskDetails(description="private"))
    private val state=State(tasks=listOf(a,b))
    private fun parse(actions:String,s:State=state,scopes:Set<AiScope> = setOf(AiScope.TODAY))=
        AiPlanner.parse("""{"answer":"OK","actions":[$actions]}""",AiPlanner.context(s,scopes,day),day)
    private fun apply(p:AiProposal,s:State=state):State{
        assertNull(p.warning)
        val selected=AiPlanner.eligible(s,p,emptySet())
        assertEquals(p.count,selected.size)
        return requireNotNull(AiPlanner.apply(s,p,selected))
    }
    @Test fun recurringHabitAndReminder(){
        val result=apply(parse("""{"type":"update","id":"a","time":"09:00","series":true,"habit":true,"target":30,"unit":"cards","routine":"Morning","pinned":true},{"type":"create","title":"Flight","date":"2026-12-15","time":"22:00","reminder":true}"""))
        assertTrue(result.tasks.last().reminder)
        assertEquals(a.completed,result.tasks.first().completed)
        assertEquals(30,result.tasks.first().extra.target)
        val progress=apply(parse("""{"type":"progress","id":"a","count":20}""",result),result)
        assertEquals(20,progress.tasks.first().extra.progress[day.toString()])
        assertFalse(progress.tasks.first().isDone(day))
        val done=apply(parse("""{"type":"complete","id":"a"}""",progress),progress)
        assertTrue(done.tasks.first().isDone(day))
        assertEquals(progress,AiPlanner.undo(done,listOf(AiChange(progress.tasks.first(),done.tasks.first(),""))))
    }
    @Test fun oneOccurrenceMovesAndUndoesAsAUnit(){
        val p=parse("""{"type":"move","id":"a","occurrence":"2026-12-13","date":"2026-12-15","time":"18:00"}""")
        val next=apply(p)
        assertTrue(day in next.tasks.first().skipped)
        assertEquals(Repeat.NONE,next.tasks.last().repeat)
        assertEquals(state,AiUndo(p.changes,p.operations).restore(next,emptySet()))
        assertNull(AiPlanner.apply(state,p,setOf(0),setOf("a")))
    }
    @Test fun goalCheckinAndTaskChangeTogether(){
        val p=parse("""{"type":"goal","title":"Learn","kind":"PROJECT","taskIds":["b"],"milestones":[{"title":"Read"}]},{"type":"checkin","energy":7,"motivation":8,"sleep_hours":7.5},{"type":"complete","id":"b"}""")
        val next=apply(p)
        assertTrue(next.tasks.last().isDone(day))
        assertEquals(setOf("b"),next.goals.single().taskIds)
        assertEquals(7.5,next.checkins.single().sleep,0.0)
        val undo=AiUndo(p.changes,p.operations)
        assertEquals(state,undo.restore(next,emptySet()))
        assertNull(undo.restore(next.copy(goals=listOf(next.goals.single().copy(title="Changed"))),emptySet()))
        assertNull(AiPlanner.apply(next,p,setOf(0,1,2)))
    }
    @Test fun listsTrashAndContext(){
        val lists=setOf(AiScope.LISTS)
        val created=apply(parse("""{"type":"list","title":"Books"}"""))
        val id=created.collections.keys.single()
        val entry="""{"type":"entry","listId":"$id","title":"Novel"}"""
        assertNotNull(parse(entry,created).warning)
        val next=apply(parse(entry,created,lists),created)
        assertFalse(next.tasks.last().isActionable())
        val delete=parse("""{"type":"delete","id":"b"}""")
        val removed=apply(delete)
        assertEquals(b,removed.trash.single().task)
        val restore="""{"type":"restore","id":"b"}"""
        assertNotNull(parse(restore,removed).warning)
        assertEquals(state,apply(parse(restore,removed,setOf(AiScope.LIBRARY)),removed))
        assertFalse(AiPlanner.context(state,setOf(AiScope.TODAY),day).data.toString().contains("private"))
        assertTrue(AiPlanner.context(state,setOf(AiScope.LIBRARY),day).data.toString().contains("private"))
    }
    @Test fun rejectUnauthorizedOrConflictingOperations(){
        val command="""{"type":"command","name":"startFocus","taskIds":["b"]}"""
        assertEquals("startFocus",parse(command).operations.single().command?.name)
        assertNotNull(parse("""$command,{"type":"delete","id":"a"}""").warning)
        assertNotNull(parse("""{"type":"command","name":"eraseStorage"}""").warning)
        assertNotNull(parse("""{"type":"update","id":"b","interval":0}""").warning)
        assertNotNull(parse("""{"type":"archive","id":"b"},{"type":"delete","id":"b"}""").warning)
        val cycle=parse("""{"type":"update","id":"a","dependency":"b"},{"type":"update","id":"b","dependency":"a"}""")
        assertNull(AiPlanner.apply(state,cycle,setOf(0,1)))
    }
    @Test fun directlyRequestedReminderChangeAndCategoryManagement(){
        val reminder=state.copy(tasks=listOf(b.copy(reminder=true)))
        val p=parse("""{"type":"update","id":"b","direct":true,"time":"12:30"}""",reminder)
        assertEquals("12:30",apply(p,reminder).tasks.single().time.toString())
        val category=parse("""{"type":"category","title":"Languages"}""",state,setOf(AiScope.LIBRARY))
        val next=apply(category)
        assertTrue(next.taskCategories!!.any{it.key=="@Languages"})
        assertEquals(state,AiUndo(category.changes,category.operations).restore(next,emptySet()))
    }
}
