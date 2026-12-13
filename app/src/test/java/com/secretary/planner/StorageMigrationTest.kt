package com.secretary.planner

import android.content.Context
import android.content.ContextWrapper
import java.io.File
import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],manifest=Config.NONE)
class StorageMigrationTest {
    private val app:Context=RuntimeEnvironment.getApplication()
    private val folder=File(app.cacheDir,UUID.randomUUID().toString()).apply{mkdirs()}
    private val isolated=object:ContextWrapper(app){
        override fun getFilesDir()=folder
    }
    @Test fun migratesLargePlannerAndKeepsSourceIntact(){
        val task=Task(title="Study",date=LocalDate.now(),details=TaskDetails(description="本".repeat(180000)))
        val first=State(tasks=listOf(task))
        val file=File(folder,"secretary-v1.json")
        val original=Store.encode(first)
        file.writeText(original)
        val store=Store(isolated)
        assertEquals(first,store.load())
        val updated=store.updateInactive(first,first.copy(tasks=listOf(task.toggle(task.date))))!!
        assertEquals(updated,Store(isolated).load())
        assertEquals(original,file.readText())
        assertEquals(first,Store.decode(store.backups().single().readText()))
        assertNull(store.updateInactive(first,State()))
    }
    @Test fun corruptedLegacyDataCannotBecomeAnEmptyDatabase(){
        val file=File(folder,"secretary-v1.json")
        file.writeText("{")
        repeat(2){assertTrue(runCatching{Store(isolated).load()}.isFailure)}
        assertEquals("{",file.readText())
    }
    @Test fun backupsRestoreHistoryButExcludeSecretsAndActiveTimers() {
        val settings = DeviceFeatures.prefs(app)
        val focus = app.getSharedPreferences("secretary-focus",0)
        settings.edit().putString("theme","dark").putBoolean("lockPlanner",true)
            .putString("token","excluded").commit()
        focus.edit().putInt("minutes:2026-01-01",42).putLong("end",123456L).commit()
        val raw = PlannerBackup.export(app, State())
        val data = org.json.JSONObject(raw).getJSONObject("device")
        assertFalse(raw.contains("excluded"))
        assertFalse(data.getJSONObject("settings").has("lockPlanner"))
        assertFalse(data.getJSONObject("focus").has("end"))
        settings.edit().putString("theme","light").commit()
        focus.edit().clear().commit()
        PlannerBackup.restore(app,data)
        assertEquals("dark", settings.getString("theme",null))
        assertTrue(settings.getBoolean("lockPlanner",false))
        assertEquals(42,focus.getInt("minutes:2026-01-01",0))
        data.getJSONObject("focus").put("cycle",0)
        assertTrue(runCatching { PlannerBackup.restore(app,data) }.isFailure)
        assertEquals(42,focus.getInt("minutes:2026-01-01",0))
    }
    @Test fun retryPersistsChangesAfterDatabaseDirectoryBecomesWritable() {
        val edit = State(tasks=listOf(Task(title="Draft",date=LocalDate.now())))
        val path = File(folder,"blocked")
        path.writeText("blocked")
        val context = object : ContextWrapper(app) {
            override fun getFilesDir() = path
        }
        Store(context).saveAsync(edit) {}
        assertEquals(Store.Snapshot(edit,unsaved=true),Store(context).openPlanner())
        assertNull(Store(context).updateInactive(State(),State()))
        assertTrue(path.delete())
        assertTrue(path.mkdir())
        Store(context).saveAsync(edit) {}
        assertEquals(Store.Snapshot(edit),Store(context).openPlanner())
    }
}
