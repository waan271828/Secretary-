package com.secretary.planner
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
class ProactiveTest{
    private val day=LocalDate.of(2026,12,11)
    @Test fun priorityAndOverdueSuggestionsExcludeReminders(){
        val task=Task(title="Work",date=day,minutes=60)
        val old=Task(title="Old",date=day.minusDays(1))
        val reminder=Task(title="Reminder",date=day.minusDays(1),reminder=true)
        val state=State(tasks=listOf(task,old,reminder))
        val notes=Proactive.review(state,day,emptyList(),true,0,0)
        assertTrue(notes.any{it.kind==NudgeKind.PRIORITIES})
        assertEquals(1,notes.first{it.kind==NudgeKind.OVERDUE}.count)
        assertTrue(notes.any{it.kind==NudgeKind.CHECK_IN})
        assertFalse(Proactive.review(state,day,listOf(task.id),true,0,0).any{it.kind==NudgeKind.PRIORITIES})
    }
    @Test fun trackedActivityTriggersRecoveryWithoutChangingTasks(){
        val state=State()
        assertTrue(Proactive.review(state,day,emptyList(),false,130,0).any{it.kind==NudgeKind.RECOVERY})
        assertFalse(Proactive.review(state,day,emptyList(),false,130,30).any{it.kind==NudgeKind.RECOVERY})
        assertTrue(state.tasks.isEmpty())
    }
    @Test fun sharedMemoryIsIdentityBound(){
        val session=AiSharedSession()
        session.approve("a",emptyList())
        assertTrue(session.approved("a"))
        assertFalse(session.approved("b"))
        session.clear()
        assertFalse(session.approved("a"))
    }
}
