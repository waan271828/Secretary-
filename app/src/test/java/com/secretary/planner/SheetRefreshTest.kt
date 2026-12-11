package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate

class SheetRefreshTest {
    private fun task(title:String,status:String="Открыто",date:String="10.12.2026",id:String="1"):Task =
        SheetImport.decode("ID,Задача,Статус,Плановая дата,Повтор,Интервал,Дни недели (1–7)\n$id,$title,$status,$date,daily,1,").tasks.single()
    @Test fun cleanTasksUpdate() {
        val a=task("Old");val b=task("New")
        val plan=SheetRefresh.plan(State(tasks=listOf(a)),listOf(b))
        assertEquals(1,plan.updated);assertEquals(b,plan.tasks.single())
    }
    @Test fun localCompletionIsProtected() {
        val a=task("Old").toggle(LocalDate.of(2026,12,10))
        val plan=SheetRefresh.plan(State(tasks=listOf(a)),listOf(task("New")))
        assertEquals(a,plan.tasks.single());assertEquals(listOf(a.id),plan.protectedIds)
    }
    @Test fun localDeletionAndMissingRowsArePreserved() {
        val a=task("Old")
        val keep=task("Keep",id="2")
        val plan=SheetRefresh.plan(State(tasks=listOf(keep),deletedSheetIds=setOf(a.id)),listOf(a))
        assertEquals(1,plan.deletedSkipped);assertEquals(listOf(keep),plan.tasks)
    }
    @Test fun repeatImportDoesNotDuplicate() {
        val a=task("Old")
        val plan=SheetRefresh.plan(State(tasks=listOf(a)),listOf(a))
        assertEquals(1,plan.unchanged);assertEquals(1,plan.tasks.size)
    }
    @Test fun csvRefreshKeepsLocalIdsAndDoesNotRecreateQueuedDeletions() {
        val old = task("Old").copy(id="1")
        val updated = task("Updated")
        val state = State(tasks=listOf(old))
        assertEquals(listOf(updated.copy(id="1")), SheetRefresh.plan(state,listOf(updated)).tasks)
        val removed = TwoWaySync.track(state, state.copy(tasks=emptyList()))
        assertTrue(SheetRefresh.plan(removed, listOf(updated)).tasks.isEmpty())
        // A disconnected phone can delete its own previously synced task.
        assertEquals(1, SheetRefresh.plan(state.removeTask(old), listOf(updated)).deletedSkipped)
    }
}
