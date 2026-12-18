package com.secretary.planner

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek

// Find the latest calendar slot before checking exceptions. A skipped or completed
// slot closes the previous period too. Never scan the entire history of a habit.
private fun Task.latestSlot(day:LocalDate):LocalDate? {
    val step=interval.coerceAtLeast(1).toLong()
    return when(repeat){
        Repeat.NONE -> date
        Repeat.DAILY -> day.minusDays(ChronoUnit.DAYS.between(date,day)%step)
        Repeat.WEEKLY -> {
            val monday=day.minusDays(day.dayOfWeek.value-1L)
            val first=date.minusDays(date.dayOfWeek.value-1L)
            val week=monday.minusWeeks(ChronoUnit.WEEKS.between(first,monday)%step)
            val selected=weekdays.ifEmpty{setOf(date.dayOfWeek.value)}.filter{it in 1..7}
            val last=selected.maxOrNull()?:return null
            selected.map{week.plusDays(it-1L)}.filter{it<=day}.maxOrNull()
                ?:week.minusWeeks(step).plusDays(last-1L)
        }
        Repeat.MONTHLY -> {
            val start=YearMonth.from(date)
            var month=YearMonth.from(day)
            month=month.minusMonths(ChronoUnit.MONTHS.between(start,month)%step)
            // The Gregorian weekday pattern repeats after 400 years.
            repeat(4800){
                if(month<start)return null
                val slot=when {
                    monthWeek!=null && monthWeekday!=null -> {
                        if(monthWeekday !in 1..7 || monthWeek !in setOf(-1,1,2,3,4,5))return null
                        month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(monthWeek,DayOfWeek.of(monthWeekday)))
                    }
                    monthDay == -1 -> month.atEndOfMonth()
                    else -> month.atDay((monthDay?:date.dayOfMonth).coerceIn(1,month.lengthOfMonth()))
                }
                if(slot<=day && YearMonth.from(slot)==month)return slot
                month=month.minusMonths(step)
            }
            null
        }
        Repeat.YEARLY -> {
            val years=(day.year-date.year)/step*step
            date.plusYears(years).takeIf{it<=day}?:date.plusYears(years-step)
        }
    }
}

internal fun Task.overdueOn(day:LocalDate,recent:LocalDate?=null):LocalDate? {
    if(unscheduled || day<=date || extra.archived || !isActionable())return null
    if(repeat!=Repeat.NONE && (reminder || until?.isBefore(day)==true))return null
    val slot=latestSlot(day)?:return null
    return slot.takeIf{it<day && occurs(it) && (!isDone(it)||recent==it)}
}

private val homeworkTitle=Regex("""(?i)\b(homework|assignments?|coursework|hw|домашн\p{L}* задан\p{L}*|дз)\b|宿題|課題|作业|作業""")

internal fun isHomework(title:String,list:String?)=list=="宿題" || homeworkTitle.containsMatchIn(title)

internal fun Task.preparationDay():LocalDate? {
    if(!isActionable() || reminder || repeat!=Repeat.NONE || completed.isNotEmpty() || extra.archived)return null
    if(!isHomework(title,listName()))return null
    return DailyPlanner.deadline(this)?.minusDays(1)
}

internal fun Task.prepareHomework(today:LocalDate):Task {
    val prep=preparationDay()?:return this
    if(prep<today || (!unscheduled && date<=prep))return this
    return copy(date=prep,unscheduled=false)
}

// Only flexible work is passed here. An earlier explicit date still wins.
internal fun Task.planningStart(start:LocalDate):LocalDate {
    val prep=preparationDay()
    if(unscheduled)return prep?:start
    return if(prep!=null && prep>=start)minOf(date,prep) else date
}
