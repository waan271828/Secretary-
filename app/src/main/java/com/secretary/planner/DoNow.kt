package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime

internal data class NowTask(val task: Task, val occurrence: LocalDate, val upcoming: Boolean)

internal fun suggestedTasks(
    tasks: List<Task>, today: LocalDate, now: LocalTime, priorities: List<String>, check: Checkin? = null
): List<NowTask> {
    val choices = tasks.mapNotNull { task ->
        if (!task.suggestible()) return@mapNotNull null
        val occurrence = when {
            task.unscheduled -> task.date
            task.occurs(today) -> today
            task.repeat == Repeat.NONE && task.date < today && task.occurs(task.date) -> task.date
            else -> return@mapNotNull null
        }
        if (task.isDone(occurrence)) return@mapNotNull null
        val upcoming = !task.unscheduled && occurrence == today && task.time?.isAfter(now) == true
        NowTask(task, occurrence, upcoming)
    }
    val available = choices.filterNot { it.upcoming }
    if (available.isEmpty()) {
        return choices.sortedWith(compareBy<NowTask> { it.task.time }.thenByDescending { it.task.priority }).take(1)
    }
    val nextEvent = tasks.asSequence().filter {
        it.isActionable() && it.occurs(today) && !it.isDone(today)
    }.mapNotNull { it.time }.filter { it > now }.minOrNull()
    val gap = nextEvent?.let { (it.toSecondOfDay() - now.toSecondOfDay()) / 60 } ?: Int.MAX_VALUE
    fun rank(choice: NowTask): Int {
        val t = choice.task
        return when {
            choice.occurrence == today && !t.unscheduled && t.time != null -> 0
            (t.minutes.takeIf { it > 0 } ?: 30) > gap -> 4
            t.id in priorities -> 1
            t.unscheduled -> 3
            else -> 2
        }
    }
    return available.sortedWith(compareBy<NowTask> { rank(it) }
        .thenBy { priorities.indexOf(it.task.id).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        .thenBy { DailyPlanner.deadline(it.task) ?: LocalDate.MAX }
        .thenBy { it.task.effortPenalty(check) }
        .thenByDescending { it.task.priority }
        .thenBy { it.occurrence }
        .thenBy { it.task.time ?: LocalTime.MAX })
}
