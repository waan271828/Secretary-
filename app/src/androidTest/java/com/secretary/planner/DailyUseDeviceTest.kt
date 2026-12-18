package com.secretary.planner

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DailyUseDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun failedWriteSurvivesActivityRecreationUntilRetry() {
        val directory = File(context.cacheDir, UUID.randomUUID().toString())
        val isolated = object : ContextWrapper(context) {
            override fun getFilesDir(): File = directory
        }
        val edit = State(tasks=listOf(Task(title="Draft", date=LocalDate.now())))
        try {
            // A regular file in place of the directory blocks opening the planner database.
            directory.writeText("blocked")
            Store(isolated).saveAsync(edit) {}
            val reopened = Store(isolated)
            assertEquals(Store.Snapshot(edit, unsaved=true), reopened.openPlanner())
            assertNull(reopened.updateInactive(State(),State()))
            assertTrue(directory.delete())
            assertTrue(directory.mkdir())
            reopened.saveAsync(edit) {}
            assertEquals(Store.Snapshot(edit), Store(isolated).openPlanner())
            assertEquals(edit, reopened.load())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun restoredTimerRecordsAnExpiredFocusSessionOnlyOnce() {
        val prefs = context.getSharedPreferences("secretary-focus", Context.MODE_PRIVATE)
        val end = System.currentTimeMillis() - 2_000L
        val taskId = UUID.randomUUID().toString()
        val date = java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        prefs.edit().putString("phase", "FOCUS").putInt("focus", 25)
            .putLong("end", end).putString("task", taskId).apply()
        FocusTimer(context).tick()
        val restored = FocusTimer(context)
        restored.tick()
        // A pending review opens a modal on the next activity launch.
        restored.acknowledge()
        assertFalse(restored.running)
        assertEquals(Phase.SHORT, restored.phase)
        assertEquals(25, restored.taskMinutes(date, taskId))
        assertEquals(1, restored.records().count { it.taskId == taskId })
    }

    @Test fun successiveBackgroundWritesUseThePersistedAuditAndRejectStaleState() {
        val directory = File(context.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : ContextWrapper(context) {
            override fun getFilesDir(): File = directory
        }
        try {
            val store = Store(isolated)
            val task = Task(title = "Read", date = LocalDate.now())
            val first = store.updateInactive(State(), State(tasks = listOf(task)))!!
            assertEquals(1, first.taskAudit.size)
            val completed = first.copy(tasks = listOf(task.toggle(task.date)))
            val second = store.updateInactive(first, completed)!!
            assertEquals(2, second.taskAudit.size)
            assertNull(store.updateInactive(first, State()))
            assertEquals(second, Store(isolated).load())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun createTaskFromShortcutAndReadItAfterRelaunch() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        DeviceFeatures.prefs(context).edit().putBoolean(StartupGuideState.KEY, true).putString("morningShown",LocalDate.now().toString()).commit()
        val title = "Daily review " + UUID.randomUUID()
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("secretary_screen", "add")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 20_000)
            requireNotNull(field) { "Task editor did not open" }.text = title
            requireNotNull(device.wait(Until.findObject(By.text("Save")), 10_000)).click()
            assertTrue(device.wait(Until.gone(By.text("New item")), 10_000))
            scenario.recreate()
            assertTrue(device.wait(Until.hasObject(By.desc("Add task")), 20_000))
            assertTrue(device.wait(Until.hasObject(By.text(title)), 10_000))
        }
        val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        ActivityScenario.launch<MainActivity>(launcher).use {
            assertTrue(device.wait(Until.hasObject(By.desc("Add task")), 20_000))
            assertTrue(device.wait(Until.hasObject(By.text(title)), 10_000))
            assertEquals(LocalDate.now(), Store(context).load().tasks.single { it.title == title }.date)
            fun clickText(label: String) {
                requireNotNull(device.wait(Until.findObject(By.text(label)), 10_000)) { "Missing $label" }.click()
            }
            fun openTaskActions() {
                requireNotNull(device.wait(Until.findObject(By.text(title)), 10_000)).longClick()
            }
            clickText("More")
            clickText("Task library")
            assertTrue(device.wait(Until.hasObject(By.text(title)), 10_000))
            openTaskActions()
            clickText("Complete task")
            assertTrue(device.wait(Until.gone(By.text(title)), 10_000))
            clickText("Done")
            assertTrue(device.wait(Until.hasObject(By.text(title)), 10_000))
            openTaskActions()
            clickText("Reopen task")
            assertTrue(device.wait(Until.gone(By.text(title)), 10_000))
            val reopened = Store(context).load().tasks.single { it.title == title }
            assertFalse(reopened.isDone(reopened.date))
        }
    }
}
