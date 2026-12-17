package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class Repeat { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }
enum class Area(val label: String) { STUDY("Учёба"), JAPANESE("Японский"), PROJECT("Проекты"), JAPAN("Переезд"), REST("Отдых"), OTHER("Другое") }
data class Task(val id: String = UUID.randomUUID().toString(), val title: String, val english: String = "", val date: LocalDate, val time: LocalTime? = null, val minutes: Int = 30, val area: Area = Area.OTHER, val repeat: Repeat = Repeat.NONE, val priority: Int = 2, val completed: Set<LocalDate> = emptySet(), val skipped: Set<LocalDate> = emptySet(), val unscheduled: Boolean = false, val interval: Int = 1, val weekdays: Set<Int> = emptySet(), val until: LocalDate? = null, val maxOccurrences: Int? = null, val monthDay: Int? = null, val monthWeek: Int? = null, val monthWeekday: Int? = null, val source: Map<String,String> = emptyMap(), val reminder: Boolean = false, val details: TaskDetails = TaskDetails()) {
    private fun pattern(day: LocalDate): Boolean {
        if (day < date) return false
        val step = interval.coerceAtLeast(1).toLong()
        val days = ChronoUnit.DAYS.between(date,day)
        val months = ChronoUnit.MONTHS.between(java.time.YearMonth.from(date),java.time.YearMonth.from(day))
        return when (repeat) {
            Repeat.NONE -> day == date
            Repeat.DAILY -> days % step == 0L
            Repeat.WEEKLY -> {
                val firstMonday = date.minusDays((date.dayOfWeek.value-1).toLong())
                val monday = day.minusDays((day.dayOfWeek.value-1).toLong())
                ChronoUnit.WEEKS.between(firstMonday,monday) % step == 0L &&
                    day.dayOfWeek.value in weekdays.ifEmpty { setOf(date.dayOfWeek.value) }
            }
            Repeat.MONTHLY -> months % step == 0L && when {
                monthWeek != null && monthWeekday != null -> day.dayOfWeek.value == monthWeekday && (if(monthWeek < 0) day.plusWeeks(1).month != day.month else (day.dayOfMonth-1)/7+1 == monthWeek)
                monthDay == -1 -> day.dayOfMonth == day.lengthOfMonth()
                else -> day.dayOfMonth == minOf(monthDay ?: date.dayOfMonth,day.lengthOfMonth())
            }
            Repeat.YEARLY -> (day.year-date.year).toLong() % step == 0L && day.month == date.month && day.dayOfMonth == minOf(date.dayOfMonth,day.lengthOfMonth())
        }
    }
    fun occurs(day: LocalDate): Boolean {
        if (extra.archived || (details.habit && extra.vacation.isNotEmpty() && day.toString() in extra.vacationFrom..extra.vacation && !isDone(day)) || unscheduled || day in skipped || (until != null && day > until) || !pattern(day)) return false
        val limit = maxOccurrences ?: return true
        val step = interval.coerceAtLeast(1).toLong()
        when (repeat) {
            Repeat.NONE -> return limit > 0
            Repeat.DAILY -> return ChronoUnit.DAYS.between(date, day) / step < limit
            Repeat.YEARLY -> return (day.year.toLong() - date.year) / step < limit
            Repeat.WEEKLY -> {
                val selected = weekdays.ifEmpty { setOf(date.dayOfWeek.value) }
                val week = (ChronoUnit.DAYS.between(date, day) + date.dayOfWeek.value - 1) / 7
                val beforeStart = selected.count { it < date.dayOfWeek.value }
                val throughToday = selected.count { it <= day.dayOfWeek.value }
                return week / step * selected.size + throughToday - beforeStart <= limit
            }
            Repeat.MONTHLY -> Unit
        }
        // Count matching months, including skipped dates. The first month's
        // selected day may precede the start. Fifth weekdays may be absent.
        val first = java.time.YearMonth.from(date)
        val index = ChronoUnit.MONTHS.between(first, java.time.YearMonth.from(day)) / step
        val includesFirst = (date.dayOfMonth..date.lengthOfMonth()).any { pattern(first.atDay(it)) }
        if (monthWeek != 5 || monthWeekday == null) {
            return index + (if (includesFirst) 1 else 0) <= limit
        }
        var count = if (includesFirst) 1L else 0L
        for (i in 1L..index) {
            val month = first.plusMonths(i * step)
            if ((29..month.lengthOfMonth()).any { month.atDay(it).dayOfWeek.value == monthWeekday }) count++
            if (count > limit) return false
        }
        return count <= limit
    }
    fun isDone(day: LocalDate) = day in completed
    internal fun isSkipped(day: LocalDate) = skipKey(day) in skipped
    private fun skipKey(day: LocalDate) = if(unscheduled && day==date) LocalDate.ofEpochDay(0) else day
    internal fun unskip(day: LocalDate) = copy(skipped=skipped-skipKey(day))
    internal fun skipOccurrence(day: LocalDate): Task? {
        if(isDone(day) || isSkipped(day) || extra.archived || (!occurs(day) && !(unscheduled && day==date)))return null
        return copy(skipped=skipped+skipKey(day))
    }
    fun toggle(day: LocalDate): Task {
        if (isSkipped(day) || (!occurs(day) && !(unscheduled && day == date))) return this
        if (details.habit && extra.target>1) return withCount(day,if(isDone(day))0 else extra.target)
        return copy(completed = if (isDone(day)) completed - day else completed + day)
    }
}
// Undo the exact change shown in the snackbar. A later habit count or edit must win.
// Keep sync-only row metadata the server supplied in the meantime.
internal fun Task.undoToggle(before: Task, after: Task): Task? =
    if (before.id == id && sameRevision(after)) before.copy(source = source) else null

internal fun Task.skippedOneOff() = repeat==Repeat.NONE && isSkipped(date)

// A successful Sheets push can replace the raw row while the editor is open.
// Preserve the latest row, and reject changes to any user-visible task fields.
internal fun Task.sameRevision(other: Task): Boolean =
    listName() == other.listName() && source["Дедлайн"] == other.source["Дедлайн"] &&
        copy(source = other.source) == other

enum class GoalKind { TIME, PROJECT }
data class GoalMilestone(val title:String,val done:Boolean=false)
data class Goal(val id: String = UUID.randomUUID().toString(), val title: String, val target: Int, val area: Area, val start: LocalDate = LocalDate.now(),val kind:GoalKind=GoalKind.TIME,val due:LocalDate?=null,val notes:String="",val taskIds:Set<String> = emptySet(),val milestones:List<GoalMilestone> = emptyList(),val archived:Boolean=false)
data class Checkin(val date: LocalDate, val energy: Int, val motivation: Int, val sleep: Double, val notes: String, val concentration:Int?=null,val stress:Int=0)
data class State(val tasks: List<Task> = emptyList(), val goals: List<Goal> = emptyList(), val checkins: List<Checkin> = emptyList(), val deletedSheetIds: Set<String> = emptySet(), val pendingSync: Map<String, Map<String,String>> = emptyMap(), val collections:Map<String,CollectionRecord> = emptyMap(), val collectionBase:Map<String,CollectionRecord> = emptyMap(), val collectionPending:Set<String> = emptySet(), val listOrder:List<String> = emptyList(), val taskAudit:List<TaskAudit> = emptyList(), val taskCategories:List<TaskCategory>? = null, val trash:List<Trashed> = emptyList())
internal fun State.removeTask(task: Task): State {
    val rawId = task.source["ID"]?.takeIf { it.isNotBlank() }
        ?: task.id.takeIf { it.startsWith("sheet:") }?.removePrefix("sheet:")
    return copy(
        tasks = tasks.filterNot { it.id == task.id },
        trash = trash.filter { it.task.id!=task.id && it.removed>LocalDate.now().minusDays(30) } + Trashed(task,LocalDate.now()),
        deletedSheetIds = if (rawId == null) deletedSheetIds else deletedSheetIds + "sheet:$rawId"
    )
}

// Imported list names are preserved; only tasks and homework participate in planning.
fun Task.listName():String = source["Список"]?.takeIf{it.isNotBlank()} ?: "タスク"
fun Task.isActionable():Boolean = listName() in setOf("タスク","宿題")
fun tasksOn(tasks: List<Task>, day: LocalDate) = tasks.filter { it.isActionable() && it.occurs(day) }.sortedWith(compareBy<Task> { it.isDone(day) }.thenBy { it.time ?: LocalTime.MAX }.thenByDescending { it.priority })
fun completedMinutes(tasks: List<Task>, from: LocalDate, to: LocalDate, area: Area? = null): Int = tasks.filter { it.isActionable() && !it.reminder && !it.unscheduled && (area == null || it.area == area) }.sumOf { t -> t.completed.count { it >= from && it <= to && it !in t.skipped } * t.minutes }
fun reschedule(task: Task, occurrence: LocalDate, target: LocalDate): List<Task> {
    require((task.occurs(occurrence) || (task.unscheduled && occurrence == task.date)) && !task.isDone(occurrence))
    if(task.unscheduled) return listOf(task.copy(date=target,unscheduled=false))
    if (target == occurrence) return listOf(task)
    // The existing destination already represents this series for that day.
    if(task.repeat!=Repeat.NONE && task.occurs(target))
        return listOf(task.copy(skipped=task.skipped+occurrence))
    return if (task.repeat == Repeat.NONE) listOf(task.copy(date = target)) else {
        val list = task.source.filterKeys { it == "Список" || it == "ID списка (источник)" }
        val moved = task.copy(details=task.details.copy(habit=false),id = UUID.randomUUID().toString(), date = target, repeat = Repeat.NONE, completed = emptySet(), skipped = emptySet(), interval=1, weekdays=emptySet(), until=null, maxOccurrences=null, monthDay=null, monthWeek=null, monthWeekday=null, source=list)
        listOf(task.copy(skipped = task.skipped + occurrence), moved.withExtra(moved.extra.copy(postponedFrom=task.id)))
    }
}
fun suggestions(state: State, date: LocalDate): List<String> {
    val pending = tasksOn(state.tasks,date).filterNot { it.isDone(date) }
    val check = state.checkins.find { it.date == date }
    val work = pending.filter { it.area != Area.REST && !it.reminder }.sumOf { it.minutes }
    val rest = pending.filter { it.area == Area.REST && !it.reminder }.sumOf { it.minutes }
    return buildList {
        if (check != null && (check.energy <= 4 || check.sleep < 6)) add("Низкий запас энергии: сначала обязательные задачи, затем восстановление.")
        if (work >= 180 && rest < 30) add("В плане от трёх часов работы. Добавь хотя бы 30 минут отдыха.")
        pending.filter { it.suggestible() }.maxByOrNull { it.priority }?.let { add("Следующий приоритет: ${it.title}") }
        if (pending.isEmpty()) add("Нет незавершённых задач на этот день.")
        if (isEmpty()) add("План составлен. Сверь нагрузку с самочувствием.")
    }
}

internal fun hasReminderMetadata(task:Task):Boolean=runCatching{org.json.JSONObject(task.source["Правило JSON"].orEmpty()).has("secretaryReminder")}.getOrDefault(false)

data class TaskAudit(val at:Long,val origin:String,val id:String,val before:String?,val after:String?){
    fun json()=org.json.JSONObject().put("at",at).put("origin",origin).put("id",id).put("before",before?:org.json.JSONObject.NULL).put("after",after?:org.json.JSONObject.NULL)
    companion object{
        fun from(o:org.json.JSONObject)=TaskAudit(o.getLong("at"),o.getString("origin"),o.getString("id"),if(o.isNull("before"))null else o.getString("before"),if(o.isNull("after"))null else o.getString("after"))
        // Keep the full history on Task. Repeating every prior date on both
        // sides of every edit made a daily habit's saved audit grow quadratically.
        private fun describe(task: Task, other: Task?): String = with(task) {
            fun history(label: String, dates: Set<LocalDate>, previous: Set<LocalDate>?): String {
                val changed = if (previous == null) dates else dates - previous
                return "$label: ${dates.size}" + if (changed.isEmpty()) "" else " · " + changed.sorted().joinToString()
            }
            listOf(title, english, if (unscheduled) "Unscheduled" else date.toString(),
                time?.toString().orEmpty(), "$minutes min", area.name, repeat.name, "Priority $priority",
                if (reminder) "Reminder" else "Task", history("Completed", completed, other?.completed),
                history("Skipped", skipped, other?.skipped)).filter { it.isNotBlank() }.joinToString(" · ")
        }

        fun diff(before:List<Task>,after:List<Task>,origin:String,now:Long=System.currentTimeMillis()):List<TaskAudit>{
            if (before === after) return emptyList()
            val a = before.associateBy { it.id }
            val b = after.associateBy { it.id }
            return (a.keys + b.keys).mapNotNull { id ->
                val old = a[id]
                val next = b[id]
                if (old === next || (old?.isActionable()!=true && next?.isActionable()!=true) ||
                    old?.copy(source=emptyMap()) == next?.copy(source=emptyMap())) null
                else TaskAudit(now, origin, id, old?.let { describe(it, next) }, next?.let { describe(it, old) })
            }
        }
    }
}
