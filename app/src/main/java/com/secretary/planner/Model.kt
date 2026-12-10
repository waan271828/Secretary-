package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class Repeat { NONE, DAILY, WEEKLY, MONTHLY }
enum class Area(val label: String) { STUDY("Учёба"), JAPANESE("Японский"), PROJECT("Проекты"), JAPAN("Переезд"), REST("Отдых"), OTHER("Другое") }
data class Task(val id: String = UUID.randomUUID().toString(), val title: String, val english: String = "", val date: LocalDate, val time: LocalTime? = null, val minutes: Int = 30, val area: Area = Area.OTHER, val repeat: Repeat = Repeat.NONE, val priority: Int = 2, val completed: Set<LocalDate> = emptySet(), val skipped: Set<LocalDate> = emptySet()) {
    fun occurs(day: LocalDate): Boolean {
        if (day < date || day in skipped) return false
        return when (repeat) {
            Repeat.NONE -> day == date
            Repeat.DAILY -> true
            Repeat.WEEKLY -> ChronoUnit.DAYS.between(date, day) % 7 == 0L
            Repeat.MONTHLY -> day.dayOfMonth == minOf(date.dayOfMonth, day.lengthOfMonth())
        }
    }
    fun isDone(day: LocalDate) = day in completed
    fun toggle(day: LocalDate): Task = if (!occurs(day)) this else copy(completed = if (isDone(day)) completed - day else completed + day)
}
data class Goal(val id: String = UUID.randomUUID().toString(), val title: String, val target: Int, val area: Area, val start: LocalDate = LocalDate.now())
data class Checkin(val date: LocalDate, val energy: Int, val motivation: Int, val sleep: Double, val notes: String)
data class State(val tasks: List<Task> = emptyList(), val goals: List<Goal> = emptyList(), val checkins: List<Checkin> = emptyList())
fun tasksOn(tasks: List<Task>, day: LocalDate) = tasks.filter { it.occurs(day) }.sortedWith(compareBy<Task> { it.isDone(day) }.thenBy { it.time ?: LocalTime.MAX }.thenByDescending { it.priority })
fun completedMinutes(tasks: List<Task>, from: LocalDate, to: LocalDate, area: Area? = null): Int = tasks.filter { area == null || it.area == area }.sumOf { t -> t.completed.count { it >= from && it <= to && it !in t.skipped } * t.minutes }
fun reschedule(task: Task, occurrence: LocalDate, target: LocalDate): List<Task> {
    require(task.occurs(occurrence) && !task.isDone(occurrence))
    if (target == occurrence) return listOf(task)
    return if (task.repeat == Repeat.NONE) listOf(task.copy(date = target)) else {
        val moved = task.copy(id = UUID.randomUUID().toString(), date = target, repeat = Repeat.NONE, completed = emptySet(), skipped = emptySet())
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
