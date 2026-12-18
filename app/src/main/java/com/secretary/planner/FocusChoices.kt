package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime

internal enum class FocusGroup {
    TODAY, OVERDUE, UNDATED, LATER, OTHER;
    fun label()=when(this){
        TODAY->tr("Today","今日")
        OVERDUE->tr("Overdue","期限超過")
        UNDATED->tr("No date","日付なし")
        LATER->tr("Upcoming","今後の予定")
        OTHER->tr("Other recurring tasks","その他の繰り返しタスク")
    }
}

internal data class FocusChoice(val task:Task,val group:FocusGroup,val date:LocalDate?)

internal fun focusChoices(tasks:List<Task>,today:LocalDate):List<FocusChoice> =
    tasks.mapNotNull{task->
        if(!task.isActionable() || task.extra.archived || task.reminder ||
            libraryCompleted(task) || task.skippedOneOff() || task.isDone(today))return@mapNotNull null
        if(task.repeat!=Repeat.NONE && task.until?.isBefore(today)==true)return@mapNotNull null
        when {
            task.unscheduled -> FocusChoice(task,FocusGroup.UNDATED,null)
            task.occurs(today) -> FocusChoice(task,FocusGroup.TODAY,today)
            task.date>today -> FocusChoice(task,FocusGroup.LATER,task.date)
            else -> {
                val missed=task.overdueOn(today)
                when {
                    missed!=null -> FocusChoice(task,FocusGroup.OVERDUE,missed)
                    task.repeat!=Repeat.NONE -> FocusChoice(task,FocusGroup.OTHER,null)
                    else -> null
                }
            }
        }
    }.sortedWith(compareBy<FocusChoice>{it.group}.thenBy{it.date}
        .thenBy{it.task.time?:LocalTime.MAX}.thenByDescending{it.task.priority})
