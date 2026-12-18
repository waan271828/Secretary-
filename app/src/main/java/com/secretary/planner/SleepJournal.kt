package com.secretary.planner

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter

internal fun Long.local(zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(this).atZone(zone)
internal fun Long.clockLabel() = local().format(DateTimeFormatter.ofPattern("HH:mm"))
internal fun sleepLength(ms: Long): String {
    val minutes = ms.coerceAtLeast(0) / 60000
    return listOfNotNull(
        if (minutes >= 60) "${minutes / 60}" + tr("h","時間") else null,
        if (minutes % 60 > 0 || minutes == 0L) minutesLabel((minutes % 60).toInt()) else null
    ).joinToString(" ")
}

// Wall clock repeats follow local time. Gaps advance by the DST change, overlaps
// use the first offset so a repeated hour cannot ring the same rule twice.
internal fun nextWake(minute: Int, days: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    require(minute in 0..1439 && days in 0..127)
    val date = now.local(zone).toLocalDate()
    for (offset in 0L..7L) {
        val day = date.plusDays(offset)
        if (days != 0 && days and (1 shl (day.dayOfWeek.value - 1)) == 0) continue
        val at = day.atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        if (at > now) return at
    }
    error("No matching day")
}

internal data class RestEntry(val start: Long, val end: Long, val nap: Boolean) {
    val length get() = end - start
    fun valid(now: Long) = start > 0 && end <= now && length in 60000L..86400000L
    fun overlaps(other: RestEntry) = start < other.end && other.start < end
}
internal data class SleepLog(
    val entries: List<RestEntry> = emptyList(), val since: Long = 0, val nap: Boolean = false,
    val wake: Long = 0
) {
    fun total(day: LocalDate, naps: Boolean? = null, zone: ZoneId = ZoneId.systemDefault()) =
        entries.filter { (naps == null || it.nap == naps) && it.end.local(zone).toLocalDate() == day }.sumOf { it.length }
    fun suggestion(day: LocalDate) = total(day).takeIf { it > 0 }?.let {
        java.math.BigDecimal.valueOf(it.coerceAtMost(86400000L)).divide(java.math.BigDecimal.valueOf(3600000L),
            2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }
    fun record(value: RestEntry, now: Long, replace: RestEntry? = null): SleepLog? {
        if (!value.valid(now) || (replace != null && replace !in entries)) return null
        val keep = entries.filterNot { it == replace }
        if (keep.any { it.overlaps(value) } || (since > 0 && value.end > since)) return null
        val latest = (keep + value).sortedByDescending { it.end }
        val stamp = if (replace?.end==wake) latest.first().end else maxOf(wake,value.end)
        return copy(entries=latest,wake=stamp)
    }
    fun remove(value:RestEntry):SleepLog {
        val keep=entries.filterNot { it==value }
        return copy(entries=keep,wake=if(wake==value.end)keep.maxOfOrNull{it.end} ?: 0 else wake)
    }
    fun awakened(at: Long): SleepLog {
        if (at <= wake) return this
        val updated = copy(wake = at)
        if (since <= 0L || since >= at) return updated
        val stopped = updated.copy(since = 0, nap = false)
        return stopped.record(RestEntry(since, at, nap), at) ?: stopped
    }
}

// Sleep details remain in credential-protected local storage. Only an explicit wake
// action is queued by the lock screen, never a scheduled ring or a snooze.
internal object SleepJournal {
    private fun prefs(c: Context) = c.getSharedPreferences("sleep.journal", Context.MODE_PRIVATE)
    @Synchronized fun read(c: Context): SleepLog {
        val p = prefs(c)
        val rows = runCatching { JSONArray(p.getString("sessions","[]")) }.getOrElse { JSONArray() }
        val entries = (0 until rows.length()).mapNotNull {
            val row=rows.optJSONObject(it) ?: return@mapNotNull null
            RestEntry(row.optLong("start"),row.optLong("end"),row.optBoolean("nap"))
                .takeIf { entry -> entry.valid(Long.MAX_VALUE) }
        }
        val current = SleepLog(entries, p.getLong("since",0), p.getBoolean("nap",false), p.getLong("wake",0))
        val stamp = WakeBook.pendingWake(c)
        if (stamp <= 0) return current
        val finished = current.awakened(stamp)
        if (write(c, finished)) WakeBook.acknowledge(c,stamp)
        return finished
    }
    @Synchronized fun update(c: Context, transform: (SleepLog) -> SleepLog?): Boolean {
        val next = transform(read(c)) ?: return false
        return write(c,next)
    }
    private fun write(c: Context, log: SleepLog): Boolean {
        val rows = JSONArray()
        log.entries.forEach { rows.put(JSONObject().put("start",it.start).put("end",it.end).put("nap",it.nap)) }
        return prefs(c).edit().putString("sessions",rows.toString()).putLong("since",log.since)
            .putBoolean("nap",log.nap).putLong("wake",log.wake).commit()
    }
}
