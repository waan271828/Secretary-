package com.secretary.planner
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject
class GoalProjectsTest{
    private val day=LocalDate.of(2026,12,11)
    @Test fun projectCountsLinkedTasksAndMilestonesOnly(){
        val a=Task(title="A",date=day,completed=setOf(day),area=Area.PROJECT)
        val b=Task(title="B",date=day,area=Area.PROJECT)
        val other=Task(title="Other",date=day,completed=setOf(day),area=Area.PROJECT)
        val g=Goal(title="Project",target=600,area=Area.PROJECT,start=day,kind=GoalKind.PROJECT,taskIds=setOf(a.id,b.id),milestones=listOf(GoalMilestone("Prototype",true)))
        val state=State(tasks=listOf(a,b,other),goals=listOf(g))
        assertEquals(GoalProgress(2,3),GoalProjects.progress(g,state.tasks,day))
        assertTrue(GoalProjects.needByTask(state,day).getValue(b.id)>0)
        assertEquals(0.0,GoalProjects.needByTask(state,day).getValue(other.id),0.0)
        assertEquals(g,GoalProjects.decode(GoalProjects.encode(g)))
        assertEquals(0.0,GoalProjects.needByTask(state.copy(goals=listOf(g.copy(archived=true))),day).getValue(b.id),0.0)
    }
    @Test fun legacyGoalAndExplicitTimeLinks(){
        val g=GoalProjects.decode(JSONObject().put("id","legacy").put("title","Study").put("target",60).put("area","STUDY").put("start",day.toString()))
        val a=Task(title="A",date=day,minutes=30,area=Area.STUDY,completed=setOf(day))
        val b=Task(title="B",date=day,minutes=30,area=Area.STUDY,completed=setOf(day))
        assertEquals(60,GoalProjects.progress(g,listOf(a,b),day).done)
        assertEquals(30,GoalProjects.progress(g.copy(taskIds=setOf(a.id)),listOf(a,b),day).done)
    }
}
