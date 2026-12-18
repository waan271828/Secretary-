package com.secretary.planner

import java.time.LocalDate
import org.json.JSONObject

data class TaskDetails(
    val habit: Boolean = false,
    val description: String = "",
    val difficulty: Int = 0,
    val category: String = "",
    val exclude: Boolean = false,
    val offlineDescription: Boolean = false,
    val offlineMinutes: Boolean = false,
    val offlineDifficulty: Boolean = false,
    val extra: Extras = Extras()
) {
    fun json() = JSONObject().put("habit",habit).also { if(extra!=Extras())it.put("extra",extra.json()) }.put("description",description)
        .put("difficulty",difficulty).put("category",category).put("exclude",exclude)
        .put("offlineDescription",offlineDescription).put("offlineMinutes",offlineMinutes)
        .put("offlineDifficulty",offlineDifficulty)

    companion object {
        fun read(o: JSONObject?) = if (o==null) TaskDetails() else TaskDetails(
            o.optBoolean("habit"),o.optString("description"),o.optInt("difficulty").coerceIn(0,3),
            o.optString("category"),o.optBoolean("exclude"),o.optBoolean("offlineDescription"),
            o.optBoolean("offlineMinutes"),o.optBoolean("offlineDifficulty"),Extras.read(o.optJSONObject("extra")))
    }
}

internal fun Task.dailyHabit() = details.habit && repeat==Repeat.DAILY && interval==1 && !reminder && !unscheduled

internal data class Streak(val current:Int, val best:Int)

internal fun Task.streak(today: LocalDate): Streak {
    var best = 0
    var run = 0
    var last: LocalDate? = null
    for (day in completed.filter { it<=today && occurs(it) }.sorted()) {
        run = if (last?.plusDays(1)==day) run+1 else 1
        last = day
        best = maxOf(best,run)
    }
    return Streak(if (last==today || last==today.minusDays(1)) run else 0,best)
}

private val occasion = Regex(
    """(?iu)(?:\b(?:birthdays?|bday|anniversary|anniversaire|cumpleaños|aniversário|д[. ]?р|ден[ья] рождения|день рожд[.]?|годовщина)\b|誕生日|生日|記念日|纪念日|🎂)"""
)

internal fun Task.suggestible() = isActionable() && !reminder && area!=Area.REST &&
    !details.exclude && !extra.archived && !skippedOneOff() && extra.waiting.isBlank() && !occasion.containsMatchIn(title)

internal fun Checkin.capacity(): Int {
    val strain = listOf(sleep<6, motivation<=3, (concentration?:6)<=3, stress>=8).count { it }
    return when {
        strain>=2 || sleep<4 -> minOf(energy,3)
        strain==1 -> minOf(energy,5)
        else -> energy
    }
}

internal fun Task.planningEffort(): Int =
    details.difficulty.takeIf { it > 0 } ?: when {
        minutes>=60 -> 3
        minutes in 1..15 -> 1
        else -> 2
    }

internal fun Task.effortPenalty(check: Checkin?): Int =
    if (check == null || check.capacity() > 5) 0 else planningEffort() - 1

internal fun Task.categoryLabel() = details.category.ifBlank { area.display() }
