package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class Repeat { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }
enum class Area(val label: String) { STUDY("Учёба"), JAPANESE("Японский"), PROJECT("Проекты"), JAPAN("Переезд"), REST("Отдых"), OTHER("Другое") }
data class Task(val id: String = UUID.randomUUID().toString(), val title: String, val english: String = "", val date: LocalDate, val time: LocalTime? = null, val minutes: Int = 30, val area: Area = Area.OTHER, val repeat: Repeat = Repeat.NONE, val priority: Int = 2, val completed: Set<LocalDate> = emptySet(), val skipped: Set<LocalDate> = emptySet(), val unscheduled: Boolean = false, val interval: Int = 1, val weekdays: Set<Int> = emptySet(), val until: LocalDate? = null, val maxOccurrences: Int? = null, val monthDay: Int? = null, val monthWeek: Int? = null, val monthWeekday: Int? = null, val source: Map<String,String> = emptyMap(), val reminder: Boolean = false) {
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
        if (unscheduled || day in skipped || (until != null && day > until) || !pattern(day)) return false
        val limit = maxOccurrences ?: return true
        var n = 0
        var current = date
        while (current <= day) {
            if(pattern(current) && ++n > limit) return false
            current = current.plusDays(1)
        }
        return true
    }
    fun isDone(day: LocalDate) = day in completed
    fun toggle(day: LocalDate): Task = if (!occurs(day) && !(unscheduled && day == date)) this else copy(completed = if (isDone(day)) completed - day else completed + day)
}
data class Goal(val id: String = UUID.randomUUID().toString(), val title: String, val target: Int, val area: Area, val start: LocalDate = LocalDate.now())
data class Checkin(val date: LocalDate, val energy: Int, val motivation: Int, val sleep: Double, val notes: String)
data class State(val tasks: List<Task> = emptyList(), val goals: List<Goal> = emptyList(), val checkins: List<Checkin> = emptyList(), val deletedSheetIds: Set<String> = emptySet(), val pendingSync: Map<String, Map<String,String>> = emptyMap(), val collections:Map<String,CollectionRecord> = emptyMap(), val collectionBase:Map<String,CollectionRecord> = emptyMap(), val collectionPending:Set<String> = emptySet(), val listOrder:List<String> = emptyList())
// Imported list names are preserved; only tasks and homework participate in planning.
fun Task.listName():String = source["Список"]?.takeIf{it.isNotBlank()} ?: "タスク"
fun Task.isActionable():Boolean = listName() in setOf("タスク","宿題")
fun tasksOn(tasks: List<Task>, day: LocalDate) = tasks.filter { it.isActionable() && it.occurs(day) }.sortedWith(compareBy<Task> { it.isDone(day) }.thenBy { it.time ?: LocalTime.MAX }.thenByDescending { it.priority })
fun completedMinutes(tasks: List<Task>, from: LocalDate, to: LocalDate, area: Area? = null): Int = tasks.filter { it.isActionable() && !it.reminder && !it.unscheduled && (area == null || it.area == area) }.sumOf { t -> t.completed.count { it >= from && it <= to && it !in t.skipped } * t.minutes }
fun reschedule(task: Task, occurrence: LocalDate, target: LocalDate): List<Task> {
    require((task.occurs(occurrence) || (task.unscheduled && occurrence == task.date)) && !task.isDone(occurrence))
    if(task.unscheduled) return listOf(task.copy(date=target,unscheduled=false))
    if (target == occurrence) return listOf(task)
    return if (task.repeat == Repeat.NONE) listOf(task.copy(date = target)) else {
        val moved = task.copy(id = UUID.randomUUID().toString(), date = target, repeat = Repeat.NONE, completed = emptySet(), skipped = emptySet(), interval=1, weekdays=emptySet(), until=null, maxOccurrences=null, monthDay=null, monthWeek=null, monthWeekday=null, source=emptyMap())
        listOf(task.copy(skipped = task.skipped + occurrence), moved)
    }
}
fun suggestions(state: State, date: LocalDate): List<String> {
    val pending = tasksOn(state.tasks,date).filterNot { it.isDone(date) }
    val check = state.checkins.find { it.date == date }
    val work = pending.filter { it.area != Area.REST }.sumOf { it.minutes }
    val rest = pending.filter { it.area == Area.REST }.sumOf { it.minutes }
    return buildList {
        if (check != null && (check.energy <= 4 || check.sleep < 6)) add("Низкий запас энергии: сначала обязательные задачи, затем восстановление.")
        if (work >= 180 && rest < 30) add("В плане от трёх часов работы. Добавь хотя бы 30 минут отдыха.")
        pending.filter { it.area != Area.REST }.maxByOrNull { it.priority }?.let { add("Следующий приоритет: ${it.title}") }
        if (pending.isEmpty()) add("Нет незавершённых задач на этот день.")
        if (isEmpty()) add("План составлен. Сверь нагрузку с самочувствием.")
    }
}

internal fun hasReminderMetadata(task:Task):Boolean=runCatching{org.json.JSONObject(task.source["Правило JSON"].orEmpty()).has("secretaryReminder")}.getOrDefault(false)
