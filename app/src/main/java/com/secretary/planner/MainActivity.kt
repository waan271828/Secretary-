package com.secretary.planner

import android.os.Bundle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.viewModels
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val panel: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
private val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val secretaryColorScheme: ColorScheme @Composable get() = MaterialTheme.colorScheme


internal fun Repeat.label() = when(this) { Repeat.NONE -> tr("Does not repeat","繰り返さない"); Repeat.DAILY -> tr("Daily","毎日"); Repeat.WEEKLY -> tr("Weekly","毎週"); Repeat.MONTHLY -> tr("Monthly","毎月"); Repeat.YEARLY -> tr("Yearly","毎年") }

// Retain the original snapshot across configuration changes so a synced edit
// cannot silently become the new baseline of a draft that is already open.
internal class TaskEditorSession : androidx.lifecycle.ViewModel() {
    val original = mutableStateOf<Task?>(null)
    val creating = mutableStateOf(false)
    val split = mutableStateOf<Pair<Task,LocalDate>?>(null)
    val visible = mutableStateOf(false)
    val seed = mutableStateOf("")
}

class MainActivity: ComponentActivity() {
    private var locked by mutableStateOf(false)
    internal val taskEditor by viewModels<TaskEditorSession>()
    internal var widgetRoute by mutableStateOf<String?>(null);private set
    private fun acceptRoute(i:android.content.Intent?){widgetRoute=i?.getStringExtra("secretary_screen")?.takeIf{it in setOf("today","add","focus","ai","sync","checkin","progress","capture","week","habits","priorities","deadlines","sleep","morning")}}
    internal fun clearWidgetRoute(){widgetRoute=null;intent.removeExtra("secretary_screen")}
    override fun onNewIntent(intent:android.content.Intent){super.onNewIntent(intent);setIntent(intent);acceptRoute(intent)}
    override fun onStart(){synchronized(AppPresence.lock){AppPresence.active=true};super.onStart()}
    override fun onStop(){if(privateMode())locked=true;super.onStop();synchronized(AppPresence.lock){AppPresence.active=false};BackgroundSync.schedule(this,immediate=true)}
    override fun onCreate(savedInstanceState: Bundle?) {
        synchronized(AppPresence.lock){AppPresence.active=true}
        super.onCreate(savedInstanceState)
        acceptRoute(intent)
        if(widgetRoute==null && WakeBook.pendingWake(this)>0L)widgetRoute="morning"
        // Install edge-to-edge once. Reinstalling when colors change can reset
        // inset handling and expose the launch background under the system bars.
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.auto(clear,clear),
            navigationBarStyle=SystemBarStyle.auto(clear,clear))
        val store = Store(this)
        val prefs = DeviceFeatures.prefs(this)
        StartupGuideState.initialize(prefs)
        // Apply the saved palette before the first frame (including a cold dark launch).
        appLanguage=prefs.getString("language","en") ?: "en"
        appTheme=prefs.getString("theme","system") ?: "system"
        dynamicPalette=prefs.getBoolean("dynamic",true)
        accentChoice=prefs.getString("accent","blue") ?: "blue"
        compactTasks=prefs.getBoolean("compactTasks",true)
        iconChoice=if(prefs.getBoolean("mainIconMigrated",false))prefs.getInt("iconChoice",DEFAULT_ICON).coerceIn(0,11) else DEFAULT_ICON
        locked=privateMode()
        if(locked)window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            val context = LocalContext.current
            LaunchedEffect(Unit) { selectSecretaryIcon(context,prefs,iconChoice) }
            val dark = when(appTheme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(appTheme,accentChoice,dynamicPalette,appLanguage) {
                WakeBook.prefs(applicationContext).edit().putString("language",appLanguage)
                    .putString("theme",appTheme).putString("accent",accentChoice)
                    .putBoolean("dynamic",dynamicPalette).apply()
            }
            val scheme = if(dynamicPalette && Build.VERSION.SDK_INT>=31) {
                expressiveScheme(if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),dark)
            } else secretaryScheme(dark,accentChoice)
            DisposableEffect(dark, scheme.background) {
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(scheme.background.toArgb()))
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                if(Build.VERSION.SDK_INT >= 29)window.isNavigationBarContrastEnforced=false
                bars.isAppearanceLightNavigationBars = !dark
                val updateIcons=Runnable {
                    bars.isAppearanceLightStatusBars = !dark
                    bars.isAppearanceLightNavigationBars = !dark
                }
                window.decorView.post(updateIcons)
                onDispose { window.decorView.removeCallbacks(updateIcons) }
            }
            MaterialTheme(colorScheme=scheme, typography=SecretaryTypography, shapes=Shapes(extraSmall=RoundedCornerShape(12.dp),small=RoundedCornerShape(18.dp),medium=RoundedCornerShape(24.dp),large=RoundedCornerShape(32.dp),extraLarge=RoundedCornerShape(36.dp))) {
                CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                    val holder=rememberSaveableStateHolder()
                    if(locked)Unlock(this@MainActivity){locked=false}
                    else holder.SaveableStateProvider("planner"){
                        var result by remember(store){mutableStateOf<Result<Store.Snapshot>?>(null)}
                        LaunchedEffect(store){
                            result=withContext(Dispatchers.IO){runCatching { store.openPlanner() }}
                        }
                        val loaded=result
                        if(loaded==null)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                        else Secretary(store,loaded.getOrDefault(Store.Snapshot(State())),loaded.isFailure)
                    }
                }
            }
        }
    }
}

private data class SyncConflict(val id:String,val remote:Task?,val deleted:Boolean)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable private fun Secretary(store: Store, initial: Store.Snapshot, loadError: Boolean) {
    var state by remember { mutableStateOf(initial.state) }
    var history by rememberSaveable { mutableStateOf(listOf(0)) }
    val tab = history.last()
    var fullFocus by rememberSaveable { mutableStateOf(false) }
    var fullStopwatchId by rememberSaveable { mutableStateOf<String?>(null) }
    var stopwatch by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tab) { if(tab!=4) fullFocus=false }
    var reselected by remember { mutableIntStateOf(0) }
    val screens = rememberSaveableStateHolder()
    fun homeTab(destination: Int) {
        history = if (destination == 0) listOf(0) else listOf(0, destination)
    }
    fun openChild(destination: Int) {
        if (history.last() != destination) history = history + destination
    }
    fun back() {
        if (history.size > 1) history = history.dropLast(1)
    }
    var showDone by rememberSaveable { mutableStateOf(false) }
    var showBacklog by rememberSaveable { mutableStateOf(false) }
    var showOtherFocusTasks by rememberSaveable { mutableStateOf(false) }
    var showSuggestions by rememberSaveable { mutableStateOf(false) }
    var proactivePriorityPicker by remember{mutableStateOf(false)}
    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var calendarDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val day = if (tab == 1) calendarDate ?: currentDate else currentDate
    val activity=LocalContext.current as MainActivity
    var creating by activity.taskEditor.creating
    var split by activity.taskEditor.split
    var tool by rememberSaveable { mutableStateOf("") }
    var toolsFor by remember { mutableStateOf<Pair<Task,LocalDate>?>(null) }
    var filterNow by rememberSaveable { mutableStateOf("Any") }
    var editor by activity.taskEditor.original
    var editOpen by activity.taskEditor.visible
    var seed by activity.taskEditor.seed
    var sleepOpen by rememberSaveable { mutableStateOf(false) }
    var checkOpen by rememberSaveable { mutableStateOf(false) }
    var libraryReset by rememberSaveable { mutableIntStateOf(0) }
    var goalOpen by remember { mutableStateOf(false) }
    var goalEdit by remember { mutableStateOf<Goal?>(null) }
    var move by remember { mutableStateOf<Task?>(null) }
    var remove by remember { mutableStateOf<Task?>(null) }
    var removeGoal by remember { mutableStateOf<Goal?>(null) }
    var linkGoal by remember{mutableStateOf<String?>(null)}
    var showArchivedGoals by rememberSaveable{mutableStateOf(false)}
    var settings by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf("hub") }
    var aiSettingsFromChat by rememberSaveable{mutableStateOf(false)}
    fun closeAiSettings(){if(aiSettingsFromChat){settings=false;aiSettingsFromChat=false}else settingsPage="hub"}
    val sharedAiSession=remember{AiSharedSession()}
    fun saveWarning() = tr("Changes are still in memory. Retry saving before closing the app.","変更はメモリ内にあります。アプリを閉じる前に保存を再試行してください。")
    var error by remember { mutableStateOf(when {
        loadError -> tr("Could not read data. Restore a backup in Settings.","データを読み込めません。設定からバックアップを復元してください。")
        initial.unsaved -> saveWarning()
        else -> null
    }) }
    var readBlocked by remember { mutableStateOf(loadError) }
    var deviceRestore by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var importCandidate by remember { mutableStateOf<State?>(null) }
    var sheetCandidate by remember { mutableStateOf<SheetImportResult?>(null) }
    var connectionOpen by remember { mutableStateOf(false) }
    var syncConflicts by remember { mutableStateOf<List<SyncConflict>>(emptyList()) }
    var conflictsOpen by remember { mutableStateOf(false) }
    var collectionConflicts by remember { mutableStateOf<List<CollectionConflict>>(emptyList()) }
    var catalogSupported by remember { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE) }
    var firstGuide by rememberSaveable { mutableStateOf(StartupGuideState.shouldShow(prefs)) }
    val guideOpen = firstGuide || (settings && settingsPage=="guide")
    fun closeGuide(){
        if(firstGuide){StartupGuideState.finish(prefs);firstGuide=false}
        else settingsPage="hub"
    }
    var breakAcknowledged by remember(currentDate) {
        mutableStateOf(if (prefs.getString("agendaBreakDate", null) == currentDate.toString())
            prefs.getStringSet("agendaBreakTasks", emptySet()).orEmpty().toSet() else emptySet())
    }
    val proactive=remember{ProactivePreferences(prefs)}
    var morningEnabled by remember { mutableStateOf(prefs.getBoolean("morningRoutine",true)) }
    var morningShown by remember { mutableStateOf(prefs.getString("morningShown","").orEmpty()) }
    var morningReviewed by remember { mutableStateOf(prefs.getString("morningReviewed","").orEmpty()) }
    fun markReviewed(date:LocalDate){
        if(date==currentDate){morningReviewed=date.toString();prefs.edit().putString("morningReviewed",morningReviewed).apply()}
    }
    val adaptive=remember{AdaptivePreferences(context)}
    var adaptiveMinute by remember{mutableStateOf(LocalTime.now().withSecond(0).withNano(0))}
    var adaptivePreview by remember{mutableStateOf<AdaptivePlan?>(null)}
    val timer = remember { FocusTimer(context) }
    val dayFocus=remember{DayFocus(context)}
    val openFocus=remember{OpenFocus(context)}
    val sheets = remember { SheetsConnection(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberFeedback()
    val recent = remember { mutableStateMapOf<String,LocalDate>() }
    val completionJobs = remember { mutableMapOf<String,Job>() }
    // Carry an approved settings restore across edits queued before its save completes.
    var pendingRestore by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var saveVersion by remember { mutableLongStateOf(0L) }
    var saveFailed by remember { mutableStateOf(initial.unsaved) }
    var foreground by remember { mutableStateOf(true) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    var planOpen by remember { mutableStateOf(false) }
    var weekPlanOpen by remember { mutableStateOf(false) }
    var androidOpen by remember { mutableStateOf(false) }
    LaunchedEffect(foreground,sheets.endpoint){if(foreground)sharedAiSession.refreshActive(context)}
    DisposableEffect(activity){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_STOP){foreground=false;refreshJob?.cancel()}
            if(event==Lifecycle.Event.ON_START){
                // onCreate already opened the planner while background writes were blocked.
                if(!foreground && !readBlocked)runCatching{store.openPlanner()}.onSuccess{ snapshot ->
                    saveFailed = snapshot.unsaved
                    if (saveFailed) error = saveWarning()
                    state=snapshot.state
                    sheets.pendingCount=state.pendingSync.size+state.collectionPending.size
                    syncConflicts=syncConflicts.filter { conflict -> conflict.id in state.pendingSync }
                    collectionConflicts=collectionConflicts.filter { conflict -> conflict.id in state.collectionPending }
                }.onFailure {
                    readBlocked = true
                    error = tr("Could not reload saved data. Reopen Secretary or restore a backup.","保存したデータを読み込めません。再起動するかバックアップを復元してください。")
                }
                foreground=true
                timer.reload();timer.tick()
                if (!readBlocked && !saveFailed) DeviceFeatures.refresh(context,state)
                BackgroundSync.schedule(context)
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose{activity.lifecycle.removeObserver(observer);refreshJob?.cancel()}
    }
    fun commit(next: State, recovery: Boolean = false, track: Boolean = false, origin:String="Manual"): Boolean {
        if (readBlocked && !recovery) { error = tr("Restore a backup before saving.","保存する前にバックアップを復元してください。"); return false }
        val version=++saveVersion
        val audited = if (recovery) next else next.copy(taskAudit = next.taskAudit +
            TaskAudit.diff(state.tasks, next.tasks, if (track) origin else "Sync / import"))
        val preserved=if(track)CollectionCatalog.preserveLastItem(state,audited)else audited
        val updated=if(track&&sheets.configured)TwoWaySync.track(state,preserved) else preserved
        state=updated
        sheets.pendingCount=updated.pendingSync.size+updated.collectionPending.size
        readBlocked=false
        if (recovery && deviceRestore != null) {
            pendingRestore = deviceRestore
            deviceRestore = null
        }
        val extras = pendingRestore
        store.saveAsync(updated){ result ->
            if(version==saveVersion){
                saveFailed=result.isFailure
                if(saveFailed)error=saveWarning()
                else {
                    if(extras!=null){
                        pendingRestore=null
                        runCatching{PlannerBackup.restore(context,extras)}.onSuccess{
                            DeviceFeatures.scheduleFocus(context,0)
                            activity.recreate()
                        }.onFailure{error="Planner restored. Some device settings could not be restored."}
                    }
                    DeviceFeatures.refresh(context,updated)
                }
            }
        }
        return true
    }
    fun refreshSheets() {
        if(!foreground || readBlocked || saveFailed || sheets.busy || !sheets.configured || importCandidate != null)return
        sheets.busy=true
        refreshJob=scope.launch {
            try {
                val pulled=withContext(Dispatchers.IO){sheets.fetch()}
                val remote=pulled.data.tasks.associateBy{it.id}.toMutableMap()
                val deleted=pulled.data.deletedIds.toMutableSet()
                catalogSupported=pulled.catalog!=null
                if(pulled.catalog!=null){
                    val merged=CollectionCatalog.merge(state,pulled.catalog)
                    if(merged.first!=state)commit(merged.first)
                    collectionConflicts=merged.second
                    if(sheets.twoWay){
                        for(id in state.collectionPending.toList()){
                            if(collectionConflicts.any{it.id==id})continue
                            val sent=state.collections[id]?:continue
                            val expected=state.collectionBase[id]
                            val response=withContext(Dispatchers.IO){sheets.pushCollection(sent,expected)}
                            if(response.conflict){collectionConflicts=collectionConflicts.filterNot{it.id==id}+CollectionConflict(id,response.record);continue}
                            val saved=response.record?:throw SheetsFailure("Invalid list acknowledgement")
                            if(saved.id!=sent.id)throw SheetsFailure("Invalid list acknowledgement")
                            commit(CollectionCatalog.acknowledge(state,sent,saved))
                        }
                    }
                }
                var conflicts=0
                val conflictList=mutableListOf<SyncConflict>()
                var pushed=0
                if(sheets.twoWay && pulled.protocol!=2)throw SheetsFailure("Update Apps Script to v2")
                if(sheets.twoWay){
                    for(id in state.pendingSync.keys.toList()){
                        val base=state.pendingSync[id]?:continue
                        val sent=state.tasks.find{it.id==id}
                        val remoteId="sheet:"+id.removePrefix("sheet:")
                        val decision=withContext(Dispatchers.Default){TwoWaySync.decide(id,base,sent,remote[remoteId],remoteId in deleted)}
                        if(decision.conflict){conflicts++;conflictList.add(SyncConflict(id,remote[remoteId],remoteId in deleted));continue}
                        if(decision.clear||decision.already!=null){
                            commit(TwoWaySync.acknowledge(state,id,sent,decision.already,sent==null));continue
                        }
                        val write=decision.write?:continue
                        val response=withContext(Dispatchers.IO){sheets.push(write)}
                        if(response.conflict){
                            val fresh=withContext(Dispatchers.IO){sheets.fetch()}.data
                            remote.clear();remote.putAll(fresh.tasks.associateBy{it.id})
                            deleted.clear();deleted.addAll(fresh.deletedIds)
                            conflicts++
                            conflictList.add(SyncConflict(id,remote[remoteId],remoteId in deleted))
                            continue
                        }
                        val ack=response.data
                        val task=ack?.tasks?.singleOrNull()
                        val removed=ack?.deletedIds?.contains(remoteId)==true
                        if((write.deleted&&!removed)||(!write.deleted&&task?.id!=remoteId))throw IllegalStateException("Invalid acknowledgement")
                        if(task!=null)remote[remoteId]=task
                        if(removed){remote.remove(remoteId);deleted.add(remoteId)}
                        commit(TwoWaySync.acknowledge(state,id,sent,task,removed));pushed++
                    }
                }
                val result=SheetImportResult(remote.values.toList(),pulled.data.rejected,deleted)
                var snapshot=state
                var plan=withContext(Dispatchers.Default){TwoWaySync.pull(snapshot,result)}
                while(snapshot!==state){
                    snapshot=state
                    plan=withContext(Dispatchers.Default){TwoWaySync.pull(snapshot,result)}
                }
                if(plan.tasks!=snapshot.tasks)commit(snapshot.copy(tasks=plan.tasks))
                syncConflicts=conflictList
                sheets.record(plan.added,plan.updated+pushed,plan.protectedIds.size+conflicts,result.rejected.size)
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){sheets.fail(e)}
            finally{sheets.busy=false;sheets.pendingCount=state.pendingSync.size+state.collectionPending.size}
        }
    }
    LaunchedEffect(Unit){
        sheets.pendingCount=state.pendingSync.size+state.collectionPending.size
        if(sheets.autoRefresh && sheets.configured && !readBlocked)refreshSheets()
    }
    // Sync only in the foreground composition. A failed request uses bounded backoff.
    LaunchedEffect(state.pendingSync,state.collectionPending,collectionConflicts,catalogSupported,sheets.twoWay,sheets.autoRefresh,sheets.busy,sheets.endpoint,sheets.failureCount,saveFailed,readBlocked,foreground,importCandidate){
        if(!foreground||!sheets.configured||sheets.busy||saveFailed||readBlocked||importCandidate!=null)return@LaunchedEffect
        val hasPending=sheets.twoWay && (state.pendingSync.keys.any{id->syncConflicts.none{it.id==id}} || (catalogSupported!=false&&state.collectionPending.any{id->collectionConflicts.none{it.id==id}}))
        if(hasPending||sheets.autoRefresh){
            val wait=if(sheets.failureCount>0)(15000L shl (sheets.failureCount-1).coerceIn(0,3)) else if(hasPending)5000L else 60000L
            delay(wait)
            refreshSheets()
        }
    }
    // Defer incoming shortcuts until the active form is closed. Switching day
    // underneath a draft can save it to the wrong date.
    LaunchedEffect(activity.widgetRoute) {
        if (activity.widgetRoute=="morning") sleepOpen=false
    }
    val routeBlocked = sleepOpen || guideOpen || tool.isNotBlank() || toolsFor!=null || editOpen || checkOpen || settings || planOpen || weekPlanOpen || move!=null || goalOpen || androidOpen
    LaunchedEffect(activity.widgetRoute,foreground,routeBlocked){
        if(!foreground || routeBlocked)return@LaunchedEffect
        val route=activity.widgetRoute?:return@LaunchedEffect
        activity.clearWidgetRoute()
        currentDate = LocalDate.now()
        when (route) {
            "today" -> homeTab(0)
            "capture","week","habits","deadlines" -> {homeTab(0);tool=route}
            "priorities" -> {homeTab(0);proactivePriorityPicker=true}
            "add" -> { homeTab(0); editor=null; editOpen=true }
            "focus" -> homeTab(4)
            "sleep" -> { homeTab(0); sleepOpen=true }
            "morning" -> {
                SleepJournal.read(context)
                homeTab(0)
                checkOpen=true
            }
            "checkin" -> { homeTab(0); checkOpen=true }
            "progress" -> homeTab(3)
            "ai" -> homeTab(5)
            "sync" -> { homeTab(0); refreshSheets() }
        }
    }
    fun toggleTask(id:String, occurrence:LocalDate) {
        val current=state.tasks.find { it.id==id } ?: return
        val changed=current.toggle(occurrence)
        if(changed==current || !commit(state.copy(tasks=state.tasks.map{if(it.id==id)changed else it}),track=true)) return
        val completed=changed.isDone(occurrence)
        completionJobs.remove(id)?.cancel()
        if(completed) {
            recent[id]=occurrence
            haptic.play(Cue.Confirm)
            completionJobs[id]=scope.launch { delay(if(android.animation.ValueAnimator.areAnimatorsEnabled()) 395L else 0L); if(recent[id]==occurrence)recent.remove(id);completionJobs.remove(id) }
        } else { recent.remove(id);haptic.play(Cue.Undo) }
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result=snackbar.showSnackbar(if(completed)tr("Task completed","タスクを完了しました") else tr("Task reopened","タスクを再開しました"),actionLabel=tr("Undo","元に戻す"),withDismissAction=true,duration=SnackbarDuration.Short)
            if(result!=SnackbarResult.ActionPerformed && completed && current.extra.review && current.repeat==Repeat.NONE &&
                state.tasks.any{it.id==id&&it.isDone(occurrence)} && !routeBlocked && tool.isBlank())tool="revision:"+id
            if(result==SnackbarResult.ActionPerformed){
                val latest=state.tasks.find{it.id==id}
                val undone=latest?.undoToggle(current,changed)
                if(undone!=null && commit(state.copy(tasks=state.tasks.map{if(it.id==id)undone else it}),track=true)){
                    haptic.play(Cue.Undo)
                    completionJobs.remove(id)?.cancel()
                    recent.remove(id)
                } else if(undone==null) {
                    haptic.play(Cue.Reject)
                    error=tr("This task changed. Open it again to see the latest version.","タスクが変更されました。開き直して最新版を確認してください。")
                }
            }
        }
    }
    fun skipOccurrence(task: Task, occurrence: LocalDate) {
        val latest = state.tasks.find { it.id == task.id } ?: return
        if (!latest.sameRevision(task)) return
        val skipped = latest.skipOccurrence(occurrence) ?: return
        fun replace(next: Task) = commit(state.copy(tasks = state.tasks.map {
            if (it.id == next.id) next else it
        }), track = true)
        if (!replace(skipped)) return
        haptic.play(Cue.Stop)
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbar.showSnackbar(
                tr("Occurrence skipped","今回のみスキップしました") + " · " + occurrence,
                actionLabel = tr("Undo","元に戻す"), withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                val current = state.tasks.find { it.id == task.id }
                val expected=if(current?.unscheduled==true && skipped.unscheduled) skipped.copy(date=current.date) else skipped
                if (current != null && current.sameRevision(expected)) {
                    if(replace(current.unskip(if(current.unscheduled)current.date else occurrence)))haptic.play(Cue.Undo)
                } else error = tr("This task changed. Open it again to see the latest version.","タスクが変更されました。開き直して最新版を確認してください。")
            }
        }
    }
    val notificationAction by rememberUpdatedState<(android.content.Intent)->Boolean>({ intent ->
        val date=runCatching{LocalDate.parse(intent.getStringExtra("day"))}.getOrNull()
        val t=state.tasks.find{it.id==intent.getStringExtra("id")&&it.isActionable()}
        if(date==null||t==null||!t.occurs(date)||t.isDone(date)||t.time?.toString()!=intent.getStringExtra("time"))false
        else when(intent.getStringExtra("operation")){
            "focus"->!t.reminder&&timer.startForTask(t.id,t.categoryKey())
            "complete"->{toggleTask(t.id,date);state.tasks.any{it.id==t.id&&it.isDone(date)}}
            "postpone"->commit(state.replaceScheduledTask(t,t.postpone(date,java.time.LocalDateTime.now().plusMinutes(15))),track=true)
            else->false
        }
    })
    DisposableEffect(timer){
        AppPresence.timer=java.lang.ref.WeakReference(timer)
        AppPresence.action={notificationAction(it)}
        onDispose{if(AppPresence.timer?.get()===timer){AppPresence.timer=null;AppPresence.action=null}}
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val snapshot = state
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(PlannerBackup.export(context,snapshot).toByteArray(Charsets.UTF_8))
                    }
                }
                snackbar.showSnackbar(tr("Backup saved","バックアップを保存しました"))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = tr("Could not export backup.","バックアップを保存できませんでした。") }
        }
    }
    suspend fun previewBackup(read:()->String) {
        val pair=withContext(Dispatchers.IO){
            val raw=read()
            Store.decode(raw) to PlannerBackup.validate(org.json.JSONObject(raw).optJSONObject("device"))
        }
        deviceRestore=pair.second
        importCandidate=pair.first
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                previewBackup {
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { it.readText() }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = tr("Could not import backup.","バックアップを読み込めませんでした。") }
        }
    }
    val sheetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                sheetCandidate = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { SheetImport.decode(it.readText()) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = tr("Could not import CSV. Check the format.","CSVの形式を確認してください。") }
        }
    }
    val taskOptions=remember(state.tasks,state.taskCategories){state.taskOptions(prefs)}
    val actionable=remember(state.tasks){state.tasks.filter{it.isActionable()&&!it.extra.archived}}
    var minimal by remember { mutableStateOf(prefs.getBoolean("minimal",false)) }
    val legacyBreakIds=remember(state.tasks,state.taskAudit){state.legacyPlannerBreakIds()}
    val referenceItems=remember(state.tasks){state.tasks.filterNot{it.isActionable()}}
    BackHandler(enabled=!guideOpen && tab!=0 && tab!=7){back()}
    val aiSettings=settings&&settingsPage=="ai"
    val settingsDestination=settings && settingsPage in setOf("hub","appearance","planning","data")
    BackHandler(enabled=aiSettings){closeAiSettings()}
    fun addTask() { editor=null; editOpen=true }
    val destinations=flowDestinations()
    val selectedIndex=destinations.indexOfFirst{it.tab==flowSelected(tab)}.coerceAtLeast(0)
    val previousRoute = remember { mutableStateOf(history) }
    val arrivalDirection = remember(history) {
        val old = previousRoute.value
        val oldIndex = destinations.indexOfFirst { it.tab == flowSelected(old.last()) }
        when {
            old == history -> 0
            history == old.dropLast(1) -> -1
            old == history.dropLast(1) -> 1
            else -> selectedIndex.compareTo(oldIndex)
        }
    }
    SideEffect { previousRoute.value = history }
    val dateTravel = with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() } * layoutSign()
    var weekOpenedFromDay by remember{mutableStateOf(false)}
    var lastAiChanges by remember{mutableStateOf<AiUndo?>(null)}
    fun protectedFocusIds()=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet()
    val adaptiveDay=LocalDate.now()
    fun undoAi():Boolean{
        val next=lastAiChanges?.restore(state,protectedFocusIds())?:return false
        if(!commit(next,track=true,origin="AI undo"))return false
        lastAiChanges=null
        return true
    }
    fun runAiCommand(command:AiCommand):Boolean{
        if(!foreground || readBlocked || saveFailed || importCandidate!=null)return false
        val value=command.value
        val date=command.day
        val tasks=command.tasks
        val task=tasks.singleOrNull()
        val on=value=="on"
        val busy=openFocus.active || timer.running || timer.remaining!=timer.duration
        when(command.name){
            "open"->when(value){
                "today"->homeTab(0)
                "calendar"->{calendarDate=date;homeTab(1)}
                "goals"->openChild(2)
                "stats"->openChild(3)
                "focus"->homeTab(4)
                "library"->openChild(6)
                "lists"->openChild(7)
                "week","capture","inbox","organize","review","deadlines","trash","habits"->{homeTab(0);tool=value}
                "priorities"->{homeTab(0);proactivePriorityPicker=true}
                "checkin"->{calendarDate=date;homeTab(1);checkOpen=true}
                "plan"->{calendarDate=date;homeTab(1);planOpen=true}
                "weekPlan"->{homeTab(0);weekPlanOpen=true}
                "settings","notifications","appearance","planning","data","ai"->{
                    aiSettingsFromChat=value=="ai"
                    settingsPage=if(value=="settings")"hub" else value
                    settings=true
                }
                "syncSettings"->connectionOpen=true
                "export"->export.launch("secretary-$currentDate.json")
                "import"->importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream"))
                else->return false
            }
            "undo"->return undoAi()
            "sync"->{if(!sheets.configured||sheets.busy)return false;refreshSheets()}
            "editTask"->{
                if(task==null || !task.isActionable())return false
                editor=task;editOpen=true
            }
            "calendarEvent"->{
                if(task==null)return false
                val start=date.atTime(task.time?:java.time.LocalTime.of(9,0)).atZone(java.time.ZoneId.systemDefault())
                val calendar=android.content.Intent(android.content.Intent.ACTION_INSERT,android.provider.CalendarContract.Events.CONTENT_URI)
                    .putExtra(android.provider.CalendarContract.Events.TITLE,task.title)
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME,start.toInstant().toEpochMilli())
                    .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,start.plusMinutes(WeeklyPlanner.minutes(task).toLong()).toInstant().toEpochMilli())
                context.startActivity(calendar)
            }
            "startFocus","stopwatch"->{
                if(busy || tasks.size>1 || tasks.any{!it.isActionable()||it.reminder||it.extra.archived})return false
                if(command.name=="stopwatch" || dayFocus.enabled(currentDate)){
                    if(task==null)return false
                    openFocus.start(task.id,currentDate)
                }else if(!timer.startForTask(task?.id.orEmpty(),task?.categoryKey().orEmpty()))return false
                homeTab(4)
            }
            "pause","resume"->{
                if(!busy || (if(openFocus.active)openFocus.running else timer.running)!=(command.name=="pause"))return false
                if(openFocus.active)openFocus.toggle() else timer.startPause()
            }
            "finish"->{if(!busy)return false
                if(openFocus.active)openFocus.finish(timer)else timer.finishEarly()}
            "resetTimer"->{if(openFocus.active)return false;timer.reset()}
            "priorities"->{
                if(tasks.size !in 1..2 || tasks.any{it.reminder||!it.isActionable()||!it.occurs(date)||it.isDone(date)})return false
                dayFocus.choose(date,tasks.map{it.id})
            }
            "timer"->{
                val v=value.split(",").map{it.trim().toIntOrNull()?:return false}
                if(busy || v.size!=4 || v[0] !in 1..180 || v[1] !in 1..60 || v[2] !in 1..120 || v[3] !in 1..12)return false
                timer.configure(v[0],v[1],v[2],v[3])
            }
            "logWork","logRest"->{
                val minutes=value.toIntOrNull()?:return false
                if(minutes !in 1..1440 || date>currentDate)return false
                val work=command.name=="logWork"
                timer.recordManual(date,if(work)ActivityKind.MANUAL_WORK else ActivityKind.MANUAL_REST,minutes,if(work)Area.OTHER else Area.REST)
            }
            "quietHours","workingHours"->{
                val v=value.split(",").map{it.trim().toIntOrNull()?:return false}
                val key=if(command.name=="quietHours")"quiet" else "working"
                if(v.size!=2 || v[0] !in 0..23 || v[1] !in (if(key=="quiet")0..23 else v[0]+1..24))return false
                prefs.edit().putInt(key+"Start",v[0]).putInt(key+"End",v[1]).apply()
            }
            "theme"->{
                if(value !in setOf("light","dark","system"))return false
                appTheme=value;prefs.edit().putString("theme",value).apply()
            }
            "language"->{
                if(value !in languageNames)return false
                appLanguage=value;prefs.edit().putString("language",value).apply()
            }
            "briefingHour"->{
                val hour=value.toIntOrNull()?:return false
                if(hour !in 6..12)return false
                proactive.updateHour(hour);DeviceFeatures.scheduleBriefing(context)
            }
            "minimal","compact","adaptive","dayFocus","automaticMoves","suggestions","briefing","adaptiveAlerts","taskReminders","focusAlerts","autoBreak"->{
                if(value!="on" && value!="off")return false
                when(command.name){
                    "minimal"->{minimal=on;prefs.edit().putBoolean("minimal",on).apply()}
                    "compact"->{compactTasks=on;prefs.edit().putBoolean("compactTasks",on).apply()}
                    "adaptive"->{adaptive.enable(on);AdaptiveAlerts.schedule(context)}
                    "automaticMoves"->adaptive.move(on)
                    "suggestions"->proactive.updateEnabled(on)
                    "briefing"->{proactive.updateBriefing(on);DeviceFeatures.scheduleBriefing(context)}
                    "adaptiveAlerts"->{adaptive.notify(on);AdaptiveAlerts.schedule(context)}
                    "taskReminders","focusAlerts","autoBreak"->{
                        prefs.edit().putBoolean(command.name,on).apply()
                        DeviceFeatures.refresh(context,state)
                        if(command.name=="focusAlerts")DeviceFeatures.scheduleFocus(context,timer.end)
                    }
                    "dayFocus"->{if(busy)return false;dayFocus.setEnabled(date,on)}
                }
            }
            else->return false
        }
        return true
    }
    fun applyAi(proposal:AiProposal,selected:Set<Int>):Boolean{
        val protected=protectedFocusIds()
        if(!AiPlanner.eligible(state,proposal,protected).containsAll(selected))return false
        val ops=proposal.selectedOps(selected)
        ops.singleOrNull()?.command?.let{return runCatching{runAiCommand(it)}.getOrDefault(false)}
        if(importCandidate!=null || readBlocked || saveFailed)return false
        val next=AiPlanner.apply(state,proposal,selected,protected)?:return false
        if(!commit(next,track=true,origin="AI"))return false
        lastAiChanges=if(ops.any{it.reverse==null})null else AiUndo(proposal.selectedTasks(selected),ops)
        return true
    }
    val activeIds=protectedFocusIds()
    val activeMinutes=if(openFocus.active)(openFocus.elapsed/60).toInt() else if(timer.phase==Phase.FOCUS&&(timer.running||timer.remaining!=timer.duration))((timer.duration-timer.remaining)/60).toInt().coerceAtLeast(0) else 0
    val adaptiveRecords=remember(timer.revision){timer.records()}
    val examples=remember(actionable,adaptiveRecords){
        val actual=adaptiveRecords.filter{it.kind.focus&&it.taskId.isNotEmpty()}.groupBy{it.taskId}
        actionable.map { task->
            val samples=actual[task.id].orEmpty().filter{it.day in task.completed}
                .groupBy{it.day}.values.map{entries->entries.sumOf{it.minutes}}.sorted()
            if(samples.isEmpty())task else task.copy(minutes=samples[samples.size/2].coerceIn(1,1440))
        }
    }
    val adaptiveLoad=remember(state.checkins,adaptiveRecords,adaptiveDay,activeMinutes,timer.revision){AdaptiveEngine.estimate(state,adaptiveDay,adaptiveRecords,timer.minutes(adaptiveDay),activeMinutes)}
    val preferredIds=dayFocus.priorities(adaptiveDay)
    val adaptivePlan=remember(state,adaptiveDay,adaptiveMinute,adaptiveLoad,preferredIds,activeIds,adaptiveRecords){
        val tracked=adaptiveRecords.filter{it.day==adaptiveDay&&it.kind.focus}.groupBy{it.taskId}.mapValues{(_,v)->v.sumOf{it.minutes}}
        AdaptiveEngine.plan(state,adaptiveDay,adaptiveMinute,adaptiveLoad,preferredIds,activeIds,tracked)
    }
    val focusBusy=openFocus.active||timer.running||timer.remaining!=timer.duration
    val nowPriorities = preferredIds.ifEmpty { if (adaptive.enabled) adaptivePlan.priorities else emptyList() }
    val choices = remember(actionable,currentDate,adaptiveMinute,nowPriorities,tab,state.checkins,filterNow,adaptiveRecords,state.goals) {
        if (tab==0) suggestedTasks(actionable,currentDate,adaptiveMinute,nowPriorities,state.checkins.find{it.date==currentDate},adaptiveRecords,GoalProjects.needByTask(state,currentDate)).filter { choice ->
            val t=choice.task
            when(filterNow){
                "Low energy"->t.details.difficulty==1 || (t.details.difficulty==0 && t.minutes in 1..15)
                "Deep work"->t.minutes>=45 || t.details.difficulty==3
                else->filterNow.toIntOrNull()?.let { WeeklyPlanner.minutes(t)<=it }?:true
            }
        } else emptyList()
    }
    var skipped by rememberSaveable(currentDate) { mutableStateOf(emptyList<String>()) }
    // Cycle through the remaining tasks even if the last unskipped task
    // was completed or moved while the user was looking at it.
    var lastFeature by remember(currentDate,tab) { mutableStateOf<NowTask?>(null) }
    val settling = lastFeature?.takeIf { recent[it.task.id]==it.occurrence }
    val suggestion = settling ?: choices.firstOrNull { it.task.id !in skipped }
        ?: choices.minByOrNull { skipped.indexOf(it.task.id) }
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val pinTask = config.screenHeightDp >= 760 && config.fontScale <= 1.2f
    val floatingTask = tab == 0 && pinTask && (focusBusy || suggestion != null)
    val density = LocalDensity.current
    var headingHeight by remember { mutableStateOf(0.dp) }
    val nowCard: @Composable () -> Unit = {
        if (focusBusy) ActiveSession(timer,openFocus,actionable) { homeTab(4) }
        else if (suggestion != null) {
            val task = suggestion.task
            DoNowCard(suggestion,cutting=settling!=null,
                edit={editor=task;editOpen=true},
                complete={lastFeature=suggestion;toggleTask(task.id,suggestion.occurrence)},
                start={
                    if (dayFocus.enabled(currentDate)) { openFocus.start(task.id,currentDate); haptic.play(Cue.Start) }
                    else if(timer.startForTask(task.id,task.categoryKey()))haptic.play(Cue.Start)
                },
                skip=if (choices.size<2) null else ({
                    haptic.play(Cue.Select)
                    skipped = (skipped - task.id) + task.id
                }))
        }
    }
    LaunchedEffect(sleepOpen,foreground,adaptive.enabled,adaptive.autoMove,adaptivePlan,focusBusy,readBlocked,saveFailed,sheets.busy,editOpen,checkOpen,settings,planOpen,weekPlanOpen,adaptivePreview,tool,toolsFor,guideOpen){
        if(sleepOpen||guideOpen||!foreground||!adaptive.enabled||tool.isNotBlank()||toolsFor!=null||focusBusy||readBlocked||saveFailed||sheets.busy||editOpen||checkOpen||settings||planOpen||weekPlanOpen||adaptivePreview!=null)return@LaunchedEffect
        if(adaptive.autoMove&&adaptivePlan.moves.isNotEmpty()&&!adaptive.lastMoved(adaptiveDay)){
            val nextState=AdaptiveEngine.apply(state,adaptivePlan,adaptiveDay,protectedFocusIds())
            if(nextState!=null&&commit(nextState,track=true,origin="Adaptive day")){
                adaptive.markMoved(adaptiveDay)
                scope.launch{snackbar.showSnackbar(tr("Flexible tasks adjusted · ","柔軟なタスクを調整・")+adaptivePlan.moves.size)}
            }
        }
    }
    adaptivePreview?.let{preview->AdaptiveMoveDialog(state,preview,{adaptivePreview=null},{
        val nextState=if(focusBusy||readBlocked||saveFailed)null else AdaptiveEngine.apply(state,preview,LocalDate.now(),protectedFocusIds())
        adaptivePreview=null
        if(nextState!=null)commit(nextState,track=true,origin="Adaptive day")
        else error=tr("The plan changed. Review the latest adjustments.","計画が変更されました。最新の調整を確認してください。")
    })}
    LaunchedEffect(foreground,currentDate,adaptiveMinute.hour,proactive.hour,morningEnabled,morningShown,morningReviewed,routeBlocked,focusBusy,readBlocked,saveFailed,fullFocus,adaptivePreview,importCandidate,remove,removeGoal,connectionOpen,conflictsOpen,activity.widgetRoute){
        if(foreground && morningEnabled && adaptiveMinute.hour>=proactive.hour && morningShown!=currentDate.toString() &&
            !sleepOpen && SleepJournal.read(context).since==0L &&
            !(morningReviewed==currentDate.toString() && state.checkins.any{it.date==currentDate}) &&
            !routeBlocked && !focusBusy && !readBlocked && !saveFailed && !fullFocus && adaptivePreview==null && importCandidate==null && remove==null && removeGoal==null && !connectionOpen && !conflictsOpen && activity.widgetRoute==null){
            morningShown=currentDate.toString()
            prefs.edit().putString("morningShown",morningShown).apply()
            homeTab(0);planOpen=true
        }
    }
    LaunchedEffect(planOpen,checkOpen,day){
        if((planOpen||checkOpen)&&day==currentDate&&morningShown!=day.toString()){
            morningShown=day.toString();prefs.edit().putString("morningShown",morningShown).apply()
        }
    }
    if(guideOpen) StartupGuide(::closeGuide)
    else if(planOpen || (checkOpen && day>=currentDate)) DailyPlanDialog(state,day,{planOpen=false;checkOpen=false},{plan->
        val next=if(plan.slots.any{it.task.id in protectedFocusIds()})null else DailyPlanner.apply(state,plan)
        if(next!=null&&((next==state&&!readBlocked&&!saveFailed)||commit(next,track=true,origin="Daily plan"))){
            haptic.play(Cue.Confirm)
            planOpen=false;checkOpen=false;markReviewed(day)
            scope.launch{snackbar.showSnackbar(if(plan.slots.isEmpty())tr("Plan applied · existing schedule confirmed","計画を適用しました・現在の予定を確定") else tr("Plan applied · ","計画を適用しました・")+plan.slots.size+tr(" tasks scheduled","件のタスク"))}
        }else {planOpen=false;checkOpen=false;error=tr("Tasks changed or saving failed. Generate the plan again.","タスクが変更されたか、保存に失敗しました。計画を再作成してください。")}
    },openWeek={planOpen=false;checkOpen=false;weekOpenedFromDay=true;weekPlanOpen=true},protectedIds=protectedFocusIds(),
        saveCheck={c->commit(state.copy(checkins=state.checkins.filterNot{it.date==c.date}+c))},
        keepSchedule={markReviewed(day);planOpen=false;checkOpen=false})
    else if(weekPlanOpen) WeeklyPlanDialog(state,maxOf(day,LocalDate.now()),{weekPlanOpen=false;planOpen=weekOpenedFromDay;weekOpenedFromDay=false},{plan->
        val activeIds=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet()
        val next=if(plan.assignments.keys.any{it in activeIds})null else WeeklyPlanner.apply(state,plan)
        if(next!=null&&commit(next,track=true,origin="Weekly plan")){
            haptic.play(Cue.Confirm)
            plan.days.filter{it.tasks.isNotEmpty()}.forEach{d->dayFocus.choose(d.date,d.tasks.map{it.id});dayFocus.setEnabled(d.date,true)}
            weekPlanOpen=false
        }else{weekPlanOpen=false;error=tr("Tasks changed. Generate the plan again.","タスクが変更されました。計画を再作成してください。")}
    },protectedIds=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet())
    else if(fullFocus && tab==4) {
        val openId=if(openFocus.active)openFocus.taskId else fullStopwatchId
        val label=actionable.firstOrNull { it.id==(openId ?: timer.taskId) }?.displayTitle()
        FocusDisplay(activity.window,timer,if(openId!=null)openFocus else null,openId,label) { fullFocus=false }
    }
    // Keep ongoing work (notably an AI request) alive beneath settings.
    // The covered scaffold should not draw or expose accessibility targets.
    else Scaffold(containerColor = Color.Transparent, contentColor=MaterialTheme.colorScheme.onSurface,
        snackbarHost={SnackbarHost(snackbar)}, modifier=Modifier
            .then(if(settingsDestination) Modifier.clearAndSetSemantics {}.graphicsLayer { alpha=0f } else Modifier)
            .colorWash().statusBarsPadding(), topBar = {
        if(aiSettings) Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){MotionIconButton(onClick={closeAiSettings()}){Icon(SecretaryIcons.ArrowBack,tr("Back","戻る"))};Text(tr("Secretary AI","Secretary AI"),style=MaterialTheme.typography.titleLarge)}
        else if(tab==0) Column {
            Column(Modifier.onSizeChanged { headingHeight = with(density) { it.height.toDp() } }) {
            TodayHeader(currentDate, onSleep={sleepOpen=true}, onSearch={openChild(6)},onAdd={addTask()},onSettings={aiSettingsFromChat=false;settingsPage="hub";settings=true})
            if(sheets.configured && (sheets.busy||sheets.pendingCount>0||sheets.failureCount>0))Text(sheets.status(),Modifier.padding(horizontal=18.dp).clickable{connectionOpen=true},style=MaterialTheme.typography.labelSmall,maxLines=1)
            }
            if (pinTask) Box(Modifier.padding(horizontal=16.dp).animateContentSize(travel())) { nowCard() }
        }
        else if(tab==1) MonthHeader(day,currentDate,select={calendarDate=it},add={addTask()})
        else if(tab in setOf(2,3,6)) Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
            MotionIconButton(onClick={back()}){Icon(SecretaryIcons.ArrowBack,tr("Back","戻る"))}
            Text(when(tab) {
                2 -> tr("Goals & projects","目標・プロジェクト")
                3 -> tr("Statistics","統計")
                else -> tr("Task library","タスク一覧")
            },modifier=Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            if (tab==2) AddButton(tr("Add goal","目標を追加")) { goalEdit=null;goalOpen=true }
            if (tab==6) AddButton { addTask() }
        }
    },bottomBar={
        if(!aiSettings)Surface(Modifier.fillMaxWidth().retreatWithKeyboard().navigationBarsPadding().padding(horizontal=14.dp,vertical=8.dp),
            shape=RoundedCornerShape(50),color=secretaryColorScheme.surfaceContainerLow,shadowElevation=6.dp){
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp)){
                val cell=maxWidth/destinations.size
                val indicatorWidth=minOf(56.dp,(cell-6.dp).coerceAtLeast(24.dp))
                DestinationPill(selectedIndex,cell,indicatorWidth,secretaryColorScheme.primaryContainer)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    destinations.forEach{d->
                        val selected=flowSelected(tab)==d.tab
                        val iconColor by animateColorAsState(if(selected)secretaryColorScheme.onPrimaryContainer else muted,tone(),label="navigation icon")
                        val labelColor by animateColorAsState(if(selected)secretaryColorScheme.primary else muted,tone(),label="navigation label")
                        val interaction=remember{MutableInteractionSource()}
                        Column(Modifier.weight(1f).heightIn(min=60.dp).secretaryPress(interaction).clip(RoundedCornerShape(20.dp))
                            .clickable(interactionSource=interaction,indication=null){
                                if(tab!=d.tab)haptic.play(Cue.Select)
                                if (tab == d.tab) {
                                    reselected++
                                    if (tab==1) calendarDate=null
                                }
                                homeTab(d.tab)
                            }
                            .semantics{this.selected=selected;role=Role.Tab},
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Top){
                            Box(Modifier.height(40.dp).fillMaxWidth(),contentAlignment=Alignment.Center){DestinationIcon(d.icon,selected,iconColor)}
                            val labelStyle=MaterialTheme.typography.labelSmall.copy(fontSize=11.sp,letterSpacing=0.sp,fontWeight=FontWeight.SemiBold)
                            val measurer=androidx.compose.ui.text.rememberTextMeasurer()
                            val naturalWidth=remember(d.title,labelStyle,measurer){measurer.measure(d.title,labelStyle).size.width}
                            val available=with(androidx.compose.ui.platform.LocalDensity.current){(cell-3.dp).toPx()}
                            val scale=(available/naturalWidth.coerceAtLeast(1)).coerceIn(.85f,1f)
                            Text(d.title,modifier=Modifier.fillMaxWidth().padding(horizontal=1.dp),maxLines=1,softWrap=false,
                                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                                style=labelStyle.copy(fontSize=11.sp*scale),color=labelColor,
                                fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }) { padding ->
        CompositionLocalProvider(LocalDockPadding provides padding, LocalTaskTools provides {task,date->toolsFor=task to date}){
        val aiVisible=tab==5 || aiSettings
        // Reserve the two overlays at the ends of the scroll range, never as
        // hard viewport boundaries. Keep only the title outside the list.
        val top = padding.calculateTopPadding()
        val titleSpace = if (floatingTask && headingHeight > 0.dp) minOf(headingHeight, top) else top
        val viewport = Modifier.padding(top=titleSpace)
            .padding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal).asPaddingValues())
        RetainedAiPanel(aiVisible) {
            Box(if(aiVisible) Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal=16.dp).secretaryArrival(aiSettings,arrivalDirection) else Modifier) {
                ChatGptConnectionPanel(aiVisible,state,timer,dayFocus,protectedFocusIds(),lastAiChanges!=null,settingsOnly=aiSettings,
                    onLocalAction={ action->when(action){
                        "sleep"->sleepOpen=true
                        "plan"->{homeTab(0);checkOpen=true}
                        "capture"->{homeTab(0);tool="capture"}
                    }},onOpenSettings={aiSettingsFromChat=true;settingsPage="ai";settings=true},sharedSession=sharedAiSession,undo=::undoAi,applyProposal=::applyAi)
            }
        }
        if(tab==7&&!aiSettings) ReferenceLists(referenceItems,CollectionCatalog.visibleRecords(state),state.listOrder,state.pendingSync.keys,state.collectionPending,collectionConflicts,catalogSupported,viewport.consumeWindowInsets(padding).imePadding().secretaryArrival(tab,arrivalDirection),onExit={back()},createTask={entry->seed=entry.title;editor=null;editOpen=true},saveOrder={order->commit(state.copy(listOrder=order))},save={t->commit(state.copy(tasks=state.tasks.filterNot{it.id==t.id}+t),track=true)},remove={remove=it},changeCollection={record->commit(CollectionCatalog.change(state,record))},resolveCollection={conflict,keep->commit(CollectionCatalog.resolve(state,conflict,keep));collectionConflicts=collectionConflicts.filterNot{it.id==conflict.id}})
        else if(aiVisible) Unit
        else if(tab==6) screens.SaveableStateProvider(6) { TaskLibrary(
            actionable, state.pendingSync.keys, viewport.consumeWindowInsets(padding).imePadding().secretaryArrival(tab,arrivalDirection), reset=libraryReset, categories=taskOptions,
            edit={editor=it;editOpen=true},
            openDay={task->
                calendarDate = if(task.repeat!=Repeat.NONE && task.occurs(currentDate)) currentDate else task.date
                if (libraryCompleted(task)) showDone=true
                openChild(1)
            },
            remove={remove=it},
            toggle={task->toggleTask(task.id,task.date)},recent=recent.keys.toSet(),
            skip=::skipOccurrence,
            restoreSkipped={task,slot->
                val saved=state.tasks.find{it.id==task.id}
                if(saved!=null && saved.sameRevision(task) && saved.isSkipped(slot))
                    commit(state.copy(tasks=state.tasks.map{if(it.id==saved.id)saved.unskip(slot) else it}),track=true)
            }
        ) }
        else {
        screens.SaveableStateProvider(tab){
        val screen=tab
        // Each displayed date owns its own list and item identities. Never animate rows
        // from different dates into one another, and never reuse a scrolled list position.
        AnimatedContent(
            targetState=if(screen in 0..1)day else null,
            modifier=viewport.fillMaxSize().secretaryArrival(tab,arrivalDirection),
            transitionSpec={
                val forward=initialState==null||targetState==null||targetState!!>=initialState!!
                pageTransition(if(forward) 1 else -1, dateTravel)
            },label="schedule date transition"
        ){targetDay->
        val displayDay=targetDay?:day
        val recentIds=recent.filterValues{it==displayDay}.keys.toSet()
        val onDay = remember(actionable,displayDay,recentIds) { actionable.filter{it.occurs(displayDay)}.sortedWith(compareBy<Task>{it.isDone(displayDay)&&it.id !in recentIds}.thenBy{it.time?:LocalTime.MAX}.thenByDescending{it.extra.pinned}.thenByDescending{it.priority}) }
        val overdue=remember(actionable,displayDay,recent.toMap()){actionable.mapNotNull{task->task.overdueOn(displayDay,recent[task.id])?.let{task to it}}}
        val backlog=remember(actionable,recent.toMap()){actionable.filter{it.unscheduled&&!it.skippedOneOff()&&(!it.isDone(it.date)||recent[it.id]==it.date)}}
        val suggestionsForDay=remember(state,displayDay,appLanguage){localizedSuggestions(state,displayDay)}
        val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
        var lastReselection by remember { mutableIntStateOf(reselected) }
        LaunchedEffect(reselected) {
            if (lastReselection!=reselected) {
                lastReselection=reselected
                scroll.animateScrollToItem(0)
            }
        }
        LazyColumn(Modifier.fillMaxSize().featherViewport(padding.calculateBottomPadding(), top-titleSpace), state=scroll,
            contentPadding = PaddingValues(start=18.dp, end=18.dp,
                top=top-titleSpace+(if(floatingTask) 16.dp else 8.dp),
                bottom=padding.calculateBottomPadding()+24.dp), verticalArrangement = Arrangement.spacedBy(if(compactTasks)6.dp else 12.dp)) {
            when(screen) {
                0, 1 -> {
                    val agenda = if (screen == 0) onDay.filterNot { it.id in legacyBreakIds && !it.isDone(displayDay) } else onDay
                    val unfinished = agenda.filter { !it.isDone(displayDay) || it.id in recentIds }
                    val completed = agenda.filter { it.isDone(displayDay) && it.id !in recentIds }
                    val focusRequested = screen==0 && dayFocus.enabled(displayDay)
                    val focused = focusRequested && !timer.running && timer.remaining==timer.duration
                    val priorityIds = if (adaptive.enabled && displayDay==adaptiveDay && !focusBusy && preferredIds.isEmpty())
                        adaptivePlan.priorities else dayFocus.priorities(displayDay)
                    val eligible = unfinished.filter { !it.reminder && !it.isDone(displayDay) }
                    val priorities = priorityIds.mapNotNull { id -> eligible.find { it.id==id } }
                    val next = suggestion?.task
                    val other = unfinished.filter { it !in priorities }
                    val scheduled = other.filter { it.reminder || it.time != null }
                    val flexible = other.filter { it !in scheduled }
                    val agendaOrder = if (focused) priorities + scheduled + flexible + completed else agenda
                    val nextBreak = if (screen == 0) AgendaBreak.next(agendaOrder, displayDay, breakAcknowledged) else null
                    val breakAfter = nextBreak?.remaining?.lastOrNull()?.id

                    fun advanceBreak(skip: Boolean) {
                        val fresh = AgendaBreak.next(agendaOrder, displayDay, breakAcknowledged) ?: return
                        if(!skip && !fresh.ready)return
                        val previous=breakAcknowledged
                        val updated=previous+(fresh.completed+fresh.remaining).map{it.id}
                        fun saveBreak(ids:Set<String>){
                            breakAcknowledged=ids
                            prefs.edit().putString("agendaBreakDate",displayDay.toString())
                                .putStringSet("agendaBreakTasks",ids).apply()
                        }
                        saveBreak(updated)
                        haptic.play(if(skip)Cue.Stop else Cue.Confirm)
                        if(skip){
                            snackbar.currentSnackbarData?.dismiss()
                            scope.launch {
                                val result=snackbar.showSnackbar(tr("Break skipped","休憩をスキップしました"),
                                    actionLabel=tr("Undo","元に戻す"),duration=SnackbarDuration.Long)
                                if(result==SnackbarResult.ActionPerformed &&
                                    prefs.getString("agendaBreakDate",null)==displayDay.toString() &&
                                    prefs.getStringSet("agendaBreakTasks",emptySet())==updated)saveBreak(previous)
                            }
                        }
                    }
                    fun LazyListScope.breakCard() {
                        val rest = nextBreak ?: return
                        item(key = "agenda-break:$displayDay") {
                            AgendaBreakCard(rest, onDone = {advanceBreak(false)}, onSkip={advanceBreak(true)}, modifier = rowMotion())
                        }
                    }

                    val startFocus: (Task) -> Unit = { task ->
                        if (focused) {openFocus.start(task.id,displayDay);haptic.play(Cue.Start)} else if(timer.startForTask(task.id,task.categoryKey()))haptic.play(Cue.Start)
                    }
                    fun LazyListScope.agendaEntries(entries: List<Task>, priority: Boolean = false, allowFocus: Boolean = false) {
                        for (task in entries) {
                            item(key = task.id) {
                                val canFocus = allowFocus && !focusBusy && !task.reminder && !task.isDone(displayDay)
                                TaskCard(taskOptions,task,displayDay,{skipOccurrence(task,displayDay)},{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},
                                    {move=task},{remove=task},
                                    rowMotion().iceCut(task.id in recentIds),
                                    highlight=priority || (!focused && screen==0 && task.id==next?.id),
                                    start=if(canFocus) ({startFocus(task)}) else null)
                            }
                            if (task.id == breakAfter) breakCard()
                        }
                    }
                    if (screen==0) {
                        if (!pinTask && (focusBusy || suggestion!=null)) item { nowCard() }
                        item {
                            Strip {
                                TonalAction({tool="capture"},contentPadding=PaddingValues(horizontal=14.dp)){
                                    Icon(SecretaryIcons.Add,null,Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("Quick add","クイック追加"))
                                }
                                MotionOutlinedButton({tool="inbox"}){Text(tr("Inbox","受信箱")+" · ${backlog.size}")}
                                MotionOutlinedButton({tool="habits"}){Text(tr("Habits","習慣")+" · ${onDay.count{it.details.habit&&it.isDone(displayDay)}}/${onDay.count{it.details.habit}}")}
                                MotionOutlinedButton({tool="week"}){Text(tr("Week","週"))}
                                MotionOutlinedButton({settingsPage="obsidian";settings=true}){Text("Obsidian")}
                                MotionOutlinedButton({tool="review"}){Text(tr("Review","振り返り"))}
                                MotionFilterChip(minimal,{minimal=!minimal;filterNow="Any";prefs.edit().putBoolean("minimal",minimal).apply()},{Text(tr("Minimal","シンプル"))})
                            }
                        }
                        item(key="today-summary") {
                            val stats=remember(state,displayDay,adaptiveRecords,timer.revision,focusRequested){
                                Analytics.build(state,displayDay,1,adaptiveRecords,timer::minutes,dayFocus::enabled).days.single()
                            }
                            val upcoming=unfinished.filterNot{it.isDone(displayDay)}.filter{it.time?.isAfter(adaptiveMinute)==true}.minByOrNull{it.time!!}
                            DaySummary(displayDay,agenda,stats,upcoming,state.checkins.any{it.date==displayDay},
                                morningReviewed==displayDay.toString(),routine={checkOpen=true},statistics={openChild(3)})
                        }
                        if(!minimal)item {
                            Strip { listOf("Any","5","15","30","Low energy","Deep work").forEach{label->
                                MotionFilterChip(filterNow==label,{filterNow=label},{Text(if(label.toIntOrNull()!=null)minutesLabel(label.toInt()) else tr(label,when(label){
                                    "Any"->"すべて";"Low energy"->"低エネルギー";else->"集中作業"
                                }))})
                            }}
                            if(filterNow!="Any" && choices.isEmpty())Text(tr("No matching tasks. Try another filter.","一致するタスクはありません。"))
                            if(adaptiveMinute.hour>=19)MotionTextButton({tool="review"}){Text(tr("Evening review · prepare tomorrow","夜の振り返り・明日の準備"))}
                        }
                        item {
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                Text(tr("Agenda","予定"),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                                Text(tr("Day focus","一日集中"),style=MaterialTheme.typography.labelLarge,color=muted)
                                Spacer(Modifier.width(8.dp))
                                TouchSwitch(focusRequested,{dayFocus.setEnabled(displayDay,it)},enabled=!focusBusy,
                                    modifier=Modifier.semantics { contentDescription=tr("Day focus","一日集中") })
                            }
                        }
                        if (focused) item {
                            var picking by remember { mutableStateOf(false) }
                            MotionOutlinedButton(onClick={picking=true},modifier=Modifier.fillMaxWidth()) {
                                Text(tr("Choose priorities","優先事項を選択")+" ("+priorities.size+"/2)")
                            }
                            if (picking) DayPriorityPicker(eligible,priorityIds,{picking=false},{ids->dayFocus.choose(displayDay,ids);picking=false})
                        }
                    } else {
                        item { Strip {
                            MotionOutlinedButton({tool="week"}){Text(tr("Week & timeline","週間予定と時間割"))}
                            MotionOutlinedButton({tool="capture"}){Text(tr("Quick add","クイック追加"))}
                            MotionOutlinedButton({tool="deadlines"}){Text(tr("Deadlines","締め切り"))}
                        }}
                        item { MonthCalendar(displayDay,currentDate,actionable) { calendarDate=it } }
                        item {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                MotionIconButton(onClick={calendarDate=displayDay.minusDays(1)}){Icon(SecretaryIcons.ChevronLeft,tr("Previous day","前日"))}
                                Text(agendaDate(displayDay),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                MotionIconButton(onClick={calendarDate=displayDay.plusDays(1)}){Icon(SecretaryIcons.ChevronRight,tr("Next day","翌日"))}
                            }
                        }
                    }
                    if (breakAfter == null) breakCard()
                    if(unfinished.isEmpty() && nextBreak == null)item{
                        Text(if(agenda.isEmpty())tr("Nothing scheduled. Tap + to add a task.","予定はありません。＋で追加できます。")else tr("No remaining scheduled tasks.","未完了の予定タスクはありません。"),color=muted,style=MaterialTheme.typography.bodyMedium)
                    }
                    val seriesOnDay=onDay.filter{it.repeat!=Repeat.NONE}
                    val possibleCopies=unfinished.filter{copy->
                        copy.id !in protectedFocusIds() && seriesOnDay.count{copy.postponedDuplicateOf(it)}==1
                    }
                    if(possibleCopies.isNotEmpty())item{
                        MotionOutlinedButton({remove=possibleCopies.first()}){
                            Text(tr("Review possible duplicate","重複の可能性を確認")+" · "+possibleCopies.first().displayTitle())
                        }
                    }
                    if(focused){
                        item{FlowSectionTitle(tr("Main priorities","主な優先事項"),priorities.size)}
                        agendaEntries(priorities, priority = true, allowFocus = true)
                        if(scheduled.isNotEmpty()){
                            item{FlowSectionTitle(tr("Scheduled & reminders","予定・リマインダー"),scheduled.size)}
                            agendaEntries(scheduled)
                        }
                        if(flexible.isNotEmpty()){
                            item{FlowSectionTitle(tr("Other tasks","その他のタスク"),flexible.size,showOtherFocusTasks,{showOtherFocusTasks=!showOtherFocusTasks})}
                            if(showOtherFocusTasks) agendaEntries(flexible)
                            else agendaEntries(flexible.take(flexible.indexOfFirst { it.id == breakAfter } + 1))
                        }
                    } else agendaEntries(unfinished, allowFocus = screen == 0)
                    if(screen==1) item {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            MotionTextButton(onClick={checkOpen=true}) { Text(if(displayDay>=currentDate)tr("Daily routine","毎日のルーティン")else tr("Check-in","振り返り")) }
                        }
                    }
                    if(completed.isNotEmpty()){
                        item{FlowSectionTitle(tr("Completed","完了"),completed.size,showDone,{showDone=!showDone})}
                        if(showDone)items(completed,key={it.id}){task->TaskCard(taskOptions,task,displayDay,{skipOccurrence(task,displayDay)},{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},rowMotion())}
                    }
                    if(!minimal && screen == 0 && overdue.isNotEmpty()) { item { FlowSectionTitle(tr("Overdue","期限超過"),overdue.size) }; items(overdue, key = { "overdue-${it.first.id}" }) { (task,slot) -> TaskCard(taskOptions,task, slot, {skipOccurrence(task,slot)}, { toggleTask(task.id,slot) }, { editor = task; editOpen = true }, { move = task }, { remove = task },rowMotion().iceCut(recent[task.id]==slot)) } }
                    if(!minimal && screen == 0) {
                        if(backlog.isNotEmpty()) {
                            item { FlowSectionTitle(tr("Unscheduled","日付なし"),backlog.size,showBacklog,{showBacklog=!showBacklog}) }
                            if(showBacklog)items(backlog,key={"backlog-${it.id}"}) { task -> TaskCard(taskOptions,task,task.date,{skipOccurrence(task,task.date)},{toggleTask(task.id,task.date)},{editor=task;editOpen=true},{move=task},{remove=task},rowMotion().iceCut(recent[task.id]==task.date)) }
                        }
                    }
                    if(!minimal&&screen==0&&displayDay==adaptiveDay&&adaptive.enabled)item{
                        AdaptiveCard(adaptiveLoad,adaptivePlan,focusBusy,{adaptivePreview=adaptivePlan},{checkOpen=true},{dayFocus.choose(displayDay,adaptivePlan.priorities);dayFocus.setEnabled(displayDay,true)})
                    }
                    if(!minimal&&screen==0&&displayDay==LocalDate.now()&&proactive.enabled)item{
                        val tracked=Analytics.build(state,displayDay,1,adaptiveRecords,timer::minutes,dayFocus::enabled).days.single()
                        val nudges=Proactive.review(state,displayDay,priorityIds,focusRequested,tracked.work,tracked.recordedRest).filterNot{it.kind==NudgeKind.CHECK_IN||proactive.hidden(displayDay,it.kind)}
                        ProactiveCard(nudges,{kind->when(kind){
                            NudgeKind.CHECK_IN->checkOpen=true
                            NudgeKind.PRIORITIES->proactivePriorityPicker=true
                            NudgeKind.DEADLINE,NudgeKind.OVERDUE->openChild(6)
                            else->if(focusRequested){weekOpenedFromDay=false;weekPlanOpen=true}else planOpen=true
                        }},{proactive.dismiss(displayDay,it)})

                    }
                    if(screen==1){
                        if(proactive.enabled&&displayDay!=LocalDate.now()&&suggestionsForDay.isNotEmpty())item{FlowSectionTitle(tr("Suggestions","おすすめ"),suggestionsForDay.size,showSuggestions,{showSuggestions=!showSuggestions});if(showSuggestions)Section{suggestionsForDay.forEach{Text(it,style=MaterialTheme.typography.bodyMedium)}}}
                    }
                }
                2 -> {
                    item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(tr("Connect daily work to long-term outcomes.","毎日の作業を長期目標につなげます。"),style=MaterialTheme.typography.bodySmall,color=muted)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            WorkspaceTile(SecretaryIcons.Flag,tr("Time goal","時間目標"),state.goals.count{!it.archived&&it.kind==GoalKind.TIME}.toString(),{goalEdit=Goal(title="",target=600,area=Area.JAPANESE);goalOpen=true},Modifier.weight(1f))
                            WorkspaceTile(SecretaryIcons.FolderOpen,tr("Project","プロジェクト"),state.goals.count{!it.archived&&it.kind==GoalKind.PROJECT}.toString(),{goalEdit=Goal(title="",target=600,area=Area.PROJECT,kind=GoalKind.PROJECT);goalOpen=true},Modifier.weight(1f))
                        }
                    }}
                    val activeGoals=state.goals.filter{!it.archived}
                    if(activeGoals.isEmpty())item{Text(tr("Create a time goal or a project to get started.","時間目標またはプロジェクトを作成しましょう。"),style=MaterialTheme.typography.bodyMedium,color=muted)}
                    if(state.goals.any{it.archived})item{Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Show archived","保管済みを表示"),Modifier.weight(1f));TouchSwitch(showArchivedGoals,{showArchivedGoals=it})}}
                    items(state.goals.filter{!it.archived||showArchivedGoals},key={it.id}){g->
                        GoalProjectCard(g,state.tasks,LocalDate.now(),{updated->commit(state.copy(goals=state.goals.map{if(it.id==updated.id)updated else it}))},{goalEdit=g;goalOpen=true},{removeGoal=g},{linkGoal=g.id},{task->editor=task;editOpen=true})
                    }
                }
                3 -> { item { AnalyticsScreen(state,timer,dayFocus,{checkOpen=true}) } }
                4 -> item {
                    val priorityMode=dayFocus.enabled(currentDate)
                    val useOpen = if(focusBusy) openFocus.active else stopwatch || priorityMode
                    Column(Modifier.fillMaxWidth().animateContentSize(travel()),
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if(!priorityMode) TimerModes(useOpen,focusBusy){stopwatch=it}
                    if (useOpen) {
                        val eligible = if(!priorityMode)focusChoices(actionable,currentDate).map{it.task}else tasksOn(actionable,currentDate).filter { !it.reminder && !it.isDone(currentDate) }
                        val ids = if (adaptive.enabled && preferredIds.isEmpty()) adaptivePlan.priorities else preferredIds
                        PriorityFocus(openFocus,timer,currentDate,eligible,ids,
                            actionable.find { it.id==openFocus.taskId }?.displayTitle(),
                            choose={dayFocus.choose(currentDate,it)}, onStats={openChild(3)},
                            categories=taskOptions,priorityMode=priorityMode,
                            expand={fullStopwatchId=it;fullFocus=true})
                    } else {
                        FocusHeader(timer,taskOptions,tr("Focus timer","集中タイマー"),true){
                            fullStopwatchId=null
                            fullFocus=true
                        }
                        FocusScreen(timer,actionable.filter{!it.reminder},onStats={openChild(3)})
                    }
                    }
                }
                8 -> item {
                    FlowMore(
                        onGo={openChild(it)}, onTool={tool=it},
                        onSettings={aiSettingsFromChat=false;settingsPage="hub";settings=true},
                        onCheckIn={checkOpen=true}, onDevice={androidOpen=true}, onSleep={sleepOpen=true},
                        connected=sheets.configured, busy=sheets.busy, allowSync=!readBlocked&&!saveFailed,
                        status=if(sheets.configured) sheets.status() else "",
                        connection={connectionOpen=true},
                        sync={if(syncConflicts.isNotEmpty()) conflictsOpen=true else refreshSheets()}
                    )
                }
                else -> {}
            }
        }

        }
        }
        }
    }
    }
    if(sleepOpen) SleepPanel({sleepOpen=false},{
        sleepOpen=false
        currentDate=LocalDate.now()
        homeTab(0)
        checkOpen=true
    })
    if(androidOpen) AndroidControls(context,{androidOpen=false},{DeviceFeatures.refresh(context,state);BackgroundSync.schedule(context)})
    fun taskStillCurrent(original: Task): Boolean {
        if (state.tasks.find { it.id == original.id } == original) return true
        error = tr("This task changed. Open it again to see the latest version.","タスクが変更されました。開き直して最新版を確認してください。")
        return false
    }
    fun showSavedDate(task: Task) {
        val source = history
        if (!task.unscheduled && task.date==day) return
        val message = if (task.unscheduled) tr("Saved without a date","日付なしで保存しました")
            else tr("Scheduled for ","予定日：")+task.date.format(DateTimeFormatter.ofPattern(tr("MMM d, yyyy","yyyy年M月d日"),Locale.forLanguageTag(appLanguage)))
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbar.showSnackbar(message,actionLabel=tr("View","表示"),duration=SnackbarDuration.Short)
            if (result==SnackbarResult.ActionPerformed && history==source && !editOpen && !settings && !checkOpen) {
                if (task.unscheduled) {
                    libraryReset++
                    if (tab!=6) { screens.removeState(6); openChild(6) }
                } else {
                    calendarDate=task.date
                    if (tab!=1) openChild(1)
                }
            }
        }
    }
    timer.completedSession?.let{ id->
        if(!guideOpen&&!editOpen&&!settings&&foreground&&!timer.running){
            val t=actionable.find{it.id==id}
            val date=if(t?.repeat==Repeat.NONE)t.date else timer.reviewedDay() ?: currentDate
            AlertDialog({timer.acknowledge()},title={Text("Focus complete")},text={
                Column{
                    Text(t?.title.orEmpty())
                    if(date!=currentDate)Text(date.toString())
                    if(t!=null && !t.isDone(date) && (t.occurs(date)||t.unscheduled))
                        MotionTextButton({toggleTask(id,date);timer.acknowledge()}){Text("Mark done")}
                    MotionTextButton({timer.acknowledge();timer.select(Phase.FOCUS);timer.startPause()}){Text("Continue focus")}
                    MotionTextButton({timer.acknowledge();timer.select(Phase.FOCUS);timer.attach("");homeTab(4)}){Text("Switch task")}
                }
            },confirmButton={MotionButton({timer.acknowledge();timer.startPause()}){Text("Take a break")}},
                dismissButton={MotionTextButton({timer.acknowledge()}){Text("Later")}})
        }
    }
    if(proactivePriorityPicker)DayPriorityPicker(tasksOn(actionable,currentDate).filter{!it.reminder&&!it.isDone(currentDate)},
        preferredIds,{proactivePriorityPicker=false},{dayFocus.choose(currentDate,it);proactivePriorityPicker=false;DeviceFeatures.refresh(context,state)})
    fun closeTool(){tool="";toolsFor=null}
    fun editTool(t:Task,new:Boolean=false){
        closeTool();creating=new;editor=t;editOpen=true
    }
    fun replaceTask(t:Task,changed:List<Task>){
        if(taskStillCurrent(t)&&commit(state.replaceScheduledTask(t,changed),track=true))toolsFor=null
    }
    if(tool.startsWith("revision:")){
        val t=state.tasks.find{it.id==tool.removePrefix("revision:")}
        ToolPanel("Schedule next review",::closeTool){
            if(t!=null)listOf(1L,3L,7L,14L).forEach{n->MotionTextButton({
                commit(state.copy(tasks=state.tasks+t.fresh(currentDate.plusDays(n))),track=true);closeTool()
            }){Text("${t.title} · +$n days")}}
        }
    }
    when(tool){
        "capture"->CapturePanel(day,actionable,::closeTool,{t->
            if(commit(state.copy(tasks=state.tasks+t),track=true)){closeTool();showSavedDate(t)}
        },{editTool(it,true)})
        "habits"->Habits(actionable,currentDate,::closeTool,{next->
            val old=actionable.find{it.id==next.id}
            if(old!=null)replaceTask(old,listOf(next))
        },{editTool(it)})
        "week"->WeekTimeline(actionable,day,adaptiveMinute,::closeTool,{editTool(it)},{t,d,target->replaceTask(t,t.postpone(d,target))})
        "review"->ReviewDay(actionable,adaptiveRecords,currentDate,::closeTool,{
            closeTool();calendarDate=currentDate.plusDays(1);homeTab(1);planOpen=true
        },{editTool(it)})
        "trash","organize","inbox","deadlines"->Organize(state,currentDate,when(tool){"trash"->"Trash";"inbox"->"Inbox";"deadlines"->"Deadlines";else->"All"},
            ::closeTool,{next->commit(next,track=true,origin="Organize")},{editTool(it)})
    }
    toolsFor?.let{(task,date)->
        TaskTools(task,date,actionable,::closeTool,{changed->replaceTask(task,changed)},{editTool(it,true)},{t->
            if(taskStillCurrent(t)){
                split=t to date
                editTool(t.fresh(date).copy(repeat=Repeat.NONE,interval=1,weekdays=emptySet(),monthDay=null,monthWeek=null,
                    monthWeekday=null,maxOccurrences=null,details=t.details.copy(habit=false)),true)
            }
        })
    }
    fun finishEditor(){editOpen=false;creating=false;split=null;seed="";editor=null}
    if(editOpen) TaskEditor(editor, day, seed, examples, taskOptions, ::finishEditor, { t ->
        val original = editor.takeUnless{creating}
        val current = state.tasks.find { it.id == t.id }
        val edited = if (current == null) t else t.copy(source = current.source)
        val source=split
        if (original != null && current?.sameRevision(original) != true) {
            haptic.play(Cue.Reject);taskStillCurrent(original);finishEditor()
        } else if(source!=null && !taskStillCurrent(source.first)) finishEditor()
        else {
            val next=state.tasks.map{item->
                if(item.id==t.id)edited else
                if(source!=null&&item.id==source.first.id)item.copy(skipped=item.skipped+source.second) else item
            }+(if(current==null)listOf(edited)else emptyList())
            if(commit(state.copy(tasks=next),track=true)){
                haptic.play(Cue.Confirm)
                finishEditor()
                if(original==null||original.date!=t.date||original.unscheduled!=t.unscheduled)showSavedDate(t)
            }
        }
    })
    if(checkOpen && day<currentDate) CheckEditor(day,state.checkins.find { it.date == day }, { checkOpen = false }, { c -> if(commit(state.copy(checkins = state.checkins.filterNot { it.date == c.date } + c))) checkOpen = false })
    if(goalOpen) GoalEditor(goalEdit,{ goalOpen = false }, { g -> if(commit(state.copy(goals = state.goals.filterNot { it.id == g.id } + g)))goalOpen = false })
    linkGoal?.let{id->state.goals.find{it.id==id}?.let{g->GoalTaskLinks(g,state.tasks,{linkGoal=null},{ids->if(commit(state.copy(goals=state.goals.map{if(it.id==id)it.copy(taskIds=ids)else it})))linkGoal=null})}}
    removeGoal?.let { g -> AlertDialog(onDismissRequest = { removeGoal = null }, title = { Text(tr("Delete goal?","目標を削除しますか？")) }, text = { Text(g.title+"\n"+tr("Linked tasks will not be deleted.","連携タスクは削除されません。")) }, confirmButton = { MotionTextButton(onClick = { commit(state.copy(goals = state.goals.filterNot { it.id == g.id })); removeGoal = null }) { Text(tr("Delete","削除")) } }, dismissButton = { MotionTextButton(onClick = { removeGoal = null }) { Text(tr("Cancel","キャンセル")) } }) }
    move?.let { t ->
        val occurrence = if(t.occurs(day)) day else t.overdueOn(day)?:t.date
        MoveDialog(maxOf(LocalDate.now(), occurrence), { move = null }, { target ->
            if (taskStillCurrent(t) && !t.isDone(occurrence) && (t.occurs(occurrence)||t.unscheduled)) {
                val changed = reschedule(t,occurrence,target).map { if(target>occurrence && (it.id!=t.id || t.repeat==Repeat.NONE) && !t.unscheduled) it.withExtra(it.extra.copy(moves=t.extra.moves+1)) else it }
                if (commit(state.replaceScheduledTask(t,changed),track=true)) showSavedDate(changed.last().copy(date=target))
            }
            move = null
        })
    }
    remove?.let { t ->
        AlertDialog(onDismissRequest = { remove = null },
            title = { Text(if(t.isActionable())tr("Delete task?","タスクを削除しますか？")else tr("Delete list item?","項目を削除しますか？")) },
            text = { Text(if(t.repeat == Repeat.NONE) t.displayTitle() else t.displayTitle()+"\n"+tr("The entire series and its history will be deleted.","シリーズと履歴がすべて削除されます。")) },
            confirmButton = { MotionTextButton(onClick = {
                if (taskStillCurrent(t) && commit(state.removeTask(t), track=true)) haptic.play(Cue.Confirm)
                remove = null
            }) { Text(tr("Delete","削除")) } },
            dismissButton = { MotionTextButton(onClick = { remove = null }) { Text(tr("Cancel","キャンセル")) } })
    }
    LaunchedEffect(timer,foreground) {
        while(foreground) {
            timer.tick()
            openFocus.tick()
            val now = java.time.LocalDateTime.now()
            adaptiveMinute = now.toLocalTime().withSecond(0).withNano(0)
            if (currentDate != now.toLocalDate() && !editOpen && !checkOpen && move == null && !planOpen && !weekPlanOpen) {
                currentDate = now.toLocalDate()
            }
            delay(500L)
        }
    }
    if(settings&&!aiSettings&&!guideOpen){
        val closeSettings={if(settingsPage=="hub")settings=false else settingsPage="hub"}
        when(settingsPage){
            "obsidian"->ObsidianPanel(state,currentDate,timer.minutes(currentDate),timer.records(),closeSettings,{incoming->commit(state.copy(tasks=state.tasks+incoming),track=true,origin="Obsidian import")})
            "notifications"->AndroidControls(context,{settingsPage="hub"},{DeviceFeatures.refresh(context,state);BackgroundSync.schedule(context)})
            "appearance"->SettingsPage(onDismissRequest=closeSettings,title={Text(tr("Appearance & language","外観・言語"))},confirmButton={MotionTextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){PreferenceControls(prefs)}})
            "planning"->SettingsPage(onDismissRequest=closeSettings,title={Text(tr("Planning & focus","計画・集中"))},confirmButton={MotionTextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                TaskCategorySettings(state,taskOptions){next->commit(next,track=true,origin="Categories")}
                TaskPreferences(prefs)
                CalendarSetting()
                HourSettings(context,"workingStart","workingEnd","Working hours",8,22)
                SettingToggle(tr("Adaptive day","適応型の一日"),tr("Recalculate priorities and workload as activity changes.","活動に応じて優先事項と負荷の目安を更新します。"),adaptive.enabled,{adaptive.enable(it);AdaptiveAlerts.schedule(context)})
                SettingToggle(tr("Automatically move flexible tasks","柔軟なタスクを自動移動"),tr("Optional overload adjustments, at most once per day. Off by default.","任意：過負荷の調整を一日一回まで自動適用します。"),adaptive.autoMove,{adaptive.move(it)})
                SettingToggle(tr("Proactive alerts","先回り通知"),tr("Optional local alerts outside the app. Quiet during focus.","任意：アプリ外で通知します。集中中は通知しません。"),adaptive.alerts,{adaptive.notify(it);AdaptiveAlerts.schedule(context)})
                SettingToggle(tr("Proactive suggestions","先回りの提案"),tr("Show local deadline, workload and recovery suggestions on Today.","今日の画面に期限・作業量・休憩の提案を表示します。"),proactive.enabled,{proactive.updateEnabled(it)})
                SettingToggle(tr("Morning routine","朝のルーティン"),tr("Open check-in and planning on the first safe app visit after the reminder hour.","通知時刻以降、アプリを安全に開けるときに振り返りと計画を表示します。"),morningEnabled,{morningEnabled=it;prefs.edit().putBoolean("morningRoutine",it).apply();DeviceFeatures.scheduleBriefing(context)})
                SettingToggle(tr("Daily briefing","毎日の概要通知"),tr("An optional morning notification using only your local tasks.","端末内のタスクだけを使う朝の通知です。"),proactive.briefing,{proactive.updateBriefing(it);DeviceFeatures.scheduleBriefing(context)})
                if(proactive.briefing||morningEnabled){Text(tr("Briefing hour","通知時刻")+": "+String.format(java.util.Locale.ROOT,"%02d:00",proactive.hour));TouchSlider(proactive.hour.toFloat(),{proactive.updateHour(it.toInt())},valueRange=6f..12f,steps=5,onValueChangeFinished={DeviceFeatures.scheduleBriefing(context)})}
                if((proactive.briefing||morningEnabled)&&!DeviceFeatures.allowed(context))Text(tr("Allow notifications in Notifications & widgets first.","通知・ウィジェットで通知を許可してください。"),color=MaterialTheme.colorScheme.error)
                HorizontalDivider()
                TimerSettingsButton(timer)
                Text(tr("Day focus uses one or two priorities, not a countdown. Standard mode uses a timed daily schedule.","一日集中では1〜2件の優先事項を使います。通常モードでは時刻指定の計画を使います。"),style=MaterialTheme.typography.bodySmall)
            }})
            "data"->SettingsPage(onDismissRequest=closeSettings,title={Text(tr("Data & sync","データ・同期"))},confirmButton={MotionTextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                SettingsLink(SecretaryIcons.Sync,tr("Google Sheets","Google Sheets"),sheets.status(),{connectionOpen=true})
                if(syncConflicts.isNotEmpty())SettingsLink(SecretaryIcons.Warning,tr("Review conflicts","競合を確認"),syncConflicts.size.toString(),{conflictsOpen=true})
                HorizontalDivider()
                Text(tr("Backup & restore","バックアップ・復元"),style=MaterialTheme.typography.titleMedium)
                PrivacyControl(activity){DeviceFeatures.refresh(context,state)}
                Text("Backups include planner data, focus history and planning preferences. Keep files private. Accounts, AI chats, attached files and active sessions stay on this device.",style=MaterialTheme.typography.bodySmall)
                var showHistory by remember{mutableStateOf(false)}
                MotionOutlinedButton({showHistory=!showHistory}){Text("Local backups · last 14 active days")}
                if(showHistory){
                    val backups=store.backups()
                    if(backups.isEmpty())Text("No backups yet")
                    backups.forEach{file->
                        MotionTextButton({scope.launch{runCatching{previewBackup{file.readText()}}.onFailure{error="Could not read this backup."}}}){Text("Review ${file.nameWithoutExtension}")}
                    }
                }
                var diagnostics by remember{mutableStateOf(false)}
                MotionTextButton({diagnostics=!diagnostics}){Text("Device diagnostics")}
                if(diagnostics){
                    Text("Notifications · ${DeviceFeatures.allowed(context)}  |  Exact alarms · ${DeviceFeatures.exact(context)}")
                    Text("Pending sync · ${sheets.pendingCount}  |  Conflicts · ${syncConflicts.size+collectionConflicts.size}")
                    Text("Room · ${state.tasks.size} tasks · ${store.backups().size} local snapshots")
                    Text(context.getSharedPreferences("planner-health",0).getString("log","").orEmpty(),style=MaterialTheme.typography.bodySmall)
                }
                MotionOutlinedButton(onClick={export.launch("secretary-${LocalDate.now()}.json")},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text(tr("Export JSON","JSONをエクスポート"))}
                MotionOutlinedButton(onClick={importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text(tr("Import JSON","JSONをインポート"))}
                MotionOutlinedButton(onClick={sheetLauncher.launch(arrayOf("text/csv","text/plain","application/octet-stream","*/*"))},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text(tr("Import / refresh Sheets CSV","Sheets CSVの更新・追加"))}
                Text(tr("CSV refresh preserves local edits and deletions and does not write to the source sheet.","CSV更新は端末内の変更・削除を保持し、元のシートに書き込みません。"),style=MaterialTheme.typography.bodySmall)
            }})
            else->SettingsHub(closeSettings,{settingsPage=it},sheets.configured)
        }
    }
    if(connectionOpen) SheetsConnectionDialog(sheets,{connectionOpen=false;BackgroundSync.schedule(context)},{connectionOpen=false;BackgroundSync.schedule(context);refreshSheets()})
    if(conflictsOpen) AlertDialog(onDismissRequest={conflictsOpen=false},title={Text(tr("Sync conflicts","同期の競合"))},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Choose which version to keep. Changes will be checked against the server again before writing.","保持する版を選択してください。書き込み前にサーバーを再確認します。"))
            syncConflicts.forEach{c->
                val local=state.tasks.find{it.id==c.id}
                Text(local?.displayTitle()?:c.remote?.displayTitle()?:c.id,style=MaterialTheme.typography.titleMedium)
                ConflictDifferences(local,c.remote,c.deleted)
                Row{
                    MotionTextButton(enabled=!sheets.busy&&c.remote!=null,onClick={commit(TwoWaySync.resolve(state,c.id,c.remote,c.deleted,true));syncConflicts=syncConflicts.filterNot{it.id==c.id}}){Text(tr("Keep local","端末を保持"))}
                    MotionTextButton(enabled=!sheets.busy&&(c.remote!=null||c.deleted),onClick={commit(TwoWaySync.resolve(state,c.id,c.remote,c.deleted,false));syncConflicts=syncConflicts.filterNot{it.id==c.id}}){Text(tr("Use sheet","シートを使用"))}
                }
                HorizontalDivider()
            }
        }
    },confirmButton={MotionTextButton(onClick={conflictsOpen=false;refreshSheets()}){Text(tr("Sync now","今すぐ同期"))}},dismissButton={MotionTextButton(onClick={conflictsOpen=false}){Text(tr("Close","閉じる"))}})
    sheetCandidate?.let { result ->
        val plan=remember(state,result){SheetRefresh.plan(state,result.tasks)}
        AlertDialog(onDismissRequest={sheetCandidate=null},title={Text(tr("Review task refresh","タスク更新を確認"))},text={
            LazyColumn(Modifier.heightIn(max=400.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                item { Text(tr("New","新規")+": ${plan.added}  ·  "+tr("Updated","更新")+": ${plan.updated}") }
                item { Text(tr("Unchanged","変更なし")+": ${plan.unchanged}  ·  "+tr("Local edits kept","ローカル変更を保持")+": ${plan.protectedIds.size}") }
                item { Text(tr("Local deletions kept","ローカル削除を保持")+": ${plan.deletedSkipped}  ·  "+tr("Invalid rows","無効な行")+": ${result.rejected.size}") }
                item { Text(tr("Only tasks without local changes are updated. Missing rows are never deleted. This is a one-way CSV refresh, not live sync.","ローカル変更のないタスクのみ更新します。CSVにない行は削除されません。これは一方向のCSV更新であり、リアルタイム同期ではありません。"),style=MaterialTheme.typography.bodySmall) }
                if(plan.protectedIds.isNotEmpty()){item { Text(tr("Kept local versions","ローカル版を保持"),style=MaterialTheme.typography.titleSmall) };items(plan.protectedIds.take(20)){ id -> Text(state.tasks.find{it.id==id}?.displayTitle() ?: id,style=MaterialTheme.typography.bodySmall) }}
                items(result.rejected.take(20)){line->Text(tr("Invalid row","無効な行")+" "+(Regex("\\d+").find(line)?.value?:"?"),color=secretaryColorScheme.error)}
            }
        },confirmButton={MotionTextButton(enabled=plan.added+plan.updated>0,onClick={if(commit(state.copy(tasks=plan.tasks)))sheetCandidate=null}){Text(tr("Apply refresh","更新を適用"))}},dismissButton={MotionTextButton(onClick={sheetCandidate=null}){Text(tr("Close","閉じる"))}})
    }
    importCandidate?.let { candidate -> AlertDialog(onDismissRequest = { importCandidate = null;deviceRestore=null }, title = { Text(tr("Restore backup?","バックアップを復元しますか？")) }, text = { Text(tr("Current data will be replaced.","現在のデータが置き換えられます。")+" "+tr("Tasks","タスク")+": ${candidate.tasks.size} · "+tr("Goals","目標")+": ${candidate.goals.size} · "+tr("Check-ins","振り返り")+": ${candidate.checkins.size}"+if(deviceRestore==null)"" else if(focusBusy)" · Finish or reset your current focus session before restoring." else " · Focus history and preferences will also be replaced.") }, confirmButton = { MotionTextButton(enabled = !sheets.busy && (deviceRestore==null||!focusBusy), onClick = {
            if (commit(candidate, recovery=true)) {
                syncConflicts = emptyList()
                collectionConflicts = emptyList()
                lastAiChanges = null
                importCandidate = null
            }
        }) { Text(tr("Replace","置き換える")) } }, dismissButton = { MotionTextButton(onClick = { importCandidate = null;deviceRestore=null }) { Text(tr("Cancel","キャンセル")) } }) }
    error?.let { e -> AlertDialog(onDismissRequest = { error = null }, title = { Text(tr("Error","エラー")) }, text = { Text(e) }, confirmButton = { MotionTextButton(onClick = { error = null; if(saveFailed)commit(state,true) }) { Text(if(saveFailed)tr("Retry saving","保存を再試行") else "OK") } }) }
}


@Composable private fun Section(content: @Composable ColumnScope.() -> Unit) { Surface(color = panel, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } }

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun TaskCard(taskOptions:List<TaskCategory>,t:Task,day:LocalDate,skip:(()->Unit)?,toggle:()->Unit,edit:()->Unit,move:()->Unit,remove:()->Unit,modifier:Modifier=Modifier,highlight:Boolean=false,start:(()->Unit)?=null) {
    val done=t.isDone(day)
    val tools=LocalTaskTools.current
    val haptic=rememberFeedback()
    var expanded by remember(t.id,day){mutableStateOf(false)}
    val colorScheme=MaterialTheme.colorScheme
    val cardColor by animateColorAsState(if(done)colorScheme.secondaryContainer else if(t.reminder)colorScheme.surfaceContainerHighest.copy(alpha=.65f) else colorScheme.surfaceContainerLow,tone(),label="task surface")
    val titleColor by animateColorAsState(if(done)colorScheme.onSecondaryContainer.copy(alpha=.72f) else colorScheme.onSurface,tone(),label="title color")
    SwipeTask(modifier,done,toggle,{tools(t,day)}) { swipe ->
        val shape=RoundedCornerShape(18.dp)
        Surface(color=Color.Transparent,shape=shape,modifier=swipe.fillMaxWidth().tonalSurface(shape,highlighted=highlight&&!done&&!t.reminder,base=cardColor)) {
            Row(Modifier.padding(horizontal=4.dp,vertical=if(compactTasks)5.dp else 10.dp),verticalAlignment=Alignment.CenterVertically) {
                val actionLabel = when {
                    done -> tr("Reopen task","未完了に戻す")
                    t.reminder -> tr("Dismiss reminder","リマインダーを完了")
                    else -> tr("Complete task","タスクを完了")
                }
                CompletionButton(done,t.reminder,actionLabel+": "+t.displayTitle(),toggle)
                Column(Modifier.weight(1f).combinedClickable(onClick=edit,
                    onLongClickLabel=tr("Task options","タスクのオプション"),
                    onLongClick={haptic.play(Cue.Hold);expanded=true}).heightIn(min=48.dp),verticalArrangement=Arrangement.spacedBy(2.dp,Alignment.CenterVertically)){
                    Text(t.displayTitle(),color=titleColor,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,textDecoration=if(done)TextDecoration.LineThrough else TextDecoration.None)
                    val late = day < LocalDate.now() && !t.unscheduled && !done
                    val details = listOfNotNull(
                        if (late) day.format(DateTimeFormatter.ofPattern(tr("MMM d","M月d日"),Locale.forLanguageTag(appLanguage))) else null,
                        t.time?.format(DateTimeFormatter.ofPattern("HH:mm")),
                        if (t.minutes>0 && !t.reminder) minutesLabel(t.minutes) else null,
                        if (t.repeat!=Repeat.NONE) t.repeat.label() + if(t.interval>1)" · "+tr("Interval","間隔")+" "+t.interval else "" else null,
                        if (t.dailyHabit()) tr("Streak","連続日数")+" "+t.streak(LocalDate.now()).current else null,
                        if (!compactTasks || taskOptions.any { it.key==Area.OTHER.name && it.name.isNotEmpty() } || t.area!=Area.OTHER || t.details.category.isNotBlank()) t.categoryLabel(taskOptions) else null
                    ).joinToString("  ·  ")
                    if (details.isNotBlank()) Text(details,color=if(late)colorScheme.error else if(highlight&&!done)colorScheme.primary else colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                    val meta=listOfNotNull(if(t.extra.pinned)"Pinned" else null,t.extra.tags.takeIf{it.isNotBlank()},t.extra.waiting.takeIf{it.isNotBlank()}?.let{"Waiting · $it"},
                        if(t.extra.moves>=3)"Postponed ${t.extra.moves}×" else null,
                        t.extra.checklist.lines().filter{it.isNotBlank()}.takeIf{it.isNotEmpty()}?.let{items->"${items.count{it.startsWith("[x] ")}}/${items.size} steps"})
                    if(meta.isNotEmpty())Text(meta.joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                    if(DailyPlanner.deadline(t)!=null)Text(tr("Deadline","期限")+": "+DailyPlanner.deadline(t),color=colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
                }
                if(highlight && !done && start!=null) MotionIconButton(onClick=start) {
                    Icon(SecretaryIcons.PlayCircle,tr("Start focus","集中を開始"),Modifier.size(30.dp),tint=colorScheme.primary)
                }
                Box {
                    if(skip!=null && !done)MotionIconButton(onClick=skip){
                        Icon(SecretaryIcons.SkipNext,tr("Skip task","タスクをスキップ")+": "+t.displayTitle(),Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                        DropdownMenuItem(text={Text("Postpone & more")},onClick={expanded=false;tools(t,day)},leadingIcon={Icon(SecretaryIcons.Schedule,null)})
                        if(start!=null && !done) DropdownMenuItem(text={Text(tr("Start focus","集中を開始"))},onClick={expanded=false;start()},leadingIcon={Icon(SecretaryIcons.PlayArrow,null)})
                        DropdownMenuItem(text={Text(if(t.repeat!=Repeat.NONE)tr("Edit series","シリーズを編集")else tr("Edit","編集"))},onClick={expanded=false;edit()},leadingIcon={Icon(SecretaryIcons.Edit,null)})
                        DropdownMenuItem(text={Text(tr("Reschedule","日付を変更"))},enabled=!done,onClick={expanded=false;move()},leadingIcon={Icon(SecretaryIcons.DateRange,null)})
                        DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={expanded=false;remove()},leadingIcon={Icon(SecretaryIcons.Delete,null)})
                    }
                }
            }
        }
    }
}
@Composable private fun Field(value: String, change: (String)->Unit, label: String, numeric: Boolean=false) { OutlinedTextField(value=value,onValueChange=change,label={Text(label)},shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text)) }
@Composable private fun <T> Choice(label: String, options: List<T>, current: T, show: (T)->String, change: (T)->Unit) { var open by remember { mutableStateOf(false) }; Box { MotionOutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) { Text("$label: ${show(current)}") }; DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { value -> DropdownMenuItem(text={Text(show(value))},onClick={change(value);open=false}) } } } }
@Composable private fun MoveDialog(day: LocalDate, dismiss: ()->Unit, save: (LocalDate)->Unit) {
    val today = LocalDate.now()
    var target by rememberSaveable(day) { mutableStateOf(day.plusDays(1).toString()) }
    var picking by remember { mutableStateOf(false) }
    if (picking) ScheduleDatePicker(runCatching { LocalDate.parse(target) }.getOrDefault(today),{picking=false}) {
        target=it.toString()
        picking=false
    }
    val parsed = runCatching { LocalDate.parse(target.trim()) }.getOrNull()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Reschedule task","タスクの日付を変更")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Only the selected occurrence is moved.","選択した回のみ変更します。"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MotionFilterChip(parsed == today, { target = today.toString() }, label = { Text(tr("Today","今日")) })
                    MotionFilterChip(parsed == today.plusDays(1), { target = today.plusDays(1).toString() }, label = { Text(tr("Tomorrow","明日")) })
                }
                MotionOutlinedButton(onClick={picking=true},modifier=Modifier.fillMaxWidth()) {
                    Icon(SecretaryIcons.DateRange,null)
                    Spacer(Modifier.width(8.dp))
                    Text(parsed?.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(appLanguage))) ?: target)
                }
                if (parsed == null) Text(tr("Invalid date","無効な日付"), color=secretaryColorScheme.error)
            }
        },
        confirmButton = { MotionTextButton(enabled=parsed != null, onClick={ parsed?.let(save) }) { Text(tr("Reschedule","日付を変更")) } },
        dismissButton = { MotionTextButton(onClick=dismiss) { Text(tr("Cancel","キャンセル")) } }
    )
}
@Composable private fun GoalEditor(goal:Goal?,dismiss:()->Unit,save:(Goal)->Unit){
    var title by remember{mutableStateOf(goal?.title.orEmpty())}
    var target by remember{mutableStateOf((goal?.target?:600).toString())}
    var area by remember{mutableStateOf(goal?.area?:Area.JAPANESE)}
    var kind by remember{mutableStateOf(goal?.kind?:GoalKind.TIME)}
    var start by remember{mutableStateOf((goal?.start?:LocalDate.now()).toString())}
    var due by remember{mutableStateOf(goal?.due?.toString().orEmpty())}
    var notes by remember{mutableStateOf(goal?.notes.orEmpty())}
    var milestones by remember{mutableStateOf(goal?.milestones.orEmpty().joinToString("\n"){it.title})}
    var err by remember{mutableStateOf("")}
    SecretaryPanel(onDismissRequest=dismiss,title={Text(if(goal?.title.isNullOrBlank())tr("New goal or project","新規目標・プロジェクト")else tr("Edit goal or project","目標・プロジェクトを編集"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                MotionFilterChip(selected=kind==GoalKind.TIME,onClick={kind=GoalKind.TIME},label={Text(tr("Time goal","時間目標"))})
                MotionFilterChip(selected=kind==GoalKind.PROJECT,onClick={kind=GoalKind.PROJECT},label={Text(tr("Project","プロジェクト"))})
            }
            Field(title,{title=it},tr("Title","名前"))
            Choice(tr("Category","カテゴリ"),Area.entries.filter{it!=Area.REST},area,{it.display()},{area=it})
            if(kind==GoalKind.TIME)Field(target,{target=it},tr("Target time (minutes)","目標時間（分）"),true)
            Field(start,{start=it},tr("Start date YYYY-MM-DD","開始日 YYYY-MM-DD"))
            Field(due,{due=it},tr("Target date (optional) YYYY-MM-DD","目標日（任意）YYYY-MM-DD"))
            OutlinedTextField(notes,{notes=it.take(2000)},Modifier.fillMaxWidth(),label={Text(tr("Outcome / notes","成果・メモ"))},minLines=2,maxLines=4)
            if(kind==GoalKind.PROJECT)OutlinedTextField(milestones,{milestones=it.take(4000)},Modifier.fillMaxWidth(),label={Text(tr("Milestones · one per line","マイルストーン・1行に1件"))},minLines=3,maxLines=7)
            if(err.isNotBlank())Text(err,color=secretaryColorScheme.error)
        }
    },confirmButton={MotionButton(onClick={runCatching{
        require(title.isNotBlank());val begin=LocalDate.parse(start.trim());val end=due.trim().takeIf{it.isNotBlank()}?.let(LocalDate::parse);require(end==null||end>=begin)
        val minutes=if(kind==GoalKind.TIME)target.toInt().also{require(it>0)}else goal?.target?:600
        val old=goal?:Goal(title=title,target=minutes,area=area)
        val steps=milestones.lines().map{it.trim()}.filter{it.isNotBlank()}.distinct().take(100).map{label->old.milestones.find{it.title==label}?:GoalMilestone(label)}
        old.copy(title=title.trim(),target=minutes,area=area,start=begin,kind=kind,due=end,notes=notes.trim(),milestones=steps)
    }.onSuccess(save).onFailure{err=tr("Check the title, dates and target time.","名前、日付、目標時間を確認してください。")}}){Text(tr("Save","保存"))}})
}
@Composable internal fun CheckinFields(day: LocalDate, check: Checkin?, save: (Checkin)->Boolean) {
    var energy by rememberSaveable(day){mutableFloatStateOf((check?.energy?:5).toFloat())}
    var motivation by rememberSaveable(day){mutableFloatStateOf((check?.motivation?:5).toFloat())}
    var concentration by rememberSaveable(day){mutableFloatStateOf((check?.concentration?:5).toFloat())}
    var stress by rememberSaveable(day){mutableFloatStateOf((check?.stress?:0).toFloat())}
    var rateConcentration by rememberSaveable(day){mutableStateOf(check?.concentration!=null)}
    val sleepContext=LocalContext.current
    val duration=remember(day){SleepJournal.read(sleepContext).suggestion(day)}
    var sleep by rememberSaveable(day){mutableStateOf(check?.sleep?.toString() ?: duration.orEmpty())}
    var notes by rememberSaveable(day){mutableStateOf(check?.notes.orEmpty())}
    val hours=sleep.replace(',','.').toDoubleOrNull()
    val valid=hours!=null&&hours in 0.0..24.0
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(tr("Energy","活力")+": ${energy.toInt()}/10",style=MaterialTheme.typography.titleMedium)
            TouchSlider(energy,{energy=it},valueRange=1f..10f,steps=8)
            Text(tr("Motivation","意欲")+": ${motivation.toInt()}/10",style=MaterialTheme.typography.titleMedium)
            TouchSlider(motivation,{motivation=it},valueRange=1f..10f,steps=8)
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Rate concentration","集中力を記録"),Modifier.weight(1f));TouchSwitch(rateConcentration,{rateConcentration=it})}
            if(rateConcentration){Text(tr("Concentration","集中力")+": ${concentration.toInt()}/10");TouchSlider(concentration,{concentration=it},valueRange=1f..10f,steps=8)}
            Text(tr("Stress","ストレス")+" · "+if(stress==0f)tr("Optional","任意") else stress.toInt().toString()+"/10")
            TouchSlider(stress,{stress=it},valueRange=0f..10f,steps=9)
            if (valid) {
                val level=Checkin(day,energy.toInt(),motivation.toInt(),hours!!,"",concentration.toInt().takeIf{rateConcentration},stress.toInt()).capacity()
                Text(if(level<=5) tr("Lighter plan · shorter, easier tasks first","負担を軽くし、短く簡単なタスクを優先")
                    else tr("Standard plan · priorities first","通常の計画・優先事項から"),color=MaterialTheme.colorScheme.primary)
            }
            if (duration!=null && sleep!=duration) MotionTextButton({sleep=duration}){
                Text(tr("Use sleep record","睡眠記録を使用")+" · "+duration+tr("h","時間"))
            }
            OutlinedTextField(sleep,{sleep=it.take(5)},label={Text(tr("Sleep (hours)","睡眠時間"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,isError=sleep.isNotBlank()&&!valid,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(notes,{notes=it},label={Text(tr("What went well? What got in the way?","うまくいったこと、妨げになったことは？"))},modifier=Modifier.fillMaxWidth(),minLines=3)

        MotionButton(enabled=valid,onClick={save(Checkin(day,energy.toInt(),motivation.toInt(),hours!!,notes.trim(),concentration.toInt().takeIf{rateConcentration},stress.toInt()))},modifier=Modifier.fillMaxWidth()){Text(tr("Save check-in","振り返りを保存"))}
    }
}
@Composable private fun CheckEditor(day: LocalDate, check: Checkin?, dismiss: ()->Unit, save: (Checkin)->Unit){
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Daily check-in","今日の振り返り")+" · "+day)},confirmButton={MotionTextButton(onClick=dismiss){Text(tr("Close","閉じる"))}},text={CheckinFields(day,check){save(it);true}})
}
