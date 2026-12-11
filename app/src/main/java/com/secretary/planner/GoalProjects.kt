package com.secretary.planner

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal data class GoalProgress(val done:Int,val total:Int,val missing:Int=0){
    val fraction get()=if(total<=0)0f else (done.toFloat()/total).coerceIn(0f,1f)
    val complete get()=total>0&&done>=total&&missing==0
}
internal object GoalProjects{
    fun encode(g:Goal)=JSONObject().put("id",g.id).put("title",g.title).put("target",g.target).put("area",g.area.name).put("start",g.start.toString()).put("kind",g.kind.name).put("due",g.due?.toString()?:"").put("notes",g.notes).put("taskIds",JSONArray(g.taskIds.sorted())).put("milestones",JSONArray(g.milestones.map{JSONObject().put("title",it.title).put("done",it.done)})).put("archived",g.archived)
    fun decode(o:JSONObject):Goal{
        val ids=o.optJSONArray("taskIds")
        val milestones=o.optJSONArray("milestones")
        return Goal(o.getString("id"),o.getString("title"),o.getInt("target"),Area.valueOf(o.getString("area")),LocalDate.parse(o.getString("start")),
            GoalKind.valueOf(o.optString("kind","TIME")),o.optString("due").takeIf{it.isNotBlank()}?.let(LocalDate::parse),o.optString("notes"),
            if(ids==null)emptySet()else (0 until ids.length()).map{ids.getString(it)}.toSet(),
            if(milestones==null)emptyList()else (0 until milestones.length()).map{val m=milestones.getJSONObject(it);GoalMilestone(m.getString("title"),m.optBoolean("done"))},
            o.optBoolean("archived")).also{require(it.target>0&&it.title.isNotBlank()&&(it.due==null||it.due>=it.start))}
    }
    fun linked(g:Goal,tasks:List<Task>)=tasks.filter{it.id in g.taskIds&&it.isActionable()&&!it.reminder&&it.area!=Area.REST&&(g.kind!=GoalKind.PROJECT||it.repeat==Repeat.NONE)}
    fun progress(g:Goal,tasks:List<Task>,day:LocalDate):GoalProgress{
        val links=linked(g,tasks)
        val missing=(g.taskIds.size-links.size).coerceAtLeast(0)
        if(g.kind==GoalKind.PROJECT){
            val completed=links.count{t->t.completed.any{it<=day&&it !in t.skipped}}
            return GoalProgress(completed+g.milestones.count{it.done},links.size+g.milestones.size+missing,missing)
        }
        val source=if(g.taskIds.isEmpty())tasks.filter{it.area==g.area}else links
        val minutes=if(day<g.start)0 else completedMinutes(source,g.start,day)
        return GoalProgress(minutes,g.target,missing)
    }
    fun matches(g:Goal,t:Task)=!g.archived&&!t.reminder&&t.isActionable()&&t.area!=Area.REST&&
        if(g.kind==GoalKind.PROJECT||g.taskIds.isNotEmpty())t.id in g.taskIds&&(g.kind!=GoalKind.PROJECT||t.repeat==Repeat.NONE) else t.area==g.area
    fun needByTask(state:State,day:LocalDate):Map<String,Double>{
        val active=state.goals.filter{!it.archived&&it.start<=day&&it.area!=Area.REST}.map{it to progress(it,state.tasks,day)}
        return state.tasks.associate{t->t.id to (active.filter{(g,progress)->matches(g,t)&&!progress.complete}.maxOfOrNull{(_,progress)->1.0-progress.fraction}?:0.0)}
    }
}
