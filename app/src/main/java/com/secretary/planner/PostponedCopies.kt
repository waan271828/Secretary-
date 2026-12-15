package com.secretary.planner

private fun Task.matchesSeries(series:Task):Boolean =
    repeat==Repeat.NONE && series.repeat!=Repeat.NONE && !unscheduled &&
        completed.isEmpty() && !extra.archived && title==series.title && english==series.english &&
        listName()==series.listName() && minutes==series.minutes && area==series.area &&
        priority==series.priority && reminder==series.reminder &&
        details.copy(habit=false,extra=extra.copy(moves=0,postponedFrom="")) ==
        series.details.copy(habit=false,extra=series.extra.copy(moves=0,postponedFrom=""))

internal fun Task.postponedDuplicateOf(series:Task):Boolean {
    if(!series.occurs(date) || !matchesSeries(series))return false
    if(extra.postponedFrom.isNotEmpty())return extra.postponedFrom==series.id
    // Earlier versions left no parent ID. Only suggest cleanup for matching
    // postponed copies with a skipped occurrence near the destination.
    return extra.moves>0 && time==series.time &&
        series.skipped.any{it<date && it>=date.minusDays(7)}
}

internal fun State.canMergePostponedCopy(before:Task,moved:Task):Boolean {
    if(moved.id!=before.id || moved.date==before.date || moved.extra.postponedFrom.isEmpty())return false
    if(goals.any{before.id in it.taskIds} || tasks.any{it.extra.dependency==before.id})return false
    val series=tasks.find{it.id==moved.extra.postponedFrom}?:return false
    return moved.postponedDuplicateOf(series)
}

internal fun State.replaceScheduledTask(before:Task,changes:List<Task>):State {
    val moved=changes.singleOrNull()
    if(moved!=null && canMergePostponedCopy(before,moved))return removeTask(before)
    return copy(tasks=tasks.flatMap{if(it.id==before.id)changes else listOf(it)})
}
