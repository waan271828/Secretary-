package com.secretary.planner

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WakeDeviceTest {
    @Test fun realAlarmNotificationSnoozeAndMorningHandoff() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("captureScreens")=="true")
        val c=ApplicationProvider.getApplicationContext<Context>()
        val device=UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        assumeTrue(device.executeShellCommand("getprop ro.kernel.qemu").trim()=="1" ||
            android.os.Build.MODEL.contains("sdk",true))
        val folder="/data/local/tmp/secretary-screens"
        device.executeShellCommand("mkdir -p $folder")
        device.executeShellCommand("pm grant ${c.packageName} android.permission.POST_NOTIFICATIONS")
        device.executeShellCommand("appops set ${c.packageName} SCHEDULE_EXACT_ALARM allow")
        val previousEnd=DeviceFeatures.prefs(c).getInt("workingEnd",22)
        DeviceFeatures.prefs(c).edit().putInt("workingEnd",24).putBoolean(StartupGuideState.KEY,true)
            .putString("morningShown",LocalDate.now().toString()).commit()
        fun capture(name: String) {
            SystemClock.sleep(750)
            device.executeShellCommand("screencap -p $folder/$name.png")
        }
        fun waitFor(label: String): UiObject2 =
            requireNotNull(device.wait(Until.findObject(By.text(label)),15000)){"Missing $label"}
        fun until(label:String, condition:()->Boolean) {
            val start=SystemClock.elapsedRealtime()
            while(!condition() && SystemClock.elapsedRealtime()-start<25000)SystemClock.sleep(200)
            assertTrue(label,condition())
        }
        val manager=c.getSystemService(NotificationManager::class.java)
        fun alarm():Notification?=manager.activeNotifications.firstOrNull{it.id==WAKE_NOTICE}?.notification
        fun arm() {
            val time=System.currentTimeMillis()+7500
            val rule=WakeRule(time.local().hour*60+time.local().minute,0,time)
            assertTrue("Scheduling denied",WakeBook.edit(c){WakeState(rules=listOf(rule))})
            assertEquals(time,c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime)
            until("No live alarm notification") {alarm()!=null && WakeBook.read(c).ringing==time}
            assertEquals(Notification.CATEGORY_ALARM,alarm()?.category)
        }
        assumeTrue(WakeBook.read(c).rules.isEmpty() && SleepJournal.read(c)==SleepLog())
        try {
            ActivityScenario.launch<MainActivity>(Intent(c,MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use { scenario->
                waitFor("Today")
                requireNotNull(device.wait(Until.findObject(By.desc("Sleep & alarms")),10000)).click()
                waitFor("Start night")
                waitFor("Add alarm").click()
                waitFor("Wake alarm")
                capture("alarm-editor")
                waitFor("Save").click()
                until("Alarm editor did not persist the selected time"){WakeBook.read(c).rules.singleOrNull()?.minute==420}
                waitFor("Start night")
                capture("sleep")
                waitFor("Start nap").click()
                waitFor("Cancel tracking").click()
                waitFor("Start night").click()
                waitFor("Cancel tracking")
                assertTrue(SleepJournal.read(c).since>0)
                device.pressBack()
                waitFor("Today")
                val bedtime=System.currentTimeMillis()-7*3600000L
                assertTrue(SleepJournal.update(c){SleepLog(since=bedtime)})
                arm()
                val first=WakeBook.read(c).ringing
                val snooze=alarm()!!.actions.first { it.title=="Snooze 5 min" }
                snooze.actionIntent.send()
                until("Snooze did not silence the alarm"){alarm()==null && WakeBook.read(c).snooze>first}
                assertEquals(bedtime,SleepJournal.read(c).since)
                assertEquals(0L,SleepJournal.read(c).wake)
                arm()
                if(!device.hasObject(By.text("I'm awake"))) {
                    scenario.onActivity{it.startActivity(Intent(it,WakeActivity::class.java).setAction(RING))}
                }
                waitFor("I'm awake")
                capture("wake-notification")
                // On an unlocked display the heads-up alert can cover the sunrise.
                SystemClock.sleep(6500)
                capture("wake")
                waitFor("I'm awake").click()
                waitFor("Good morning")
                waitFor("1. Check-in")
                capture("morning")
                until("Service still active"){alarm()==null}
                val log=SleepJournal.read(c)
                assertEquals(bedtime,log.entries.single().start)
                assertEquals(0L,log.since)
                assertEquals(log.wake,log.entries.single().end)
                assertTrue(log.wake>first)
                waitFor("Preview").click()
                waitFor("Apply plan")
                capture("morning-plan")
            }
        } finally {
            val state=WakeBook.read(c)
            if(state.ringing!=0L)WakeBook.finish(c,state.ringing,TIMEOUT)
            WakeBook.edit(c){WakeState()}
            SleepJournal.update(c){SleepLog()}
            DeviceFeatures.prefs(c).edit().putInt("workingEnd",previousEnd).commit()
        }
    }
}
