package com.secretary.planner

import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.UUID

data class Extras(
    val deadline:String="", val pinned:Boolean=false, val tags:String="", val checklist:String="",
    val waiting:String="", val dependency:String="", val links:String="", val routine:String="",
    val template:Boolean=false, val archived:Boolean=false, val moves:Int=0, val buffer:Int=0,
    val target:Int=1, val unit:String="", val weekly:Int=0, val monthly:Int=0,
    val vacation:String="", val progress:Map<String,Int> = emptyMap(), val review:Boolean=false,val vacationFrom:String="", val postponedFrom:String=""
) {
    fun json() = JSONObject().put("deadline",deadline).put("pin",pinned).put("tags",tags)
        .put("checklist",checklist).put("waiting",waiting).put("dependency",dependency)
        .put("links",links).put("routine",routine).put("template",template).put("archived",archived)
        .put("moves",moves).put("buffer",buffer).put("target",target).put("unit",unit)
        .put("weekly",weekly).put("monthly",monthly).put("vacation",vacation)
        .put("progress",JSONObject(progress)).put("review",review).put("vacationFrom",vacationFrom).put("postponedFrom",postponedFrom)
    companion object {
        fun read(o:JSONObject?):Extras {
            if(o==null)return Extras()
            val p=o.optJSONObject("progress")
            return Extras(o.optString("deadline"),o.optBoolean("pin"),o.optString("tags"),o.optString("checklist"),
                o.optString("waiting"),o.optString("dependency"),o.optString("links"),o.optString("routine"),
                o.optBoolean("template"),o.optBoolean("archived"),o.optInt("moves"),o.optInt("buffer").coerceIn(0,240),
                o.optInt("target",1).coerceIn(1,100000),o.optString("unit"),o.optInt("weekly").coerceIn(0,7),
                o.optInt("monthly").coerceIn(0,31),o.optString("vacation"),
                p?.keys()?.asSequence()?.associateWith { p.getInt(it) } ?: emptyMap(),o.optBoolean("review"),o.optString("vacationFrom"),o.optString("postponedFrom"))
        }
    }
}

data class Trashed(val task:Task,val removed:LocalDate)
internal val Task.extra get()=details.extra
internal fun Task.withExtra(value:Extras) = copy(details=details.copy(extra=value))
internal fun Task.blocked(tasks:List<Task>) = extra.waiting.isNotBlank() ||
    (extra.dependency.isNotBlank() && tasks.none { it.id==extra.dependency && it.isDone(it.date) })
internal fun Task.fresh(day:LocalDate) = copy(id=UUID.randomUUID().toString(), date=day,unscheduled=false,
    source=source.filterKeys { it=="Список" || it=="ID списка (источник)" }, completed=emptySet(),
    skipped=emptySet(),until=null).withExtra(extra.copy(archived=false,template=false,progress=emptyMap(),
        checklist=extra.checklist.replace("[x] ","[ ] "),moves=0,vacation="",postponedFrom=""))
internal fun State.restoreItem(item:Trashed):State {
    if(item !in trash || tasks.any { it.id==item.task.id })return this
    val task=item.task
    val synced=task.id.startsWith("sheet:") || task.source["ID"]!=null || task.id in pendingSync
    val restored=if(!synced)task else task.copy(id=UUID.randomUUID().toString(),
        source=task.source.filterKeys{it=="Список"||it=="ID списка (источник)"||it=="Дедлайн"})
    val linked=tasks.map { if(it.extra.dependency==task.id)it.withExtra(it.extra.copy(dependency=restored.id)) else it }
    return copy(tasks=linked+restored,trash=trash-item,goals=goals.map {
        if(task.id in it.taskIds)it.copy(taskIds=it.taskIds-task.id+restored.id) else it
    })
}
internal fun Task.postpone(day:LocalDate,target:LocalDateTime):List<Task>{
    if(isDone(day)||(!occurs(day)&&!(unscheduled&&day==date)))return listOf(this)
    val destination=target.toLocalDate()
    val requestedTime=target.toLocalTime().withNano(0).withSecond(0)
    if(repeat!=Repeat.NONE && destination!=day && occurs(destination)){
        if(isDone(destination) || time==requestedTime || time==null || details.habit)
            return reschedule(this,day,destination)
        // Override only the destination time, leaving future series times untouched.
        return copy(skipped=skipped+day).postpone(destination,target)
    }
    val moved = if(repeat!=Repeat.NONE && day==target.toLocalDate()){
        listOf(copy(skipped=skipped+day),fresh(day).copy(repeat=Repeat.NONE,interval=1,
            weekdays=emptySet(),maxOccurrences=null,monthDay=null,monthWeek=null,monthWeekday=null,
            details=details.copy(habit=false)))
    } else reschedule(this,day,target.toLocalDate())
    val last=moved.last()
    return moved.dropLast(1)+last.copy(time=target.toLocalTime().withNano(0).withSecond(0))
        .withExtra(last.extra.copy(moves=extra.moves+1,postponedFrom=if(repeat!=Repeat.NONE && last.id!=id)id else last.extra.postponedFrom))
}
internal fun Task.withCount(day:LocalDate,count:Int):Task {
    if(!occurs(day))return this
    val n=count.coerceIn(0,extra.target)
    return withExtra(extra.copy(progress=extra.progress+(day.toString() to n)))
        .copy(completed=if(n==extra.target)completed+day else completed-day)
}

internal fun capture(input:String,now:LocalDateTime,base:LocalDate=now.toLocalDate()):Task? {
    var text=input.trim()
    fun take(pattern:String):MatchResult? {
        val match=Regex(pattern,RegexOption.IGNORE_CASE).find(text)?:return null
        text=text.replaceRange(match.range," ")
        return match
    }
    var date=base
    var time:LocalTime?=null
    val relative=take("""(?<!\S)(?:in|через)\s+(\d{1,3})\s*(minutes?|mins?|m|hours?|h|минут\p{L}*|час\p{L}*)(?!\S)""")
    if(relative!=null){
        val amount=relative.groupValues[1].toLong()
        val t=now.plusMinutes(if(relative.groupValues[2].lowercase().first() in "hч")amount*60 else amount)
        date=t.toLocalDate();time=t.toLocalTime().withSecond(0).withNano(0)
    }
    val daily=take("""(?<!\S)(?:daily|every day|ежедневно|каждый день)(?!\S)|毎日""")!=null
    val weekdays=listOf("monday|понедельник|月曜日","tuesday|вторник|火曜日","wednesday|среда|среду|水曜日",
        "thursday|четверг|木曜日","friday|пятница|пятницу|金曜日","saturday|суббота|субботу|土曜日","sunday|воскресенье|日曜日")
    val weekly=take("""(?<!\S)(every|каждую|каждый)\s+(?=(?:${weekdays.joinToString("|")})(?!\S))|毎週""")!=null
    val iso=take("""(?<!\S)\d{4}-\d{2}-\d{2}(?!\S)""")
    when {
        iso!=null -> date=runCatching{LocalDate.parse(iso.value)}.getOrNull()?:return null
        take("""(?<!\S)(tomorrow|завтра)(?!\S)|明日""")!=null -> date=now.toLocalDate().plusDays(1)
        take("""(?<!\S)(today|сегодня)(?!\S)|今日""")!=null -> date=now.toLocalDate()
        else -> for((index,pattern) in weekdays.withIndex()) {
            if(take("""(?<!\S)(?:on |в )?(?:$pattern)(?!\S)""")!=null){
                date=base.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.of(index+1)));break
            }
        }
    }
    val twelveHour=take("""(?<!\S)(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)(?!\S)""")
    if(twelveHour!=null){
        val hour=twelveHour.groupValues[1].toInt()
        val minute=twelveHour.groupValues[2].ifEmpty{"0"}.toInt()
        if(hour !in 1..12 || minute !in 0..59)return null
        time=LocalTime.of(hour%12 + if(twelveHour.groupValues[3].equals("pm",true))12 else 0,minute)
    } else take("""(?<!\S)(?:(?:at|в)\s+)?(\d{1,2}):(\d{2})(?!\S)""")?.let{
        time=runCatching{LocalTime.of(it.groupValues[1].toInt(),it.groupValues[2].toInt())}.getOrNull()?:return null
    }
    val duration=take("""(?<!\S)(?:for\s+|на\s+)?(\d{1,4})\s*(minutes?|mins?|m|hours?|h|минут\p{L}*|мин|ч|分)(?!\S)""")
    val minutes=duration?.let { it.groupValues[1].toInt()*if(it.groupValues[2].lowercase().first() in "hч")60 else 1 }?:30
    val priority=if(take("""(?<!\S)(high priority|важно|!!!)(?!\S)""")!=null)3 else 2
    val tags=Regex("""(?<!\S)#([\p{L}\d_-]+)""")
    val labels=tags.findAll(text).joinToString(", "){it.groupValues[1]}
    val title=text.replace(tags,"").trim().replace(Regex("""\s+""")," ")
    if(title.isBlank()||minutes !in 0..1440)return null
    return Task(title=title,date=date,time=time,minutes=minutes,priority=priority,
        repeat=when{daily->Repeat.DAILY;weekly->Repeat.WEEKLY;else->Repeat.NONE},
        details=TaskDetails(extra=Extras(tags=labels)))
}

internal fun findSlots(tasks:List<Task>,now:LocalDateTime,minutes:Int,start:Int,end:Int,days:Int=7):List<LocalDateTime>{
    if(minutes !in 1..1440 || start !in 0..23 || end !in start+1..24)return emptyList()
    return (0 until days).mapNotNull { offset ->
        val day=now.toLocalDate().plusDays(offset.toLong())
        var cursor=maxOf(start*60,if(offset==0)(now.hour*60+now.minute+if(now.second>0)1 else 0) else 0)
        val busy=tasksOn(tasks,day).filter{it.time!=null}.map{
            val t=it.time!!.toSecondOfDay()/60
            (t-it.extra.buffer) until (t+WeeklyPlanner.minutes(it)+it.extra.buffer)
        }.sortedBy{it.first}
        for(slot in busy){
            if(cursor+minutes<=slot.first)break
            cursor=maxOf(cursor,slot.last+1)
        }
        if(cursor+minutes>end*60)null else day.atStartOfDay().plusMinutes(cursor.toLong())
    }
}
