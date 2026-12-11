package com.secretary.planner

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class ScreenReviewTest {
    @Test fun reviewDailyScreensOnCleanEmulator() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("captureScreens") == "true")
        val context: Context = ApplicationProvider.getApplicationContext()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val folder = File(context.getExternalFilesDir(null), "screens").apply { mkdirs() }
        val store = Store(context)
        val original = store.load()
        val today = LocalDate.now()
        val tasks = listOf(
            Task(title="Review calculus notes", date=today, time=LocalTime.of(9,30), minutes=45, area=Area.STUDY),
            Task(title="Japanese conversation", date=today, time=LocalTime.of(12,0), minutes=60, area=Area.JAPANESE),
            Task(title="Outline the design proposal", date=today, priority=3, minutes=50, area=Area.PROJECT),
            Task(title="Take a walk", date=today, area=Area.REST, minutes=20),
            Task(title="Return library books", date=today.minusDays(1)),
            Task(title="Buy a notebook", date=today, unscheduled=true),
            Task(title="Morning reading", date=today, completed=setOf(today))
        )
        val seeded = requireNotNull(store.updateInactive(original, State(tasks=tasks)))
        fun picture(name: String) {
            device.waitForIdle(2000)
            assertTrue(device.takeScreenshot(File(folder, "$name.png")))
        }
        fun tab(label: String) {
            requireNotNull(device.wait(Until.findObject(By.text(label)), 10_000)) { "Missing $label" }.click()
        }
        try {
            val launch = Intent(context,MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<MainActivity>(launch).use {
                assertTrue(device.wait(Until.hasObject(By.text("More")), 15_000))
                picture("today")
                tab("Calendar")
                picture("calendar")
                tab("Focus")
                picture("focus")
                tab("More")
                picture("more")
                tab("Task library")
                picture("library")
            }
        } finally {
            assertNotNull(store.updateInactive(seeded,original))
        }
    }
}
