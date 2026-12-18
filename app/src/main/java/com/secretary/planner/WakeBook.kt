package com.secretary.planner

import android.app.*
import android.content.*
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.time.ZoneId

internal data class WakeRule(
    val minute: Int, val days: Int, val next: Long,
    val id: String = UUID.randomUUID().toString(), val nap: Boolean = false
) {
    fun after(now: Long, zone: ZoneId) = if (days == 0) copy(next=0) else copy(next=nextWake(minute,days,now,zone))
}

internal data class WakeState(
    val rules: List<WakeRule> = emptyList(), val snooze: Long = 0, val ringing: Long = 0,
    val missed: Long = 0, val wake: Long = 0, val testAt: Long = 0
) {
    val next get() = (rules.map { it.next } + snooze).filter { it > 0 }.minOrNull() ?: 0L
    // Test alarms share the single snooze slot. Never replace a pending wake-up.
    fun canTest(now: Long) = ringing == 0L && snooze == 0L && (next == 0L || next > now + 30000)
    fun due(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): WakeState {
        if (at <= 0 || at != next || now < at) return this
        val stale = now - at >= RING_MS
        // On reboot, skip only expired events. A second alarm may still be
        // inside its delivery window even when the earliest one was missed.
        val cutoff = if (stale) now - RING_MS else now
        // A delayed broadcast can cover both a test and a real alarm.
        val realDue = rules.any { it.next in 1..cutoff && (!it.nap || it.next != testAt) } ||
            (snooze in 1..cutoff && snooze != testAt)
        val testing = at == testAt && !realDue
        return copy(
            testAt = if (testAt <= cutoff && (stale || !testing)) 0 else testAt,
            rules = rules.filterNot { it.nap && it.next in 1..cutoff }.map {
                if (it.next in 1..cutoff) it.after(cutoff,zone) else it
            },
            snooze = if (snooze <= cutoff) 0 else snooze,
            ringing = if (stale) ringing else at,
            missed = if (testing) missed else if (stale) at else 0
        )
    }
    fun action(token: Long, command: String, now: Long): WakeState {
        if (token == 0L || ringing != token) return this
        return when (command) {
            AWAKE -> if (token == testAt) copy(ringing=0,testAt=0)
                else copy(ringing=0,wake=now,snooze=0,testAt=0)
            SNOOZE -> copy(ringing=0,snooze=now + 300000,testAt=if(token==testAt) now+300000 else 0)
            TIMEOUT -> copy(ringing=0,missed=if(token==testAt) missed else token,
                testAt=if(testAt==snooze) testAt else 0)
            else -> this
        }
    }
}
internal const val RING_MS = 600000L
internal const val AWAKE = "wake.awake"
internal const val SNOOZE = "wake.snooze"
internal const val TIMEOUT = "wake.timeout"
internal const val RING = "wake.ring"
internal const val WAKE_CHANNEL = "secretary.wake.v1"
internal const val WAKE_NOTICE = 7102

/** One explicit, immutable pending intent for the earliest event. Direct-boot storage
 * contains clock rules and ephemeral tokens, never tasks, notes or sleep history. */
internal object WakeBook {
    fun prefs(c: Context) = c.createDeviceProtectedStorageContext().getSharedPreferences("clock.v1",0)
    fun pendingWake(c: Context) = prefs(c).getLong("wake",0)
    @Synchronized fun acknowledge(c: Context, token: Long) {
        if (pendingWake(c)==token) prefs(c).edit().remove("wake").apply()
    }
    fun channel(c: Context): NotificationChannel {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.getNotificationChannel(WAKE_CHANNEL)?.let { return it }
        val channel = NotificationChannel(WAKE_CHANNEL, "Secretary · Alarms", NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(null,null) // Playback is owned by the ringing service.
        channel.enableVibration(false)
        channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        manager.createNotificationChannel(channel)
        return channel
    }
    fun ready(c: Context) = DeviceFeatures.exact(c) && DeviceFeatures.allowed(c) &&
        channel(c).importance >= NotificationManager.IMPORTANCE_HIGH
    fun full(c: Context) = Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    @Synchronized fun read(c: Context): WakeState {
        val p = prefs(c)
        val array = runCatching { JSONArray(p.getString("rules","[]")) }.getOrElse { JSONArray() }
        val rules = (0 until array.length()).mapNotNull { i ->
            val o=array.optJSONObject(i) ?: return@mapNotNull null
            val minute=o.optInt("time",-1)
            val days=o.optInt("days",-1)
            val id=o.optString("id")
            if(minute !in 0..1439 || days !in 0..127 || id.isBlank())return@mapNotNull null
            WakeRule(minute,days,o.optLong("next").coerceAtLeast(0),id,o.optBoolean("nap"))
        }
        return WakeState(rules,p.getLong("snooze",0),p.getLong("ringing",0),p.getLong("missed",0),pendingWake(c),p.getLong("testAt",0))
    }

    private fun save(c: Context, state: WakeState): Boolean {
        val array = JSONArray()
        state.rules.forEach {
            array.put(JSONObject().put("time",it.minute).put("days",it.days).put("id",it.id)
                .put("next",it.next).put("nap",it.nap))
        }
        return prefs(c).edit().putString("rules",array.toString()).putLong("snooze",state.snooze)
            .putLong("testAt",state.testAt).putLong("ringing",state.ringing).putLong("missed",state.missed).putLong("wake",state.wake).commit()
    }
    fun route(c: Context, name: String) = Intent(c,MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra("secretary_screen",name)
    fun operation(c: Context, op: String, token: Long): PendingIntent {
        val i = Intent(c,WakeReceiver::class.java).setAction(op).setData(Uri.parse("secretary://wake/$op/$token"))
        return PendingIntent.getBroadcast(c, 7100,i,PendingIntent.FLAG_IMMUTABLE)
    }
    private fun schedule(c: Context, at: Long): Boolean {
        if (at == 0L) return true
        if (!ready(c)) return false
        val show = PendingIntent.getActivity(c,7101,route(c,"sleep"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return runCatching {
            c.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(at,show),operation(c,RING,at))
        }.isSuccess
    }
    private fun cancel(c: Context, at: Long) {
        if (at > 0) c.getSystemService(AlarmManager::class.java).cancel(operation(c,RING,at))
    }
    @Synchronized fun edit(c: Context, change: (WakeState)->WakeState): Boolean {
        val before = read(c)
        val after = change(before)
        if (after.rules == before.rules && after.snooze == before.snooze) return save(c,after)
        // Allow users to remove alarms while access is disabled.
        val adding = after.rules.any { it.next > 0 && it !in before.rules }
        if (!schedule(c,after.next) && (adding || ready(c))) return false
        if (!save(c,after)) {
            if (before.next != after.next) cancel(c,after.next)
            schedule(c,before.next)
            return false
        }
        if (before.next != after.next) cancel(c,before.next)
        return true
    }

    @Synchronized fun refresh(c: Context, changeZone: Boolean = false) {
        val now = System.currentTimeMillis()
        val state = read(c)
        var next = state
        if (next.ringing > 0 && now - next.ringing !in 0 until RING_MS) next = next.action(next.ringing,TIMEOUT,now)
        if (changeZone) next = next.copy(rules=next.rules.map {
            if (it.next==0L || it.nap) it else it.copy(next=nextWake(it.minute,it.days,now))
        })
        if (next.next in 1..now && now-next.next >= RING_MS) next = next.due(next.next,now)
        if (next != state) save(c,next)
        if (next.next != state.next) cancel(c,state.next)
        if (next.next > 0) schedule(c,next.next)
    }

    @Synchronized fun fire(c: Context, token: Long) {
        val state = read(c)
        val next = state.due(token,System.currentTimeMillis())
        if (next == state) {
            if (token == state.next) schedule(c,token)
            return
        }
        save(c,next)
        schedule(c,next.next)
        if (next.ringing != token) return
        try {
            c.startForegroundService(Intent(c,WakeService::class.java).putExtra("ring",token))
        } catch (failure: RuntimeException) {
            // A foreground-service restriction must never leave a fake active alarm.
            finish(c,token,TIMEOUT)
        }
    }
    @Synchronized fun finish(c: Context, token: Long, command: String): Boolean {
        val state = read(c)
        val after = state.action(token,command,System.currentTimeMillis())
        if (state == after) return false
        if (after.next != state.next && !schedule(c,after.next) && command == SNOOZE) return false
        if (!save(c,after)) return false
        if (after.next != state.next) cancel(c,state.next)
        c.stopService(Intent(c,WakeService::class.java))
        return true
    }
}

class WakeReceiver: BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val token = i.data?.lastPathSegment?.toLongOrNull() ?: 0
        when (val action = i.action) {
            RING -> WakeBook.fire(c,token)
            SNOOZE, AWAKE -> WakeBook.finish(c,token,action)
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> WakeBook.refresh(c,action == Intent.ACTION_TIMEZONE_CHANGED)
        }
    }
}
