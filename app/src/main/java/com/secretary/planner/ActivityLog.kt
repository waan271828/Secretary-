package com.secretary.planner

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

internal enum class ActivityKind { POMODORO, OPEN_FOCUS, BREAK, MANUAL_WORK, MANUAL_REST;
    val work get()=this==POMODORO||this==OPEN_FOCUS||this==MANUAL_WORK
    val focus get()=this==POMODORO||this==OPEN_FOCUS
    val manual get()=this==MANUAL_WORK||this==MANUAL_REST
    fun label()=when(this){
        POMODORO->tr("Pomodoro","ポモドーロ")
        OPEN_FOCUS->tr("Open focus","自由集中")
        BREAK->tr("Timer break","タイマー休憩")
        MANUAL_WORK->tr("Logged work","手動作業")
        MANUAL_REST->tr("Logged recovery","手動休憩")
    }
}
internal data class ActivityEntry(val id:String,val day:LocalDate,val kind:ActivityKind,val minutes:Int,val taskId:String="",val endedAt:Long=0,val area:Area?=null){
    fun json()=JSONObject().put("id",id).put("day",day.toString()).put("kind",kind.name).put("minutes",minutes).put("task",taskId).put("ended",endedAt).put("area",area?.name?:JSONObject.NULL)
    companion object {
        fun from(o:JSONObject)=ActivityEntry(o.getString("id"),LocalDate.parse(o.getString("day")),ActivityKind.valueOf(o.getString("kind")),o.getInt("minutes"),o.optString("task"),o.optLong("ended"),runCatching{Area.valueOf(o.optString("area"))}.getOrNull()).also{require(it.minutes>0)}
    }
}
/** Same preferences and atomic editor as legacy focus totals. Individual entries preserve history
 * without rewriting the entire session list. Duplicate completion IDs are ignored. */
internal class ActivityLog(context:Context){
    private val p=context.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
    fun add(entry:ActivityEntry)=synchronized(lock){
        if(entry.minutes<=0||p.contains("activity:"+entry.id))return@synchronized
        val e=p.edit().putString("activity:"+entry.id,entry.json().toString())
        if(entry.kind.focus){
            val key="minutes:"+entry.day
            e.putInt(key,p.getInt(key,0)+entry.minutes)
            if(entry.taskId.isNotBlank()){
                val taskKey="taskMinutes:"+entry.day+":"+entry.taskId
                e.putInt(taskKey,p.getInt(taskKey,0)+entry.minutes)
            }
        }
        e.apply()
    }
    fun entries():List<ActivityEntry> = synchronized(lock){p.all.asSequence().filter{it.key.startsWith("activity:")}.mapNotNull{(_,v)->runCatching{ActivityEntry.from(JSONObject(v as String))}.getOrNull()}.sortedByDescending{it.endedAt}.toList()}
    fun removeManual(id:String)=synchronized(lock){
        val key="activity:"+id
        val old=runCatching{ActivityEntry.from(JSONObject(p.getString(key,null)?:return@synchronized))}.getOrNull()
        if(old?.kind?.manual==true)p.edit().remove(key).apply()
    }
    companion object{private val lock=Any()}
}
