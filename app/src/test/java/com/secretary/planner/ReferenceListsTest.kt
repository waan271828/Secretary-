package com.secretary.planner
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReferenceListsTest {
    private val date=LocalDate.of(2026,12,10)
    @Test fun onlyTasksAndHomeworkAreActionable(){
        val task=Task(id="a",title="Task",date=date,minutes=30,completed=setOf(date))
        val homework=task.copy(id="b",source=mapOf("Список" to "宿題"))
        val movie=task.copy(id="c",source=mapOf("Список" to "映画"))
        val shopping=task.copy(id="d",source=mapOf("Список" to "買い物"))
        assertEquals(setOf("a","b"),tasksOn(listOf(task,homework,movie,shopping),date).map{it.id}.toSet())
        assertEquals(60,completedMinutes(listOf(task,homework,movie,shopping),date,date))
    }
    @Test fun newItemSyncsToOriginalList(){
        val item=newReferenceItem("映画","list-movies","Movie")
        assertFalse(item.isActionable())
        assertTrue(item.unscheduled)
        val state=TwoWaySync.track(State(),State(tasks=listOf(item)))
        val write=TwoWaySync.decide(item.id,state.pendingSync.getValue(item.id),item,null,false).write!!
        assertEquals("映画",write.patch["Список"])
        assertEquals("list-movies",write.patch["ID списка (источник)"])
    }
}
