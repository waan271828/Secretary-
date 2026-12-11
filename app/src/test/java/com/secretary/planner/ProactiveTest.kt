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
    @Test fun contextEditsPersistImmediatelyAndNeverStoreSharedApproval(){
        val saved=mutableListOf<Pair<Set<AiScope>,Boolean>>()
        val selection=AiContextSelection(setOf(AiScope.TODAY,AiScope.SHARED_MEMORY),true){scopes,history->saved.add(scopes to history)}
        assertEquals(setOf(AiScope.TODAY),selection.ordinary)
        selection.replace(setOf(AiScope.WEEK,AiScope.PROFILE,AiScope.SHARED_MEMORY))
        assertEquals(setOf(AiScope.WEEK,AiScope.PROFILE) to true,saved.last())
        selection.includeChatHistory(false)
        assertEquals(setOf(AiScope.WEEK,AiScope.PROFILE) to false,saved.last())
        val session=AiSharedSession()
        session.approve("account-a",emptyList())
        assertTrue(AiScope.SHARED_MEMORY in session.effective("account-a",selection.ordinary))
        assertFalse(AiScope.SHARED_MEMORY in session.effective("account-b",selection.ordinary))
        session.clear()
        assertFalse(AiScope.SHARED_MEMORY in session.effective("account-a",selection.ordinary))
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
