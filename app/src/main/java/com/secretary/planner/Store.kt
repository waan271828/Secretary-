package com.secretary.planner

import android.content.Context
import android.util.AtomicFile
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class Store(context: Context) {
    private val app = context.applicationContext
    private val file = AtomicFile(File(context.filesDir, "secretary-v1.json"))
    internal data class Snapshot(val state: State, val unsaved: Boolean = false)

    // Read after all queued writes, even when an activity is recreated before
    // the save callback runs. A failed edit stays available for retry or export.
    internal fun openPlanner(): Snapshot = io.submit<Snapshot> {
        failedWrites[file.baseFile]?.let { Snapshot(it, unsaved = true) } ?: Snapshot(loadFile())
    }.get()

    // Read-only consumers (alarms and widgets) can still show the latest edits.
    fun load(): State = openPlanner().state
    private val directory = context.filesDir
    private val dbFile = File(directory, "planner.db")
    private fun database() = databases.getOrPut(dbFile) {
        androidx.room.Room.databaseBuilder(app, PlannerDatabase::class.java, dbFile.absolutePath).build()
    }
    private fun loadFile(): State {
        val bytes = database().readSnapshot()
        if (bytes.isNotEmpty()) {
            val state = decode(bytes.toString(Charsets.UTF_8))
            backup(state)
            return state
        }
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return State()
        // Leave the old AtomicFile untouched. Only migrate a fully valid snapshot.
        val original = file.readFully()
        val state = decode(original.toString(Charsets.UTF_8))
        database().replaceSnapshot(original)
        Diagnostics.record(app,"Legacy planner migrated")
        backup(state)
        return state
    }
    fun backups():List<File> = File(directory,"snapshots").listFiles().orEmpty()
        .filter { it.name.endsWith(".json") }.sortedByDescending { it.name }
    private fun backup(state:State) {
        val destination = File(directory,"snapshots/${LocalDate.now()}.json")
        if (destination.exists() || state==State()) return
        runCatching {
            destination.parentFile?.mkdirs()
            val data = PlannerBackup.export(app,state).toByteArray()
            val target=AtomicFile(destination)
            val out=target.startWrite()
            try { out.write(data);target.finishWrite(out) }
            catch(e:Exception){target.failWrite(out);throw e}
            check(destination.readBytes().contentEquals(data))
            Diagnostics.record(app,"Daily snapshot verified")
            backups().drop(14).forEach { it.delete() }
        }.onFailure { android.util.Log.w("Secretary","Daily backup unavailable",it) }
    }
    private fun save(state: State) {
        database().replaceSnapshot(encode(state,false).toByteArray(Charsets.UTF_8))
        backup(state)
    }
    // Compare and save on the same executor used for UI writes. The activity sets its
    // foreground flag before loading, so workers cannot overwrite an open UI snapshot.
    fun updateInactive(expected: State, next: State): State? = io.submit<State?> {
        synchronized(AppPresence.lock){
            if (AppPresence.active || file.baseFile in failedWrites || loadFile() != expected) return@synchronized null
            val saved = if (next.taskAudit == expected.taskAudit) {
                next.copy(taskAudit = expected.taskAudit + TaskAudit.diff(expected.tasks, next.tasks, "Background"))
            } else next
            save(saved)
            saved
        }
    }.get()
    fun saveAsync(state:State,callback:(Result<Unit>)->Unit) {
        io.execute {
            val result = runCatching { save(state) }
            if (result.isSuccess) failedWrites.remove(file.baseFile)
            else {failedWrites[file.baseFile] = state;Diagnostics.record(app,"Save failed")}
            main.post { callback(result) }
        }
    }
    companion object {
        // Confined to the same executor as disk reads and writes.
        private val databases = mutableMapOf<File,PlannerDatabase>()
        private val failedWrites = mutableMapOf<File, State>()
        private val io=Executors.newSingleThreadExecutor()
        private val main by lazy { Handler(Looper.getMainLooper()) }
        private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.dates() = (0 until length()).map { LocalDate.parse(getString(it)) }.toSet()
        fun encode(s: State, pretty:Boolean=true): String = JSONObject().put("version",1)
            .put("tasks", JSONArray(s.tasks.map { t -> JSONObject().put("id",t.id).put("title",t.title).put("english",t.english).put("date",t.date.toString()).put("time",t.time?.toString() ?: "").put("minutes",t.minutes).put("area",t.area.name).put("repeat",t.repeat.name).put("priority",t.priority).put("completed",JSONArray(t.completed.map { it.toString() })).put("skipped",JSONArray(t.skipped.map { it.toString() })).put("unscheduled",t.unscheduled).put("interval",t.interval).put("weekdays",JSONArray(t.weekdays.toList())).put("until",t.until?.toString() ?: "").put("maxOccurrences",t.maxOccurrences ?: JSONObject.NULL).put("monthDay",t.monthDay ?: JSONObject.NULL).put("monthWeek",t.monthWeek ?: JSONObject.NULL).put("monthWeekday",t.monthWeekday ?: JSONObject.NULL).put("source",JSONObject(t.source)).put("reminder",t.reminder).put("details",t.details.json()) }))
            .put("trash",JSONArray(s.trash.map { item -> JSONObject().put("removed",item.removed.toString())
                .put("task",JSONObject(encode(State(tasks=listOf(item.task)),false)).getJSONArray("tasks").getJSONObject(0)) }))
            .put("deletedSheetIds",JSONArray(s.deletedSheetIds.toList()))
            .put("pendingSync",JSONObject(s.pendingSync.mapValues{JSONObject(it.value)}))
            .put("collections",JSONArray(s.collections.values.map{it.json()}))
            .put("collectionBase",JSONArray(s.collectionBase.values.map{it.json()}))
            .put("collectionPending",JSONArray(s.collectionPending.toList()))
            .put("taskCategories",s.taskCategories?.let { JSONArray(it.map(TaskCategory::json)) })
            .put("listOrder",JSONArray(s.listOrder))
            .put("taskAudit",JSONArray(s.taskAudit.map{it.json()}))
            .put("goals",JSONArray(s.goals.map { g -> GoalProjects.encode(g) }))
            .put("checkins",JSONArray(s.checkins.map { c -> JSONObject().put("date",c.date.toString()).put("energy",c.energy).put("stress",c.stress).put("motivation",c.motivation).put("sleep",c.sleep).put("notes",c.notes).put("concentration",c.concentration?:JSONObject.NULL) })).toString(if(pretty)2 else 0)
        fun decode(raw: String): State {
            val o = JSONObject(raw); require(o.getInt("version") == 1) { "Неподдерживаемая версия" }
            val tasks = o.getJSONArray("tasks").objects().map { t -> Task(t.getString("id"),t.getString("title"),t.getString("english"),LocalDate.parse(t.getString("date")),t.getString("time").takeIf { it.isNotBlank() }?.let(LocalTime::parse),t.getInt("minutes"),Area.valueOf(t.getString("area")),Repeat.valueOf(t.getString("repeat")),t.getInt("priority"),t.getJSONArray("completed").dates(),t.getJSONArray("skipped").dates(),t.optBoolean("unscheduled"),t.optInt("interval",1),t.optJSONArray("weekdays")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: emptySet(),t.optString("until").takeIf { it.isNotBlank() }?.let(LocalDate::parse),t.optInt("maxOccurrences",0).takeIf { it>0 },t.optInt("monthDay",0).takeIf { it!=0 },t.optInt("monthWeek",0).takeIf { it!=0 },t.optInt("monthWeekday",0).takeIf { it!=0 },t.optJSONObject("source")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap(),t.optBoolean("reminder",t.getString("title")=="水分補給"),TaskDetails.read(t.optJSONObject("details"))).also { require(it.title.isNotBlank() && it.minutes in 0..1440 && it.priority in 1..3 && it.interval in 1..10000) } }
            val goals = o.getJSONArray("goals").objects().map { g -> GoalProjects.decode(g) }
            val checkins = o.getJSONArray("checkins").objects().map { c -> Checkin(LocalDate.parse(c.getString("date")),c.getInt("energy"),c.getInt("motivation"),c.getDouble("sleep"),c.getString("notes"),c.optInt("concentration",0).takeIf{it in 1..10},c.optInt("stress").coerceIn(0,10)).also { require(it.energy in 1..10 && it.motivation in 1..10 && it.sleep in 0.0..24.0) } }
            require(tasks.map { it.id }.distinct().size == tasks.size && goals.map { it.id }.distinct().size == goals.size && checkins.map { it.date }.distinct().size == checkins.size)
            fun catalog(key:String)=o.optJSONArray(key)?.objects()?.map{CollectionRecord.fromJson(it)}?.associateBy{it.id}?:emptyMap()
            val trash=o.optJSONArray("trash")?.objects().orEmpty().map { item ->
                val shell=JSONObject().put("version",1).put("tasks",JSONArray().put(item.getJSONObject("task")))
                    .put("goals",JSONArray()).put("checkins",JSONArray())
                Trashed(decode(shell.toString()).tasks.single(),LocalDate.parse(item.getString("removed")))
            }.filter { it.removed>LocalDate.now().minusDays(30) }
            return State(tasks,goals,checkins,o.optJSONArray("deletedSheetIds")?.let{a->(0 until a.length()).map{a.getString(it)}.toSet()}?:emptySet(),o.optJSONObject("pendingSync")?.let{q->q.keys().asSequence().associateWith{id->val row=q.getJSONObject(id);row.keys().asSequence().associateWith{row.getString(it)}}}?:emptyMap(),catalog("collections"),catalog("collectionBase"),o.optJSONArray("collectionPending")?.let{a->(0 until a.length()).map{a.getString(it)}.toSet()}?:emptySet(),o.optJSONArray("listOrder")?.let{a->(0 until a.length()).map{a.getString(it)}.distinct()}?:emptyList(),o.optJSONArray("taskAudit")?.objects()?.map{TaskAudit.from(it)}?:emptyList(),o.optJSONArray("taskCategories")?.objects()?.map{TaskCategory.read(it)}?.distinctBy{it.key}?.takeIf { items -> items.any { !it.hidden && it.area!=Area.REST } },trash)
        }
    }
}
