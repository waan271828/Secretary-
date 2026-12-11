package com.secretary.planner

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DailyUseDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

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

    @Test fun launchTodayAndRecreateActivity() {
        val intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("secretary_screen", "today")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            scenario.onActivity { assertFalse(it.isFinishing) }
            scenario.recreate()
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }
}
