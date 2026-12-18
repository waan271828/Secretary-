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
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class ScreenReviewTest {
    @Test fun reviewDailyScreensOnCleanEmulator() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("captureScreens") == "true")
        val context: Context = ApplicationProvider.getApplicationContext()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val folder = "/data/local/tmp/secretary-screens"
        device.executeShellCommand("mkdir -p $folder")
        val store = Store(context)
        val original = store.load()
        val today = LocalDate.now()
        DeviceFeatures.prefs(context).edit().putBoolean(StartupGuideState.KEY, true).putString("morningShown",today.toString()).commit()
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
            // Screen readers can see the destination before the theme and
            // navigation animations finish drawing on a software renderer.
            android.os.SystemClock.sleep(if (name.startsWith("palette-") || name.startsWith("today-")) 410 else 850)
            assertEquals("", device.executeShellCommand("screencap -p $folder/$name.png").trim())
        }
        fun tab(label: String) {
            requireNotNull(device.wait(Until.findObject(By.text(label)), 10_000)) { "Missing $label" }.click()
        }
        fun icon(label: String) {
            requireNotNull(device.wait(Until.findObject(By.desc(label)), 10_000)) { "Missing $label" }.click()
        }
        fun expect(label: String) {
            assertTrue("Missing $label", device.wait(Until.hasObject(By.text(label)), 12_000))
        }
        try {
            val launch = Intent(context,MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<MainActivity>(launch).use { scenario ->
                assertTrue(device.wait(Until.hasObject(By.text("More")), 15_000))
                picture("today")
                fun topTitle(): String = tasks.flatMap { task ->
                    device.findObjects(By.text(task.title)).map { it.visibleBounds.top to task.title }
                }.minByOrNull { it.first }!!.second
                val first = topTitle()
                icon("Suggest another task")
                device.waitForIdle()
                assertNotEquals(first,topTitle())
                icon("Statistics")
                assertTrue(device.wait(Until.hasObject(By.text("7 days")), 10_000))
                device.pressBack()
                expect("Quick add")
                tab("Calendar")
                expect(agendaDate(today))
                picture("calendar")
                icon("Next month")
                expect(agendaDate(today.plusMonths(1)))
                device.pressBack()
                expect("Start focus")
                tab("Focus")
                expect("Focus timer")
                picture("focus")
                icon("Play")
                icon("Pause")
                icon("Reset")
                icon("Full screen")
                assertTrue(device.wait(Until.hasObject(By.desc("Play")),10000))
                assertFalse(device.hasObject(By.desc("Rotate display")))
                // On a fresh emulator Android covers the top of the first
                // immersive window with its own system navigation tutorial.
                device.wait(Until.findObject(By.text("Got it")), 5000)?.let {
                    it.click()
                    assertTrue(device.wait(Until.gone(By.text("Got it")),5000))
                }
                picture("ambient")
                if(android.os.Build.HARDWARE=="ranchu"){
                    try {
                        device.setOrientationLeft()
                        device.waitForIdle()
                        assertTrue(device.wait(Until.hasObject(By.desc("Play")),10000))
                        picture("ambient-wide")
                        assertTrue(device.displayWidth>device.displayHeight)
                    } finally {
                        device.setOrientationNatural()
                        device.waitForIdle()
                        device.unfreezeRotation()
                    }
                }
                picture("ambient-return")
                assertTrue(device.displayHeight>device.displayWidth)
                icon("Close")
                expect("Focus timer")
                tab("Stopwatch")
                tab("Choose task")
                tab("Review calculus notes")
                expect("Review calculus notes")
                picture("stopwatch")
                icon("Full screen")
                expect("00:00:00")
                expect("Review calculus notes")
                picture("ambient-stopwatch")
                icon("Close")
                expect("Choose task")
                expect("Review calculus notes")
                tab("AI")
                expect("Connect ChatGPT to chat")
                picture("assistant")
                scenario.onActivity { appTheme="dark" }
                picture("assistant-dark")
                scenario.onActivity { appTheme="system" }
                tab("More")
                expect("Workspace")
                picture("more")
                tab("Task library")
                expect("Active")
                picture("library")
                tab("All")
                requireNotNull(device.wait(Until.findObject(By.text("Return library books")), 10_000)).longClick()
                tab("View in calendar")
                assertTrue(device.wait(Until.hasObject(By.desc("Next month")), 10_000))
                device.pressBack()
                expect("Active")
                expect("7 / 7")
                icon("Back")
                expect("Workspace")
                device.pressBack()
                expect("Quick add")
                icon("Add task")
                val draft = "A draft in progress"
                requireNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText")),10_000)).text=draft
                expect(draft)
                scenario.recreate()
                expect(draft)
                picture("editor")
                scenario.onActivity { activity ->
                    activity.startActivity(Intent(activity,MainActivity::class.java)
                        .putExtra("secretary_screen","progress"))
                }
                icon("Close")
                tab("Keep editing")
                expect(draft)
                icon("Close")
                tab("Discard")
                expect("7 days")
                device.pressBack()
                expect("Quick add")
                scenario.onActivity { appTheme="dark" }
                picture("today-dark")
                val savedAccent=accentChoice
                val savedDynamic=dynamicPalette
                for(palette in secretaryPalettes) {
                    for(mode in listOf("light","dark")) {
                        scenario.onActivity { dynamicPalette=false; accentChoice=palette.id; appTheme=mode }
                        expect("Quick add")
                        picture("palette-"+palette.id+"-"+mode)
                    }
                }
                scenario.onActivity { appTheme="system"; dynamicPalette=savedDynamic; accentChoice=savedAccent }
                val selected = topTitle()
                tab("Done")
                expect("Undo")
                assertNotEquals(selected,topTitle())
                tab("Undo")
                assertTrue(device.wait(Until.gone(By.text("Undo")), 10_000))
                device.waitForIdle()
                assertEquals(selected,topTitle())
                for ((language,label) in mapOf("ja" to "今日","ru" to "Сегодня","zh-Hans" to "今天","zh-Hant" to "今天",
                    "fr" to "Aujourd’hui","es" to "Hoy","pt" to "Hoje")) {
                    scenario.onActivity { appLanguage=language }
                    expect(label)
                    val addLabel=localized(language,"Add task","タスクを追加")
                    picture("today-$language")
                    if (!device.wait(Until.hasObject(By.desc(addLabel)),10000)) {
                        val nodes=device.findObjects(By.descContains("")).map{it.contentDescription}
                        fail("Missing $addLabel after switching to $language. Descriptions $nodes")
                    }
                }
                scenario.onActivity { appLanguage="en" }
                expect("Today")
                expect("Quick add")
                icon("Add task")
                requireNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText")),10_000)).text="Shower"
                tab("Habit")
                picture("habit")
                tab("Save")
                assertTrue(device.wait(Until.gone(By.text("New item")),10_000))
                expect("Quick add")
                val saved=store.load().tasks.single { it.title=="Shower" }
                assertTrue(saved.dailyHabit())
                assertEquals(10,saved.minutes)
                assertTrue(saved.details.description.isNotBlank())
                assertFalse(device.hasObject(By.text(saved.details.description)))
                icon("Settings")
                expect("Planning & focus")
                assertFalse(device.hasObject(By.text("Task categories")))
                tab("Appearance & language")
                expect("Appearance")
                assertFalse(device.hasObject(By.textContains("Ocean glass")))
                picture("appearance")
                val mid=device.displayWidth/2
                val h=device.displayHeight
                // Move slowly enough that inertia cannot carry the first
                // palette rows past the top of the small test device.
                device.swipe(mid,h*3/4,mid,h*2/5,105)
                picture("appearance-picker")
                tab("Sunrise")
                expect("Touch feedback")
                tab("Essential")
                assertEquals("Essential",DeviceFeatures.prefs(context).getString("touchFeedback",null))
                picture("appearance-sunrise")
                tab("Full")
                assertEquals("Full",DeviceFeatures.prefs(context).getString("touchFeedback",null))
                assertEquals("sunrise",DeviceFeatures.prefs(context).getString("accent",null))
                scenario.onActivity { appTheme="dark" }
                picture("appearance-dark")
                scenario.onActivity { appTheme="system"; dynamicPalette=savedDynamic; accentChoice=savedAccent }
                icon("Back")
                tab("Planning & focus")
                expect("Add category")
                expect("Planning & focus")
                picture("categories")
                icon("Rename")
                assertTrue(device.wait(Until.hasObject(By.desc("Move down")),10_000))
                picture("inline-edit")
                requireNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText")),10_000)).text="University"
                icon("Save")
                expect("University")
                tab("Add category")
                assertTrue(device.wait(Until.hasObject(By.desc("Save")),10_000))
                requireNotNull(device.wait(Until.findObject(By.clazz("android.widget.EditText")),10_000)).text="Errands"
                icon("Save")
                assertTrue(device.wait(Until.gone(By.desc("Save")),10_000))
                device.waitForIdle()
                val options=requireNotNull(store.load().taskCategories)
                assertEquals("University",options.first().label())
                assertEquals("Errands",options.last().label())
                icon("Back")
                expect("Settings")
                assertFalse(device.hasObject(By.text("Task categories")))
            }
        } finally {
            val restored = store.load()
            assertNotNull(store.updateInactive(restored,original))
            assertEquals(seeded.tasks, restored.tasks.filterNot{it.title=="Shower"})
        }
    }

    @Test fun tallAgendaScrollsBeneathStationaryControls() {
        // Only resize the dedicated disposable screenshot emulator.
        assumeTrue(InstrumentationRegistry.getArguments().getString("captureScreens") == "true")
        assumeTrue(android.os.Build.HARDWARE == "ranchu")
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val context: Context = ApplicationProvider.getApplicationContext()
        val folder = "/data/local/tmp/secretary-screens"
        device.executeShellCommand("mkdir -p $folder")
        val previous = Regex("Override size: ([0-9]+x[0-9]+)")
            .find(device.executeShellCommand("wm size"))?.groupValues?.get(1) ?: "reset"
        val store = Store(context)
        val original = store.load()
        val today = LocalDate.now()
        val prefs = DeviceFeatures.prefs(context)
        val names = listOf("Prepare a short presentation for the seminar", "Review lecture notes",
            "Pick up library books", "Write a project outline", "Practice Japanese",
            "Read the next chapter", "Email the study group", "Take a walk",
            "Update the calendar", "Call the library", "Pack for tomorrow", "Review the day")
        val tasks = names.mapIndexed { i, title ->
            Task(title=title, date=today, time=LocalTime.of(8+i, 0), minutes=40)
        }
        prefs.edit().putBoolean(StartupGuideState.KEY,true).putString("morningShown",today.toString()).commit()
        requireNotNull(store.updateInactive(original,State(tasks=tasks)))
        fun bounds(label:String) =
            requireNotNull(device.wait(Until.findObject(By.text(label)), 12_000)) { label }.visibleBounds
        try {
            val density = context.resources.displayMetrics.density
            device.executeShellCommand("wm size " + (412*density).toInt() + "x" + (916*density).toInt())
            device.waitForIdle()
            val launch = Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<MainActivity>(launch).use {
                bounds("Start focus")
                device.waitForIdle()
                val focus = bounds("Start focus")
                val dock = bounds("More")
                fun capture(name:String) {
                    device.waitForIdle()
                    assertEquals("", device.executeShellCommand("screencap -p $folder/$name.png").trim())
                }
                // Quick add stays in the accessibility tree while it scrolls
                // under the floating task. Measure a row visible on both sides.
                val initialRow = bounds(names[1])
                capture("tall-before")
                val x = device.displayWidth/2
                val height = device.displayHeight
                device.swipe(x, height*3/4, x, height*9/20, 65)
                device.waitForIdle()
                capture("tall-scroll")
                assertEquals(focus, bounds("Start focus"))
                assertEquals(dock, bounds("More"))
                val moved = initialRow.centerY() - bounds(names[1]).centerY()
                assertTrue("Expected upward agenda movement, got $moved px", moved > height/6)
            }
        } finally {
            device.executeShellCommand("wm size $previous")
            device.waitForIdle()
            assertNotNull(store.updateInactive(store.load(), original))
        }
    }
}
