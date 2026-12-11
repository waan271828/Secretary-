package com.secretary.planner

import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDate

internal object TwoWaySync {
    fun track(before:State,after:State):State {
        val old=before.tasks.associateBy{it.id}
        val next=after.tasks.associateBy{it.id}
        val pending=before.pendingSync.toMutableMap()
        for(id in old.keys+next.keys){
            if(old[id]!=next[id] && id !in pending)pending[id]=old[id]?.source?.takeIf{!it["ID"].isNullOrBlank()}?:emptyMap()
        }
        return after.copy(pendingSync=pending)
    }
    private fun quote(value:String)= "\""+value.replace("\"","\"\"")+"\""
    private fun baseline(source:Map<String,String>):Task? {
        if(source.isEmpty())return null
        val keys=source.keys.toList()
        return runCatching{SheetImport.decode(keys.joinToString(","){quote(it)}+"\n"+keys.joinToString(","){quote(source[it].orEmpty())}).tasks.single()}.getOrNull()
    }
    private fun semantic(task:Task)=task.copy(id="",source=mapOf("Список" to task.listName()))
    private fun rowFields(t:Task):Map<String,String>{
        val area=when(t.area){Area.STUDY->"Учёба";Area.JAPANESE->"Японский";Area.PROJECT->"Проекты";Area.JAPAN->"Переезд";Area.REST->"Отдых";Area.OTHER->"Другое"}
        return linkedMapOf("Задача" to t.title,"English / заметки" to t.english,"Статус" to if(t.repeat == Repeat.NONE && t.isDone(t.date))"Выполнено" else "Открыто",
            "Плановая дата" to if(t.unscheduled)"" else t.date.toString(),"Время" to (t.time?.toString()?:""),
            "Повтор" to t.repeat.name.lowercase(),"Интервал" to t.interval.toString(),"Дни недели (1–7)" to t.weekdays.sorted().joinToString(","),
            "Повтор до" to (t.until?.toString()?:""),"Лимит повторов" to (t.maxOccurrences?.toString()?:""),
            "Сфера" to area,"Приоритет" to t.priority.toString(),"Оценка, мин" to t.minutes.toString(),
            "Тип повтора: день месяца" to (t.monthDay?.toString()?:""),"Тип повтора: неделя месяца" to (t.monthWeek?.toString()?:""),"Тип повтора: день недели" to (t.monthWeekday?.toString()?:""))
    }
    data class Write(val id:String,val expected:Map<String,String>?,val patch:Map<String,String>,val history:Map<String,List<String>>?,val deleted:Boolean,val reminder:Boolean?=null)
    data class Decision(val write:Write?=null,val conflict:Boolean=false,val already:Task?=null,val clear:Boolean=false)
    fun decide(id:String,base:Map<String,String>,local:Task?,remote:Task?,remoteDeleted:Boolean):Decision{
        val rawId=id.removePrefix("sheet:")
        if(local==null){
            if(remoteDeleted || (base.isEmpty()&&remote==null))return Decision(clear=true)
            if(remote==null || baseline(base)?.let{semantic(it)==semantic(remote)}!=true)return Decision(conflict=true)
            return Decision(write=Write(rawId,remote.source,mapOf("Статус" to "Удалено"),null,true))
        }
        if(remoteDeleted)return Decision(conflict=true)
        if(remote!=null&&semantic(local)==semantic(remote))return Decision(already=remote)
        if(base.isEmpty()&&remote!=null)return Decision(conflict=true)
        val old=baseline(base)
        if(base.isNotEmpty()&&(remote==null||old==null||semantic(old)!=semantic(remote)))return Decision(conflict=true)
        val desired=rowFields(local)
        val before=old?.let(::rowFields)?:emptyMap()
        val patch=desired.filter{(k,v)->before[k]!=v}.toMutableMap()
        // Older clients marked the entire row done for the first occurrence.
        if (local.repeat != Repeat.NONE && remote?.source?.get("Статус")?.trim()?.lowercase() in setOf("выполнено", "completed")) {
            patch["Статус"] = "Открыто"
        }
        if(remote==null){patch["Список"]=local.listName();patch["ID списка (источник)"]=local.source["ID списка (источник)"]?.takeIf{it.isNotBlank()}?:if(local.isActionable())"~default" else ""}
        val history=if(old==null||old.completed!=local.completed||old.skipped!=local.skipped||(local.repeat!=Repeat.NONE && "Статус" in patch))mapOf("completed" to local.completed.sorted().map{it.toString()},"skipped" to local.skipped.sorted().map{it.toString()})else null
        val reminder=if(old==null||old.reminder!=local.reminder||remote?.let{!hasReminderMetadata(it)&&local.reminder}==true)local.reminder else null
        if(patch.isEmpty()&&history==null&&reminder==null)return if(remote!=null)Decision(already=remote)else Decision(conflict=true)
        return Decision(write=Write(rawId,remote?.source,patch,history,false,reminder))
    }
    fun payload(w:Write):JSONObject=JSONObject().put("action","push").put("id",w.id).put("expected",w.expected?.let{JSONObject(it)}?:JSONObject.NULL)
        .put("patch",JSONObject(w.patch)).put("history",w.history?.let{JSONObject(it.mapValues{v->JSONArray(v.value)})}?:JSONObject.NULL).also{if(w.reminder!=null)it.put("reminder",w.reminder)}
    // Keep an edit made during the request queued against the acknowledged server revision.
    fun acknowledge(state:State,id:String,sent:Task?,remote:Task?,deleted:Boolean):State{
        val current=state.tasks.find{it.id==id}
        val queue=state.pendingSync.toMutableMap()
        val baseline=remote?.source?:emptyMap()
        if(current==sent){queue.remove(id)}else{queue[id]=baseline}
        val tasks=if(current==null||remote==null)state.tasks else state.tasks.map{if(it.id!=id)it else if(current==sent)remote.copy(id=id,reminder=if(hasReminderMetadata(remote))remote.reminder else current.reminder) else it.copy(source=baseline)}
        return state.copy(tasks=tasks,pendingSync=queue,deletedSheetIds=if(deleted&&current==null)state.deletedSheetIds+("sheet:"+id.removePrefix("sheet:")) else state.deletedSheetIds)
    }
    fun resolve(state:State,id:String,remote:Task?,remoteDeleted:Boolean,keepLocal:Boolean):State{
        if(id !in state.pendingSync)return state
        val queue=state.pendingSync.toMutableMap()
        val rawId=id.removePrefix("sheet:")
        if(keepLocal){
            if(remote==null)return state
            queue[id]=remote.source
            return state.copy(pendingSync=queue)
        }
        if(remote==null&&!remoteDeleted)return state
        queue.remove(id)
        val tasks=state.tasks.filterNot{it.id==id}+(remote?.copy(id=id)?.let{listOf(it)}?:emptyList())
        return state.copy(tasks=tasks,pendingSync=queue,deletedSheetIds=if(remoteDeleted)state.deletedSheetIds+("sheet:"+rawId) else state.deletedSheetIds-("sheet:"+rawId))
    }
    fun pull(state:State,incoming:SheetImportResult):RefreshPlan{
        val aliases=state.tasks.associateBy{it.id.removePrefix("sheet:")}
        val remote=incoming.tasks.map{t->aliases[t.id.removePrefix("sheet:")]?.let{t.copy(id=it.id)}?:t}
        val pendingIds=state.pendingSync.keys.map{it.removePrefix("sheet:")}.toSet()
        val eligible=remote.filter{it.id.removePrefix("sheet:") !in pendingIds && "sheet:"+it.id.removePrefix("sheet:") !in state.deletedSheetIds}
        val plan=SheetRefresh.plan(state,eligible)
        // Explicit remote tombstones are honored only for unchanged, non-queued tasks.
        val removed=plan.tasks.filter{t->("sheet:"+t.id.removePrefix("sheet:")) in incoming.deletedIds && t.id !in state.pendingSync && baseline(t.source)?.let{semantic(it)==semantic(t)}==true}.map{it.id}.toSet()
        return plan.copy(tasks=plan.tasks.filterNot{it.id in removed},updated=plan.updated+removed.size)
    }
}
