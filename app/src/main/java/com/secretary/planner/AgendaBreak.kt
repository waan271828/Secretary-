package com.secretary.planner

import java.time.LocalDate

internal data class AgendaBreak(val remaining: List<Task>, val completed: List<Task>) {
    val ready get() = remaining.isEmpty()
    val minutes get() = if ((completed + remaining).any { it.planningEffort() == 3 }) 20 else 10

    companion object {
        fun next(agenda: List<Task>, day: LocalDate, acknowledged: Set<String>): AgendaBreak? {
            val (completed, pending) = agenda.filter { it.suggestible() && it.occurs(day) }
                .partition { it.isDone(day) }
            val workSinceBreak = completed.filterNot { it.id in acknowledged }
            if (workSinceBreak.isEmpty() && pending.isEmpty()) return null

            val remaining = mutableListOf<Task>()
            for (task in pending) {
                if (dueBefore(workSinceBreak + remaining, task)) break
                remaining.add(task)
            }
            return AgendaBreak(remaining, workSinceBreak)
        }

        fun dueBefore(group: List<Task>, next: Task): Boolean =
            group.size >= 2 || (group.isNotEmpty() &&
                (group.first().planningEffort() == 3 || next.planningEffort() == 3))
    }
}

// Older daily plans created one Rest task for every reserved gap.
internal fun State.legacyPlannerBreakIds(): Set<String> {
    val rests = tasks.filter { it.area == Area.REST && !it.reminder }.associateBy { it.id }
    if (rests.isEmpty()) return emptySet()
    return taskAudit.asSequence().filter { entry ->
        val rest = rests[entry.id]
        rest != null && entry.origin == "Daily plan" && entry.before == null &&
            entry.after?.startsWith(rest.title + " · ") == true
    }.map { it.id }.toSet()
}
