package com.secretary.planner

import android.os.Bundle
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val bg: Color @Composable get() = MaterialTheme.colorScheme.background
private val panel: Color @Composable get() = MaterialTheme.colorScheme.surfaceContainer
private val lavender: Color @Composable get() = MaterialTheme.colorScheme.primary
private val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val secretaryColorScheme: ColorScheme @Composable get() = MaterialTheme.colorScheme
@Composable private fun Area.tint(): Color = when(this) { Area.STUDY -> MaterialTheme.colorScheme.secondary; Area.JAPANESE -> MaterialTheme.colorScheme.primary; Area.PROJECT -> MaterialTheme.colorScheme.tertiary; Area.JAPAN -> MaterialTheme.colorScheme.secondary; Area.REST -> MaterialTheme.colorScheme.tertiary; Area.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant }
private fun dateLabel(day: LocalDate) = day.format(DateTimeFormatter.ofPattern("d MMMM · EEEE", Locale.forLanguageTag(appLanguage)))
internal fun Repeat.label() = when(this) { Repeat.NONE -> tr("Does not repeat","繰り返さない"); Repeat.DAILY -> tr("Daily","毎日"); Repeat.WEEKLY -> tr("Weekly","毎週"); Repeat.MONTHLY -> tr("Monthly","毎月"); Repeat.YEARLY -> tr("Yearly","毎年") }

class MainActivity: ComponentActivity() {
    internal var widgetRoute by mutableStateOf<String?>(null);private set
    private fun acceptRoute(i:android.content.Intent?){widgetRoute=i?.getStringExtra("secretary_screen")?.takeIf{it in setOf("today","add","focus","ai","sync","checkin","progress")}}
    internal fun clearWidgetRoute(){widgetRoute=null;intent.removeExtra("secretary_screen")}
    override fun onNewIntent(intent:android.content.Intent){super.onNewIntent(intent);setIntent(intent);acceptRoute(intent)}
    override fun onStart(){synchronized(AppPresence.lock){AppPresence.active=true};super.onStart()}
    override fun onStop(){super.onStop();synchronized(AppPresence.lock){AppPresence.active=false};BackgroundSync.schedule(this,immediate=true)}
    override fun onCreate(savedInstanceState: Bundle?) {
        synchronized(AppPresence.lock){AppPresence.active=true}
        super.onCreate(savedInstanceState)
        acceptRoute(intent)
        enableEdgeToEdge()
        val store = Store(this)
        val loaded = runCatching { store.load() }
        setContent {
            val context = LocalContext.current
            val prefs = remember { context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE) }
            LaunchedEffect(Unit) { appLanguage=prefs.getString("language","en") ?: "en"; appTheme=prefs.getString("theme","system") ?: "system"; dynamicPalette=prefs.getBoolean("dynamic",true);accentChoice=prefs.getString("accent","blue")?:"blue";compactTasks=prefs.getBoolean("compactTasks",true); iconChoice=if(prefs.getBoolean("mainIconMigrated",false))prefs.getInt("iconChoice",DEFAULT_ICON).coerceIn(0,11)else DEFAULT_ICON;selectSecretaryIcon(context,prefs,iconChoice) }
            val dark = when(appTheme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            val baseScheme = if(dynamicPalette && Build.VERSION.SDK_INT>=31) { if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) } else secretaryScheme(dark,accentChoice)
            val scheme=secretaryGlassScheme(baseScheme,dark)
            SideEffect { enableEdgeToEdge(statusBarStyle=if(dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,android.graphics.Color.TRANSPARENT),navigationBarStyle=if(dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT,android.graphics.Color.TRANSPARENT)) }
            MaterialTheme(colorScheme=scheme, typography=SecretaryTypography, shapes=Shapes(extraSmall=RoundedCornerShape(12.dp),small=RoundedCornerShape(18.dp),medium=RoundedCornerShape(24.dp),large=RoundedCornerShape(32.dp),extraLarge=RoundedCornerShape(36.dp))) { Secretary(store,loaded.getOrDefault(State()),loaded.exceptionOrNull()?.message) }
        }
    }
}

private data class SyncConflict(val id:String,val remote:Task?,val deleted:Boolean)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable private fun Secretary(store: Store, initial: State, loadError: String?) {
    var state by remember { mutableStateOf(initial) }
    var tab by remember { mutableIntStateOf(0) }
    var showDone by remember { mutableStateOf(false) }
    var showBacklog by remember { mutableStateOf(false) }
    var showOtherFocusTasks by remember { mutableStateOf(false) }
    var showSuggestions by remember { mutableStateOf(false) }
    var proactivePriorityPicker by remember{mutableStateOf(false)}
    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var day by remember { mutableStateOf(currentDate) }
    var month by remember { mutableStateOf(YearMonth.from(day)) }
    var editor by remember { mutableStateOf<Task?>(null) }
    var editOpen by remember { mutableStateOf(false) }
    var checkOpen by remember { mutableStateOf(false) }
    var goalOpen by remember { mutableStateOf(false) }
    var goalEdit by remember { mutableStateOf<Goal?>(null) }
    var move by remember { mutableStateOf<Task?>(null) }
    var remove by remember { mutableStateOf<Task?>(null) }
    var removeGoal by remember { mutableStateOf<Goal?>(null) }
    var linkGoal by remember{mutableStateOf<String?>(null)}
    var showArchivedGoals by remember{mutableStateOf(false)}
    var settings by remember { mutableStateOf(false) }
    var settingsPage by remember { mutableStateOf("hub") }
    var aiSettingsFromChat by remember{mutableStateOf(false)}
    fun closeAiSettings(){if(aiSettingsFromChat){settings=false;aiSettingsFromChat=false}else settingsPage="hub"}
    val sharedAiSession=remember{AiSharedSession()}
    var error by remember { mutableStateOf(loadError?.let { tr("Could not read data. Restore a backup in Settings.","データを読み込めません。設定からバックアップを復元してください。") }) }
    var readBlocked by remember { mutableStateOf(loadError != null) }
    var importCandidate by remember { mutableStateOf<State?>(null) }
    var sheetCandidate by remember { mutableStateOf<SheetImportResult?>(null) }
    var connectionOpen by remember { mutableStateOf(false) }
    var syncConflicts by remember { mutableStateOf<List<SyncConflict>>(emptyList()) }
    var conflictsOpen by remember { mutableStateOf(false) }
    var collectionConflicts by remember { mutableStateOf<List<CollectionConflict>>(emptyList()) }
    var catalogSupported by remember { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE) }
    val proactive=remember{ProactivePreferences(prefs)}
    val adaptive=remember{AdaptivePreferences(context)}
    var adaptiveMinute by remember{mutableStateOf(LocalTime.now().withSecond(0).withNano(0))}
    var adaptivePreview by remember{mutableStateOf<AdaptivePlan?>(null)}
    val timer = remember { FocusTimer(context) }
    val dayFocus=remember{DayFocus(context)}
    val openFocus=remember{OpenFocus(context)}
    val sheets = remember { SheetsConnection(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val recent = remember { mutableStateMapOf<String,LocalDate>() }
    val completionJobs = remember { mutableMapOf<String,Job>() }
    var saveVersion by remember { mutableLongStateOf(0L) }
    var saveFailed by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(true) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    var planOpen by remember { mutableStateOf(false) }
    var androidOpen by remember { mutableStateOf(false) }
    val activity=context as MainActivity
    LaunchedEffect(foreground,sheets.endpoint){if(foreground)sharedAiSession.refreshActive(context)}
    DisposableEffect(activity){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_STOP){foreground=false;refreshJob?.cancel()}
            if(event==Lifecycle.Event.ON_START){
                if(!saveFailed&&!readBlocked)runCatching{store.load()}.onSuccess{
                    state=it
                    sheets.pendingCount=it.pendingSync.size+it.collectionPending.size
                    syncConflicts=syncConflicts.filter { conflict -> conflict.id in it.pendingSync }
                    collectionConflicts=collectionConflicts.filter { conflict -> conflict.id in it.collectionPending }
                }.onFailure {
                    readBlocked = true
                    error = tr("Could not reload saved data. Reopen Secretary or restore a backup.","保存したデータを読み込めません。再起動するかバックアップを復元してください。")
                }
                foreground=true
                timer.reload();timer.tick()
                if (!readBlocked) DeviceFeatures.refresh(context,state)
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
        store.saveAsync(updated){ result ->
            if(version==saveVersion){
                saveFailed=result.isFailure
                if(saveFailed)error=tr("Changes are still in memory. Retry saving before closing the app.","変更はメモリ内にあります。アプリを閉じる前に保存を再試行してください。")
                else DeviceFeatures.refresh(context,updated)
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
        if (!readBlocked) DeviceFeatures.refresh(context,state)
        BackgroundSync.schedule(context)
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
    LaunchedEffect(activity.widgetRoute,foreground){
        if(!foreground)return@LaunchedEffect
        val route=activity.widgetRoute?:return@LaunchedEffect
        activity.clearWidgetRoute()
        day=LocalDate.now();month=YearMonth.from(day)
        when(route){
            "today"->tab=0
            "add"->{tab=0;editor=null;editOpen=true}
            "focus"->tab=4
            "checkin"->{tab=0;checkOpen=true}
            "progress"->tab=3
            "ai"->tab=5
            "sync"->{tab=0;refreshSheets()}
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
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            completionJobs[id]=scope.launch { delay(280); if(recent[id]==occurrence)recent.remove(id);completionJobs.remove(id) }
        } else recent.remove(id)
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            val result=snackbar.showSnackbar(if(completed)tr("Task completed","タスクを完了しました") else tr("Task reopened","タスクを再開しました"),actionLabel=tr("Undo","元に戻す"),withDismissAction=true,duration=SnackbarDuration.Short)
            if(result==SnackbarResult.ActionPerformed){
                val latest=state.tasks.find{it.id==id}
                if(latest!=null && latest.isDone(occurrence)==completed){
                    val undone=latest.toggle(occurrence)
                    if(undone!=latest)commit(state.copy(tasks=state.tasks.map{if(it.id==id)undone else it}),track=true)
                    completionJobs.remove(id)?.cancel()
                    recent.remove(id)
                }
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val snapshot = state
            try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(Store.encode(snapshot).toByteArray(Charsets.UTF_8))
                    }
                }
                snackbar.showSnackbar(tr("Backup saved","バックアップを保存しました"))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { error = tr("Could not export backup.","バックアップを保存できませんでした。") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                importCandidate = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { Store.decode(it.readText()) }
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
    val actionable=remember(state.tasks){state.tasks.filter{it.isActionable()}}
    val referenceItems=remember(state.tasks){state.tasks.filterNot{it.isActionable()}}
    BackHandler(enabled=tab!=0 && tab!=7){tab=if(tab in setOf(2,3,6,7))8 else 0}
    val aiSettings=settings&&settingsPage=="ai"
    BackHandler(enabled=aiSettings){closeAiSettings()}
    val destinations=flowDestinations()
    var weekPlanOpen by remember{mutableStateOf(false)}
    var weekOpenedFromDay by remember{mutableStateOf(false)}
    var lastAiChanges by remember{mutableStateOf<List<AiChange>>(emptyList())}
    fun protectedFocusIds()=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet()
    val adaptiveDay=LocalDate.now()
    val activeIds=protectedFocusIds()
    val activeMinutes=if(openFocus.active)(openFocus.elapsed/60).toInt() else if(timer.phase==Phase.FOCUS&&(timer.running||timer.remaining!=timer.duration))((timer.duration-timer.remaining)/60).toInt().coerceAtLeast(0) else 0
    val adaptiveRecords=remember(timer.revision){timer.records()}
    val adaptiveLoad=remember(state.checkins,adaptiveRecords,adaptiveDay,activeMinutes,timer.revision){AdaptiveEngine.estimate(state,adaptiveDay,adaptiveRecords,timer.minutes(adaptiveDay),activeMinutes)}
    val preferredIds=dayFocus.priorities(adaptiveDay)
    val adaptivePlan=remember(state,adaptiveDay,adaptiveMinute,adaptiveLoad,preferredIds,activeIds,adaptiveRecords){
        val tracked=adaptiveRecords.filter{it.day==adaptiveDay&&it.kind.focus}.groupBy{it.taskId}.mapValues{(_,v)->v.sumOf{it.minutes}}
        AdaptiveEngine.plan(state,adaptiveDay,adaptiveMinute,adaptiveLoad,preferredIds,activeIds,tracked)
    }
    val focusBusy=openFocus.active||timer.running||timer.remaining!=timer.duration
    LaunchedEffect(foreground,adaptive.enabled,adaptive.autoMove,adaptivePlan,focusBusy,readBlocked,saveFailed,sheets.busy,editOpen,checkOpen,settings,planOpen,weekPlanOpen,adaptivePreview){
        if(!foreground||!adaptive.enabled||focusBusy||readBlocked||saveFailed||sheets.busy||editOpen||checkOpen||settings||planOpen||weekPlanOpen||adaptivePreview!=null)return@LaunchedEffect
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
    if(planOpen) DailyPlanDialog(state,day,{planOpen=false},{plan->
        val next=if(plan.slots.any{it.task?.id in protectedFocusIds()})null else DailyPlanner.apply(state,plan)
        if(next!=null&&commit(next,track=true,origin="Daily plan")){
            planOpen=false
            scope.launch{snackbar.showSnackbar(tr("Plan applied · ","計画を適用しました・")+plan.slots.count{it.task!=null}+tr(" tasks scheduled","件のタスク"))}
        }else {planOpen=false;error=tr("Tasks changed or saving failed. Generate the plan again.","タスクが変更されたか、保存に失敗しました。計画を再作成してください。")}
    },openWeek={planOpen=false;weekOpenedFromDay=true;weekPlanOpen=true},protectedIds=protectedFocusIds())
    else if(weekPlanOpen) WeeklyPlanDialog(state,maxOf(day,LocalDate.now()),{weekPlanOpen=false;planOpen=weekOpenedFromDay;weekOpenedFromDay=false},{plan->
        val activeIds=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet()
        val next=if(plan.assignments.keys.any{it in activeIds})null else WeeklyPlanner.apply(state,plan)
        if(next!=null&&commit(next,track=true,origin="Weekly plan")){
            plan.days.filter{it.tasks.isNotEmpty()}.forEach{d->dayFocus.choose(d.date,d.tasks.map{it.id});dayFocus.setEnabled(d.date,true)}
            weekPlanOpen=false
        }else{weekPlanOpen=false;error=tr("Tasks changed. Generate the plan again.","タスクが変更されました。計画を再作成してください。")}
    },protectedIds=setOfNotNull(openFocus.taskId.takeIf{openFocus.active},timer.taskId.takeIf{timer.running||timer.remaining!=timer.duration}).filter{it.isNotBlank()}.toSet())
    else Scaffold(containerColor = bg, snackbarHost={SnackbarHost(snackbar)}, modifier=Modifier.background(bg).statusBarsPadding(), topBar = {
        if(aiSettings) Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){IconButton(onClick={closeAiSettings()}){Icon(Icons.Outlined.ArrowBack,tr("Back","戻る"))};Text(tr("Secretary AI","Secretary AI"),style=MaterialTheme.typography.titleLarge)}
        else if(tab==0) GlassHeader(onStats={tab=3},onSettings={aiSettingsFromChat=false;settingsPage="hub";settings=true})
        else if(tab in setOf(2,3,6)) Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={tab=8}){Icon(Icons.Outlined.ArrowBack,tr("Back","戻る"))}
        }
    },bottomBar={
        if(!aiSettings&&(tab!=5||WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)==0))Surface(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=10.dp,vertical=5.dp).secretaryGlass(RoundedCornerShape(28.dp)),
            shape=RoundedCornerShape(28.dp),color=Color.Transparent){
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp)){
                val cell=maxWidth/destinations.size
                val indicatorWidth=minOf(56.dp,(cell-6.dp).coerceAtLeast(24.dp))
                val selectedIndex=destinations.indexOfFirst{it.tab==flowSelected(tab)}.coerceAtLeast(0)
                val indicatorX by animateDpAsState(cell*selectedIndex+(cell-indicatorWidth)/2,secretarySpring(),label="navigation indicator")
                Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(indicatorX.roundToPx(),3.dp.roundToPx()) }.size(width=indicatorWidth,height=34.dp).clip(CircleShape).background(lavender))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    destinations.forEach{d->
                        val selected=flowSelected(tab)==d.tab
                        val iconColor by animateColorAsState(if(selected)secretaryColorScheme.onPrimary else muted,secretaryTween(190),label="navigation icon")
                        val labelColor by animateColorAsState(if(selected)lavender else muted,secretaryTween(190),label="navigation label")
                        val interaction=remember{MutableInteractionSource()}
                        Column(Modifier.weight(1f).heightIn(min=64.dp).secretaryPress(interaction).clip(RoundedCornerShape(20.dp))
                            .clickable(interactionSource=interaction,indication=LocalIndication.current){tab=d.tab;if(d.tab==0){day=LocalDate.now();month=YearMonth.from(day)};if(d.tab==1)month=YearMonth.from(day)}
                            .semantics{this.selected=selected;role=Role.Tab},
                            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Top){
                            Box(Modifier.height(40.dp).fillMaxWidth(),contentAlignment=Alignment.Center){Icon(d.icon,null,Modifier.size(23.dp),tint=iconColor)}
                            Text(d.title,modifier=Modifier.fillMaxWidth().padding(horizontal=1.dp),maxLines=1,softWrap=false,
                                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                                style=MaterialTheme.typography.labelSmall.copy(fontSize=11.sp),color=labelColor,
                                fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }, floatingActionButton = { AnimatedVisibility(visible=!aiSettings&&(tab in 1..2 || tab==6 || (tab==0 && day!=LocalDate.now())),enter=scaleIn(secretarySpring(),initialScale=.72f)+fadeIn(secretaryTween(180)),exit=scaleOut(secretaryTween(170),targetScale=.78f)+fadeOut(secretaryTween(130))){ FloatingActionButton(onClick = { if(tab == 2) { goalEdit = null; goalOpen = true } else { editor = null; editOpen = true } }, containerColor = lavender, contentColor = secretaryColorScheme.onPrimary,shape=CircleShape) { Icon(Icons.Default.Add,contentDescription=tr("Add","追加")) } } }) { padding ->
        if(tab==7&&!aiSettings) ReferenceLists(referenceItems,CollectionCatalog.visibleRecords(state),state.listOrder,state.pendingSync.keys,state.collectionPending,collectionConflicts,catalogSupported,Modifier.padding(padding).secretaryArrival(tab),onExit={tab=8},saveOrder={order->commit(state.copy(listOrder=order))},save={t->commit(state.copy(tasks=state.tasks.filterNot{it.id==t.id}+t),track=true)},remove={remove=it},changeCollection={record->commit(CollectionCatalog.change(state,record))},resolveCollection={conflict,keep->commit(CollectionCatalog.resolve(state,conflict,keep));collectionConflicts=collectionConflicts.filterNot{it.id==conflict.id}})
        else if(tab==5||aiSettings) Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().padding(horizontal=16.dp)){ChatGptConnectionPanel(state,timer,dayFocus,protectedFocusIds(),lastAiChanges.isNotEmpty(),settingsOnly=aiSettings,onOpenSettings={aiSettingsFromChat=true;settingsPage="ai";settings=true},sharedSession=sharedAiSession,undo={val next=AiPlanner.undo(state,lastAiChanges,protectedFocusIds());if(next!=null&&commit(next,track=true,origin="AI undo")){lastAiChanges=emptyList();true}else false}){proposal,selected->val next=AiPlanner.apply(state,proposal,selected,protectedFocusIds());if(next!=null&&commit(next,track=true,origin="AI")){lastAiChanges=selected.sorted().map{proposal.changes[it]};true}else false}}
        else if(tab==6) TaskLibrary(
            actionable, state.pendingSync.keys, Modifier.padding(padding).secretaryArrival(tab),
            edit={editor=it;editOpen=true},
            openDay={task->
                day=if(task.repeat!=Repeat.NONE&&task.occurs(LocalDate.now())) LocalDate.now() else task.date
                month=YearMonth.from(day)
                tab=1
            },
            remove={remove=it},
            toggle={task->toggleTask(task.id,task.date)}
        )
        else {
        key(tab){
        val screen=tab
        // Each displayed date owns its own list and item identities. Never animate rows
        // from different dates into one another, and never reuse a scrolled list position.
        AnimatedContent(
            targetState=if(screen in 0..1)day else null,
            modifier=Modifier.fillMaxSize().padding(padding).secretaryArrival(tab),
            transitionSpec={
                val forward=initialState==null||targetState==null||targetState!!>=initialState!!
                val direction=if(forward)1 else -1
                (fadeIn(secretaryTween(240)) + slideInHorizontally(secretarySpring()){it/10*direction})
                    .togetherWith(fadeOut(secretaryTween(155)) + slideOutHorizontally(secretaryTween(210)){ -it/14*direction })
                    .using(SizeTransform(clip=true){_,_->snap()})
            },label="schedule date transition"
        ){targetDay->
        val displayDay=targetDay?:day
        val recentIds=recent.filterValues{it==displayDay}.keys.toSet()
        val onDay = remember(actionable,displayDay,recentIds) { actionable.filter{it.occurs(displayDay)}.sortedWith(compareBy<Task>{it.isDone(displayDay)&&it.id !in recentIds}.thenBy{it.time?:LocalTime.MAX}.thenByDescending{it.priority}) }
        val overdue=remember(actionable,displayDay,recent.toMap()){actionable.filter{!it.unscheduled&&it.repeat==Repeat.NONE&&it.date<displayDay&&(!it.isDone(it.date)||recent[it.id]==it.date)&&it.occurs(it.date)}}
        val backlog=remember(actionable,recent.toMap()){actionable.filter{it.unscheduled&&(!it.isDone(it.date)||recent[it.id]==it.date)}}
        val suggestionsForDay=remember(state,displayDay,appLanguage){localizedSuggestions(state,displayDay)}
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = if(screen==0)24.dp else 92.dp), verticalArrangement = Arrangement.spacedBy(if(compactTasks)6.dp else 12.dp)) {
            when(screen) {
                0, 1 -> {
                    if(screen == 1) item { MonthCalendar(month, displayDay, actionable, { month = month.minusMonths(1) }, { month = month.plusMonths(1) }, { day = it }) }
                    val unfinished=onDay.filter{!it.isDone(displayDay)||it.id in recentIds}
                    val completed=onDay.filter{it.isDone(displayDay)&&it.id !in recentIds}
                    val focusRequested=screen==0&&displayDay==LocalDate.now()&&dayFocus.enabled(displayDay)
                    val focused=focusRequested&&!timer.running&&timer.remaining==timer.duration
                    val priorityIds=if(adaptive.enabled&&displayDay==adaptiveDay&&!focusBusy)adaptivePlan.priorities else dayFocus.priorities(displayDay)
                    val priorities=priorityIds.mapNotNull{id->unfinished.find{it.id==id&&!it.reminder&&!it.isDone(displayDay)}}
                    val next=(if(adaptive.enabled&&displayDay==adaptiveDay)unfinished.find{it.id==adaptivePlan.priorities.firstOrNull()&&!it.isDone(displayDay)}else null)?:unfinished.firstOrNull{!it.reminder&&!it.isDone(displayDay)}
                    if(screen==0&&displayDay==LocalDate.now())item{
                        var priorityPicker by remember{mutableStateOf(false)}
                        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        Row(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(18.dp),subtle=true).padding(horizontal=12.dp,vertical=2.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Outlined.CenterFocusStrong,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text(tr("Day focus","一日集中"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);Switch(focusRequested,{enabled->dayFocus.setEnabled(displayDay,enabled)},enabled=!timer.running&&timer.remaining==timer.duration&&!openFocus.active)}
                        if(focused){
                            OutlinedButton(onClick={priorityPicker=true},modifier=Modifier.fillMaxWidth()){Text(tr("Choose priorities","優先事項を選択")+" ("+priorities.size+"/2)")}
                            if(priorityPicker)DayPriorityPicker(unfinished.filter{!it.reminder&&!it.isDone(displayDay)},priorityIds,{priorityPicker=false},{ids->dayFocus.choose(displayDay,ids);priorityPicker=false})
                        }
                        if(focused||openFocus.active){
                            var chosenPriority by remember(priorityIds){mutableStateOf(priorities.firstOrNull()?.id)}
                            val chosen=priorities.find{it.id==chosenPriority}?:priorities.firstOrNull()
                            if(focused&&!openFocus.active&&priorities.size>1)Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){priorities.forEach{p->FilterChip(selected=p.id==chosen?.id,onClick={chosenPriority=p.id},label={Text(p.displayTitle(),maxLines=1)},modifier=Modifier.weight(1f))}}
                            GlassOpenFocusDashboard(openFocus,timer,chosen,displayDay,if(openFocus.active)actionable.find{it.id==openFocus.taskId}?.displayTitle() else null,onStats={tab=3})
                        }else{
                        val chosen=if(timer.running||timer.remaining!=timer.duration)actionable.find{it.id==timer.taskId&&!it.reminder} else unfinished.find{it.id==timer.taskId && !it.reminder && !it.isDone(displayDay)} ?: next
                        var taskPicker by remember{mutableStateOf(false)}
                        GlassTimerDashboard(timer,chosen?.displayTitle(),{
                            if(timer.running||timer.remaining!=timer.duration||chosen==null||timer.phase!=Phase.FOCUS)timer.startPause()
                            else timer.startForTask(chosen.id)
                        },onStats={tab=3})
                        GlassTonalButton(onClick={taskPicker=true},enabled=!timer.running&&timer.remaining==timer.duration,modifier=Modifier.fillMaxWidth()){
                            Icon(Icons.Outlined.TaskAlt,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp))
                            Text(chosen?.displayTitle()?:tr("Choose task","タスクを選択"),Modifier.weight(1f),maxLines=1)
                            Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp))
                        }
                        if(taskPicker)FocusTaskPicker(unfinished.filter{!it.reminder&&!it.isDone(displayDay)},timer.taskId,{taskPicker=false},{id->timer.attach(id);taskPicker=false})
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            TimerSettingsButton(timer,Modifier.weight(1f))
                            GlassTonalButton(onClick={checkOpen=true},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=8.dp,vertical=10.dp)){Icon(Icons.Outlined.Bolt,null,Modifier.size(18.dp));Spacer(Modifier.width(5.dp));Text(if(state.checkins.any{it.date==displayDay})tr("Edit check-in","振り返りを編集")else tr("Daily check-in","今日の振り返り"),maxLines=1)}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            GlassTonalButton(onClick={editor=null;editOpen=true},modifier=Modifier.weight(1f)){Icon(Icons.Outlined.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Add task","追加"))}
                            GlassTonalButton(onClick={if(focusRequested){weekOpenedFromDay=false;weekPlanOpen=true}else planOpen=true},modifier=Modifier.weight(1f)){Icon(Icons.Outlined.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(if(focusRequested)tr("Plan week","週間計画")else tr("Plan day","計画"))}
                        }
                        }
                    }
                    if(screen==0&&displayDay==adaptiveDay&&adaptive.enabled)item{
                        AdaptiveCard(adaptiveLoad,adaptivePlan,focusBusy,{adaptivePreview=adaptivePlan},{checkOpen=true},{dayFocus.choose(displayDay,adaptivePlan.priorities);dayFocus.setEnabled(displayDay,true)})
                    }
                    if(screen==0&&displayDay==LocalDate.now()&&proactive.enabled)item{
                        val tracked=Analytics.build(state,displayDay,1,adaptiveRecords,timer::minutes,dayFocus::enabled).days.single()
                        val nudges=Proactive.review(state,displayDay,priorityIds,focusRequested,tracked.work,tracked.recordedRest).filterNot{proactive.hidden(displayDay,it.kind)}
                        ProactiveCard(nudges,{kind->when(kind){
                            NudgeKind.CHECK_IN->checkOpen=true
                            NudgeKind.PRIORITIES->proactivePriorityPicker=true
                            NudgeKind.DEADLINE,NudgeKind.OVERDUE->tab=6
                            else->if(focusRequested){weekOpenedFromDay=false;weekPlanOpen=true}else planOpen=true
                        }},{proactive.dismiss(displayDay,it)})
                        if(proactivePriorityPicker)DayPriorityPicker(unfinished.filter{!it.reminder&&!it.isDone(displayDay)},priorityIds,{proactivePriorityPicker=false},{ids->dayFocus.choose(displayDay,ids);proactivePriorityPicker=false})
                    }
                    item{
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){Icon(Icons.Outlined.DateRange,null,Modifier.size(25.dp));Text(if(displayDay==LocalDate.now())tr("Today","今日")else tr("Schedule","予定"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold)}
                                Text(dateLabel(displayDay),color=muted,style=MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick={day=displayDay.minusDays(1);month=YearMonth.from(day)}){Icon(Icons.Default.ChevronLeft,tr("Previous day","前日"))}
                            IconButton(onClick={day=displayDay.plusDays(1);month=YearMonth.from(day)}){Icon(Icons.Default.ChevronRight,tr("Next day","翌日"))}
                        }
                        Text("${onDay.count{it.isDone(displayDay)}} / ${onDay.size} "+tr("completed","完了"),style=MaterialTheme.typography.bodySmall,color=muted)
                        if(displayDay!=LocalDate.now())TextButton(onClick={day=LocalDate.now();month=YearMonth.from(day)}){Text(tr("Back to today","今日に戻る"))}
                    }
                    if(screen==1) item{FlowSectionTitle(tr("Schedule","スケジュール"),unfinished.size)}
                    if(unfinished.isEmpty())item{
                        Text(if(onDay.isEmpty())tr("Nothing scheduled. Tap + to add a task.","予定はありません。＋で追加できます。")else tr("No remaining scheduled tasks.","未完了の予定タスクはありません。"),color=muted,style=MaterialTheme.typography.bodyMedium)
                    }
                    if(focused){
                        item{FlowSectionTitle(tr("Main priorities","主な優先事項"),priorities.size)}
                        items(priorities,key={it.id}){task->TaskCard(task,displayDay,{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155)),highlight=true)}
                        val other=unfinished.filter{it.id !in priorities.map{p->p.id}}
                        val scheduled=other.filter{it.reminder||it.time!=null}
                        val flexible=other.filter{it !in scheduled}
                        if(scheduled.isNotEmpty()){item{FlowSectionTitle(tr("Scheduled & reminders","予定・リマインダー"),scheduled.size)};items(scheduled,key={it.id}){task->TaskCard(task,displayDay,{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155)))}}
                        if(flexible.isNotEmpty()){
                            item{FlowSectionTitle(tr("Other tasks","その他のタスク"),flexible.size,showOtherFocusTasks,{showOtherFocusTasks=!showOtherFocusTasks})}
                            if(showOtherFocusTasks)items(flexible,key={it.id}){task->TaskCard(task,displayDay,{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155)))}
                        }
                    }else{items(unfinished,key={it.id}){task->TaskCard(task,displayDay,{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155)),highlight=screen==0&&task.id==next?.id)}}
                    item{FlowOverview(displayDay,onDay,{if(focusRequested){weekOpenedFromDay=false;weekPlanOpen=true}else planOpen=true},{checkOpen=true},state.checkins.find{it.date==displayDay},focusRequested)}
                    if(completed.isNotEmpty()){
                        item{FlowSectionTitle(tr("Completed","完了"),completed.size,showDone,{showDone=!showDone})}
                        if(showDone)items(completed,key={it.id}){task->TaskCard(task,displayDay,{toggleTask(task.id,displayDay)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=secretaryTween(170),placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155)))}
                    }
                    if(screen == 0 && overdue.isNotEmpty()) { item { FlowSectionTitle(tr("Overdue","期限超過"),overdue.size) }; items(overdue, key = { "overdue-${it.id}" }) { task -> TaskCard(task, task.date, { toggleTask(task.id,task.date) }, { editor = task; editOpen = true }, { move = task }, { remove = task },Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155))) } }
                    if(screen == 0) {
                        if(backlog.isNotEmpty()) {
                            item { FlowSectionTitle(tr("Unscheduled","日付なし"),backlog.size,showBacklog,{showBacklog=!showBacklog}) }
                            if(showBacklog)items(backlog,key={"backlog-${it.id}"}) { task -> TaskCard(task,task.date,{toggleTask(task.id,task.date)},{editor=task;editOpen=true},{move=task},{remove=task},Modifier.animateItem(fadeInSpec=null,placementSpec=secretarySpring(),fadeOutSpec=secretaryTween(155))) }
                        }
                        if(proactive.enabled&&displayDay!=LocalDate.now()&&suggestionsForDay.isNotEmpty())item{FlowSectionTitle(tr("Suggestions","おすすめ"),suggestionsForDay.size,showSuggestions,{showSuggestions=!showSuggestions});if(showSuggestions)Section{suggestionsForDay.forEach{Text(it,style=MaterialTheme.typography.bodyMedium)}}}
                    }
                }
                2 -> {
                    item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(tr("Goals & projects","目標・プロジェクト"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold)
                        Text(tr("Connect daily work to long-term outcomes.","毎日の作業を長期目標につなげます。"),style=MaterialTheme.typography.bodySmall,color=muted)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            WorkspaceTile(Icons.Outlined.Flag,tr("Time goal","時間目標"),state.goals.count{!it.archived&&it.kind==GoalKind.TIME}.toString(),{goalEdit=Goal(title="",target=600,area=Area.JAPANESE);goalOpen=true},Modifier.weight(1f))
                            WorkspaceTile(Icons.Outlined.FolderOpen,tr("Project","プロジェクト"),state.goals.count{!it.archived&&it.kind==GoalKind.PROJECT}.toString(),{goalEdit=Goal(title="",target=600,area=Area.PROJECT,kind=GoalKind.PROJECT);goalOpen=true},Modifier.weight(1f))
                        }
                    }}
                    val activeGoals=state.goals.filter{!it.archived}
                    if(activeGoals.isEmpty())item{Text(tr("Create a time goal or a project to get started.","時間目標またはプロジェクトを作成しましょう。"),style=MaterialTheme.typography.bodyMedium,color=muted)}
                    if(state.goals.any{it.archived})item{Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Show archived","保管済みを表示"),Modifier.weight(1f));Switch(showArchivedGoals,{showArchivedGoals=it})}}
                    items(state.goals.filter{!it.archived||showArchivedGoals},key={it.id}){g->
                        GoalProjectCard(g,state.tasks,LocalDate.now(),{updated->commit(state.copy(goals=state.goals.map{if(it.id==updated.id)updated else it}))},{goalEdit=g;goalOpen=true},{removeGoal=g},{linkGoal=g.id},{task->editor=task;editOpen=true})
                    }
                }
                3 -> { item { AnalyticsScreen(state,timer,dayFocus,{day=LocalDate.now();checkOpen=true}) } }
                4 -> { item { if(openFocus.active||(dayFocus.enabled(LocalDate.now())&&!timer.running&&timer.remaining==timer.duration)){val selected=dayFocus.priorities(LocalDate.now()).mapNotNull{id->actionable.find{it.id==id&&!it.reminder&&!it.isDone(LocalDate.now())}}.firstOrNull();OpenFocusPanel(openFocus,timer,selected,LocalDate.now(),if(openFocus.active)actionable.find{it.id==openFocus.taskId}?.displayTitle() else null);TimerSettingsButton(timer);FocusSummary(timer)}else FocusScreen(timer,actionable.filter{!it.reminder}) } }
                8 -> { item { FlowMore(state.goals.size,CollectionCatalog.visibleRecords(state).values.count{!it.deleted}, {tab=it},{aiSettingsFromChat=false;settingsPage="hub";settings=true},{day=LocalDate.now();checkOpen=true},{androidOpen=true}); if(sheets.configured){ OutlinedButton(onClick={if(syncConflicts.isNotEmpty())conflictsOpen=true else refreshSheets()},enabled=!sheets.busy&&!readBlocked&&!saveFailed,modifier=Modifier.fillMaxWidth()){ if(sheets.busy)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp) else Icon(Icons.Outlined.Sync,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Sync tasks","タスクを同期")) };Text(sheets.status(),style=MaterialTheme.typography.bodySmall,color=muted) } else TextButton(onClick={connectionOpen=true}){Text(tr("Google Sheets connection","Google Sheets接続"))} } }
                else -> {}
            }
        }

        }
        }
        }
    }
    if(androidOpen) AndroidControls(context,{androidOpen=false},{DeviceFeatures.refresh(context,state);BackgroundSync.schedule(context)})
    fun taskStillCurrent(original: Task): Boolean {
        if (state.tasks.find { it.id == original.id } == original) return true
        error = tr("This task changed. Open it again to see the latest version.","タスクが変更されました。開き直して最新版を確認してください。")
        return false
    }
    if(editOpen) TaskEditor(editor, day, { editOpen = false }, { t ->
        val original = editor
        if (original != null && !taskStillCurrent(original)) editOpen = false
        else if(commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + t),track=true)) editOpen = false
    })
    if(checkOpen) CheckEditor(day,state.checkins.find { it.date == day }, { checkOpen = false }, { c -> commit(state.copy(checkins = state.checkins.filterNot { it.date == c.date } + c)); checkOpen = false })
    if(goalOpen) GoalEditor(goalEdit,{ goalOpen = false }, { g -> if(commit(state.copy(goals = state.goals.filterNot { it.id == g.id } + g)))goalOpen = false })
    linkGoal?.let{id->state.goals.find{it.id==id}?.let{g->GoalTaskLinks(g,state.tasks,{linkGoal=null},{ids->if(commit(state.copy(goals=state.goals.map{if(it.id==id)it.copy(taskIds=ids)else it})))linkGoal=null})}}
    removeGoal?.let { g -> AlertDialog(onDismissRequest = { removeGoal = null }, title = { Text(tr("Delete goal?","目標を削除しますか？")) }, text = { Text(g.title+"\n"+tr("Linked tasks will not be deleted.","連携タスクは削除されません。")) }, confirmButton = { TextButton(onClick = { commit(state.copy(goals = state.goals.filterNot { it.id == g.id })); removeGoal = null }) { Text(tr("Delete","削除")) } }, dismissButton = { TextButton(onClick = { removeGoal = null }) { Text(tr("Cancel","キャンセル")) } }) }
    move?.let { t ->
        val occurrence = if(t.occurs(day)) day else t.date
        MoveDialog(maxOf(LocalDate.now(), occurrence), { move = null }, { target ->
            if (taskStillCurrent(t)) commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + reschedule(t,occurrence,target)),track=true)
            move = null
        })
    }
    remove?.let { t ->
        AlertDialog(onDismissRequest = { remove = null },
            title = { Text(if(t.isActionable())tr("Delete task?","タスクを削除しますか？")else tr("Delete list item?","項目を削除しますか？")) },
            text = { Text(if(t.repeat == Repeat.NONE) t.displayTitle() else t.displayTitle()+"\n"+tr("The entire series and its history will be deleted.","シリーズと履歴がすべて削除されます。")) },
            confirmButton = { TextButton(onClick = {
                if (taskStillCurrent(t)) commit(state.removeTask(t), track=true)
                remove = null
            }) { Text(tr("Delete","削除")) } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text(tr("Cancel","キャンセル")) } })
    }
    LaunchedEffect(timer,foreground) {
        while(foreground) {
            timer.tick()
            openFocus.tick()
            val now = java.time.LocalDateTime.now()
            adaptiveMinute = now.toLocalTime().withSecond(0).withNano(0)
            if (currentDate != now.toLocalDate() && !editOpen && !checkOpen && move == null && !planOpen && !weekPlanOpen) {
                if (tab == 0 && day == currentDate) {
                    day = now.toLocalDate()
                    month = YearMonth.from(day)
                }
                currentDate = now.toLocalDate()
            }
            delay(500L)
        }
    }
    if(settings&&!aiSettings){
        val closeSettings={if(settingsPage=="hub")settings=false else settingsPage="hub"}
        when(settingsPage){
            "notifications"->AndroidControls(context,{settingsPage="hub"},{DeviceFeatures.refresh(context,state);BackgroundSync.schedule(context)})
            "appearance"->SecretaryPanel(onDismissRequest=closeSettings,title={Text(tr("Appearance & language","外観・言語"))},confirmButton={TextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){PreferenceControls(prefs)}})
            "planning"->SecretaryPanel(onDismissRequest=closeSettings,title={Text(tr("Planning & focus","計画・集中"))},confirmButton={TextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                SettingToggle(tr("Adaptive day","適応型の一日"),tr("Recalculate priorities and workload as activity changes.","活動に応じて優先事項と負荷の目安を更新します。"),adaptive.enabled,{adaptive.enable(it);AdaptiveAlerts.schedule(context)})
                SettingToggle(tr("Automatically move flexible tasks","柔軟なタスクを自動移動"),tr("Optional overload adjustments, at most once per day. Off by default.","任意：過負荷の調整を一日一回まで自動適用します。"),adaptive.autoMove,{adaptive.move(it)})
                SettingToggle(tr("Proactive alerts","先回り通知"),tr("Optional local alerts outside the app. Quiet during focus.","任意：アプリ外で通知します。集中中は通知しません。"),adaptive.alerts,{adaptive.notify(it);AdaptiveAlerts.schedule(context)})
                SettingToggle(tr("Proactive suggestions","先回りの提案"),tr("Show local deadline, workload and recovery suggestions on Today.","今日の画面に期限・作業量・休憩の提案を表示します。"),proactive.enabled,{proactive.updateEnabled(it)})
                SettingToggle(tr("Daily briefing","毎日の概要通知"),tr("An optional morning notification using only your local tasks.","端末内のタスクだけを使う朝の通知です。"),proactive.briefing,{proactive.updateBriefing(it);DeviceFeatures.scheduleBriefing(context)})
                if(proactive.briefing){Text(tr("Briefing hour","通知時刻")+": "+String.format(java.util.Locale.ROOT,"%02d:00",proactive.hour));Slider(proactive.hour.toFloat(),{proactive.updateHour(it.toInt())},valueRange=6f..12f,steps=5,onValueChangeFinished={DeviceFeatures.scheduleBriefing(context)})}
                if(proactive.briefing&&!DeviceFeatures.allowed(context))Text(tr("Allow notifications in Notifications & widgets first.","通知・ウィジェットで通知を許可してください。"),color=MaterialTheme.colorScheme.error)
                HorizontalDivider()
                TimerSettingsButton(timer)
                Text(tr("Day focus uses one or two priorities, not a countdown. Standard mode uses a timed daily schedule.","一日集中では1〜2件の優先事項を使います。通常モードでは時刻指定の計画を使います。"),style=MaterialTheme.typography.bodySmall)
            }})
            "data"->SecretaryPanel(onDismissRequest=closeSettings,title={Text(tr("Data & sync","データ・同期"))},confirmButton={TextButton(onClick=closeSettings){Text(tr("Done","完了"))}},text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                SettingsLink(Icons.Outlined.Sync,tr("Google Sheets","Google Sheets"),sheets.status(),{connectionOpen=true})
                if(syncConflicts.isNotEmpty())SettingsLink(Icons.Outlined.Warning,tr("Review conflicts","競合を確認"),syncConflicts.size.toString(),{conflictsOpen=true})
                HorizontalDivider()
                Text(tr("Backup & restore","バックアップ・復元"),style=MaterialTheme.typography.titleMedium)
                Text(tr("Backups contain planner data; AI chats and device settings are stored separately.","バックアップは予定データのみです。AI会話と端末設定は別に保存されます。"),style=MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick={export.launch("secretary-backup.json")},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text(tr("Export JSON","JSONをエクスポート"))}
                OutlinedButton(onClick={importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text(tr("Import JSON","JSONをインポート"))}
                OutlinedButton(onClick={sheetLauncher.launch(arrayOf("text/csv","text/plain","application/octet-stream","*/*"))},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text(tr("Import / refresh Sheets CSV","Sheets CSVの更新・追加"))}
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
                    TextButton(enabled=!sheets.busy&&c.remote!=null,onClick={commit(TwoWaySync.resolve(state,c.id,c.remote,c.deleted,true));syncConflicts=syncConflicts.filterNot{it.id==c.id}}){Text(tr("Keep local","端末を保持"))}
                    TextButton(enabled=!sheets.busy&&(c.remote!=null||c.deleted),onClick={commit(TwoWaySync.resolve(state,c.id,c.remote,c.deleted,false));syncConflicts=syncConflicts.filterNot{it.id==c.id}}){Text(tr("Use sheet","シートを使用"))}
                }
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick={conflictsOpen=false;refreshSheets()}){Text(tr("Sync now","今すぐ同期"))}},dismissButton={TextButton(onClick={conflictsOpen=false}){Text(tr("Close","閉じる"))}})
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
        },confirmButton={TextButton(enabled=plan.added+plan.updated>0,onClick={if(commit(state.copy(tasks=plan.tasks)))sheetCandidate=null}){Text(tr("Apply refresh","更新を適用"))}},dismissButton={TextButton(onClick={sheetCandidate=null}){Text(tr("Close","閉じる"))}})
    }
    importCandidate?.let { candidate -> AlertDialog(onDismissRequest = { importCandidate = null }, title = { Text(tr("Restore backup?","バックアップを復元しますか？")) }, text = { Text(tr("Current data will be replaced.","現在のデータが置き換えられます。")+" "+tr("Tasks","タスク")+": ${candidate.tasks.size} · "+tr("Goals","目標")+": ${candidate.goals.size} · "+tr("Check-ins","振り返り")+": ${candidate.checkins.size}") }, confirmButton = { TextButton(enabled = !sheets.busy, onClick = {
            if (commit(candidate, recovery=true)) {
                syncConflicts = emptyList()
                collectionConflicts = emptyList()
                lastAiChanges = emptyList()
                importCandidate = null
            }
        }) { Text(tr("Replace","置き換える")) } }, dismissButton = { TextButton(onClick = { importCandidate = null }) { Text(tr("Cancel","キャンセル")) } }) }
    error?.let { e -> AlertDialog(onDismissRequest = { error = null }, title = { Text(tr("Error","エラー")) }, text = { Text(e) }, confirmButton = { TextButton(onClick = { error = null; if(saveFailed)commit(state,true) }) { Text(if(saveFailed)tr("Retry saving","保存を再試行") else "OK") } }) }
}

@Composable private fun Heading(title: String, subtitle: String) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(subtitle,color=muted) } }
@Composable private fun Section(content: @Composable ColumnScope.() -> Unit) { Surface(color = panel, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } }
@Composable private fun Metric(label: String, value: String, modifier: Modifier) { Surface(modifier, shape = RoundedCornerShape(20.dp), color = panel) { Column(Modifier.padding(12.dp)) { Text(label,color=muted,style=MaterialTheme.typography.labelSmall); Text(value,color=lavender,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) } } }
@Composable private fun TaskCard(t:Task,day:LocalDate,toggle:()->Unit,edit:()->Unit,move:()->Unit,remove:()->Unit,modifier:Modifier=Modifier,highlight:Boolean=false) {
    val done=t.isDone(day)
    val colorScheme=MaterialTheme.colorScheme
    val cardColor by animateColorAsState(if(done)colorScheme.secondaryContainer else if(t.reminder)colorScheme.surfaceContainerHighest.copy(alpha=.65f) else colorScheme.surfaceContainerLow,secretaryTween(),label="task surface")
    val titleColor by animateColorAsState(if(done)colorScheme.onSecondaryContainer.copy(alpha=.72f) else colorScheme.onSurface,secretaryTween(),label="title color")
    val checkScale=remember(t.id,day){Animatable(1f)}
    var previous by remember(t.id,day){mutableStateOf(done)}
    LaunchedEffect(done){
        val newlyCompleted=done&&!previous
        previous=done
        if(newlyCompleted){checkScale.snapTo(.82f);checkScale.animateTo(1f,spring(dampingRatio=.48f,stiffness=Spring.StiffnessMedium))}
        else checkScale.snapTo(1f)
    }
    val accent=t.area.tint()
    Surface(color=Color.Transparent,shape=RoundedCornerShape(24.dp),modifier=modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(24.dp),highlighted=highlight&&!done&&!t.reminder,subtle=true,base=cardColor),tonalElevation=0.dp) {
        Row(Modifier.padding(horizontal=if(compactTasks)6.dp else 12.dp,vertical=if(compactTasks)2.dp else 10.dp),verticalAlignment=Alignment.CenterVertically) {

            Box(Modifier.graphicsLayer{scaleX=checkScale.value;scaleY=checkScale.value}){
                IconToggleButton(checked=done,onCheckedChange={toggle()}){Icon(if(done)Icons.Outlined.CheckCircle else if(t.reminder)Icons.Outlined.NotificationsNone else Icons.Outlined.RadioButtonUnchecked,(if(t.reminder)tr("Dismiss reminder","リマインダーを完了")else tr("Complete task","タスクを完了"))+": "+t.displayTitle(),tint=if(done)colorScheme.primary else colorScheme.onSurfaceVariant)}
            }
            Column(Modifier.weight(1f).clickable(onClick=edit),verticalArrangement=Arrangement.spacedBy(if(compactTasks)2.dp else 4.dp)){
                if(!compactTasks)Text("${t.time?.toString() ?: tr("No time","時刻なし")} · ${if(t.minutes==0)tr("No estimate","見積もりなし")else minutesLabel(t.minutes)} · ${t.area.display()}",color=colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                Text(t.displayTitle(),color=titleColor,style=if(compactTasks)MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium,textDecoration=if(done)TextDecoration.LineThrough else TextDecoration.None)
                if(!compactTasks && t.repeat!=Repeat.NONE)Text(t.repeat.label() + if(t.interval>1)" · "+tr("Interval","間隔")+" ${t.interval}" else "",color=colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
                if(t.source["Дедлайн"].orEmpty().isNotBlank())Text(tr("Deadline","期限")+": "+t.source["Дедлайн"].orEmpty(),color=colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
            }
            if(compactTasks && (t.minutes>0 || t.time!=null)) Column(Modifier.padding(start=6.dp),horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(2.dp)){
                if(t.time!=null)Text(t.time.toString(),style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Medium,color=colorScheme.onSurface)
                if(t.minutes>0&&!t.reminder)Surface(shape=CircleShape,color=colorScheme.primary.copy(alpha=.09f)){Text(minutesLabel(t.minutes),Modifier.padding(horizontal=7.dp,vertical=2.dp),style=MaterialTheme.typography.labelSmall,color=colorScheme.onSurfaceVariant)}
            }
            var expanded by remember{mutableStateOf(false)}
            Box {
                IconButton(onClick={expanded=true}){Icon(Icons.Outlined.MoreHoriz,contentDescription=tr("Task options","タスクのオプション"),modifier=Modifier.size(20.dp))}
                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                    DropdownMenuItem(text={Text(if(t.repeat!=Repeat.NONE)tr("Edit series","シリーズを編集")else tr("Edit","編集"))},onClick={expanded=false;edit()},leadingIcon={Icon(Icons.Default.Edit,null)})
                    DropdownMenuItem(text={Text(tr("Reschedule","日付を変更"))},enabled=!done,onClick={expanded=false;move()},leadingIcon={Icon(Icons.Default.DateRange,null)})
                    DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={expanded=false;remove()},leadingIcon={Icon(Icons.Default.Delete,null)})
                }
            }
        }
    }
}
@Composable private fun MonthCalendar(month: YearMonth, day: LocalDate, tasks: List<Task>, prev: () -> Unit, next: () -> Unit, select: (LocalDate) -> Unit) { Section { Row(verticalAlignment=Alignment.CenterVertically) { TextButton(onClick=prev){Text("‹")}; Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag(appLanguage))),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium); TextButton(onClick=next){Text("›")} }; Row { listOf(tr("Mon","月"),tr("Tue","火"),tr("Wed","水"),tr("Thu","木"),tr("Fri","金"),tr("Sat","土"),tr("Sun","日")).forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=muted,style=MaterialTheme.typography.labelSmall)} } }; val offset=month.atDay(1).dayOfWeek.value-1; val cells=((offset+month.lengthOfMonth()+6)/7)*7; (0 until cells step 7).forEach { row -> Row { (row until row+7).forEach { i -> val n=i-offset+1; Box(Modifier.weight(1f).height(44.dp),contentAlignment=Alignment.Center) { if(n in 1..month.lengthOfMonth()) { val d=month.atDay(n); Column(Modifier.fillMaxSize().background(if(d==day) lavender.copy(alpha=.22f) else Color.Transparent,RoundedCornerShape(9.dp)).clickable{select(d)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) { Text("$n",color=if(d==day) lavender else secretaryColorScheme.onSurface); if(tasks.any{it.occurs(d) && !it.isDone(d)}) Box(Modifier.size(4.dp).background(lavender,RoundedCornerShape(2.dp))) } } } } } } } }

@Composable private fun Field(value: String, change: (String)->Unit, label: String, numeric: Boolean=false) { OutlinedTextField(value=value,onValueChange=change,label={Text(label)},shape=RoundedCornerShape(18.dp),modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text)) }
@Composable private fun <T> Choice(label: String, options: List<T>, current: T, show: (T)->String, change: (T)->Unit) { var open by remember { mutableStateOf(false) }; Box { OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) { Text("$label: ${show(current)}") }; DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { value -> DropdownMenuItem(text={Text(show(value))},onClick={change(value);open=false}) } } } }
@Composable private fun MoveDialog(day: LocalDate, dismiss: ()->Unit, save: (LocalDate)->Unit) {
    val today = LocalDate.now()
    var target by remember(day) { mutableStateOf(day.plusDays(1).toString()) }
    val parsed = runCatching { LocalDate.parse(target.trim()) }.getOrNull()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Reschedule task","タスクの日付を変更")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Only the selected occurrence is moved.","選択した回のみ変更します。"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(parsed == today, { target = today.toString() }, label = { Text(tr("Today","今日")) })
                    FilterChip(parsed == today.plusDays(1), { target = today.plusDays(1).toString() }, label = { Text(tr("Tomorrow","明日")) })
                }
                Field(target, { target = it }, tr("Date YYYY-MM-DD","日付 YYYY-MM-DD"))
                if (parsed == null) Text(tr("Invalid date","無効な日付"), color=secretaryColorScheme.error)
            }
        },
        confirmButton = { TextButton(enabled=parsed != null, onClick={ parsed?.let(save) }) { Text(tr("Reschedule","日付を変更")) } },
        dismissButton = { TextButton(onClick=dismiss) { Text(tr("Cancel","キャンセル")) } }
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
                FilterChip(selected=kind==GoalKind.TIME,onClick={kind=GoalKind.TIME},label={Text(tr("Time goal","時間目標"))})
                FilterChip(selected=kind==GoalKind.PROJECT,onClick={kind=GoalKind.PROJECT},label={Text(tr("Project","プロジェクト"))})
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
    },confirmButton={Button(onClick={runCatching{
        require(title.isNotBlank());val begin=LocalDate.parse(start.trim());val end=due.trim().takeIf{it.isNotBlank()}?.let(LocalDate::parse);require(end==null||end>=begin)
        val minutes=if(kind==GoalKind.TIME)target.toInt().also{require(it>0)}else goal?.target?:600
        val old=goal?:Goal(title=title,target=minutes,area=area)
        val steps=milestones.lines().map{it.trim()}.filter{it.isNotBlank()}.distinct().take(100).map{label->old.milestones.find{it.title==label}?:GoalMilestone(label)}
        old.copy(title=title.trim(),target=minutes,area=area,start=begin,kind=kind,due=end,notes=notes.trim(),milestones=steps)
    }.onSuccess(save).onFailure{err=tr("Check the title, dates and target time.","名前、日付、目標時間を確認してください。")}}){Text(tr("Save","保存"))}})
}
@Composable private fun CheckEditor(day: LocalDate, check: Checkin?, dismiss: ()->Unit, save: (Checkin)->Unit) {
    var energy by remember(day){mutableFloatStateOf((check?.energy?:5).toFloat())}
    var motivation by remember(day){mutableFloatStateOf((check?.motivation?:5).toFloat())}
    var concentration by remember(day){mutableFloatStateOf((check?.concentration?:5).toFloat())}
    var rateConcentration by remember(day){mutableStateOf(check?.concentration!=null)}
    var sleep by remember(day){mutableStateOf(check?.sleep?.toString().orEmpty())}
    var notes by remember(day){mutableStateOf(check?.notes.orEmpty())}
    val hours=sleep.replace(',','.').toDoubleOrNull()
    val valid=hours!=null&&hours in 0.0..24.0
    SecretaryPanel(onDismissRequest=dismiss,title={Column{Text(tr("Daily check-in","今日の振り返り"));Text(day.toString(),style=MaterialTheme.typography.bodySmall)}},actionsAtTop=true,
        confirmButton={Button(enabled=valid,onClick={save(Checkin(day,energy.toInt(),motivation.toInt(),hours!!,notes.trim(),concentration.toInt().takeIf{rateConcentration}))}){Text(tr("Save","保存"))}},
        text={Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Text(tr("Energy","活力")+": ${energy.toInt()}/10",style=MaterialTheme.typography.titleMedium)
            Slider(energy,{energy=it},valueRange=1f..10f,steps=8)
            Text(tr("Motivation","意欲")+": ${motivation.toInt()}/10",style=MaterialTheme.typography.titleMedium)
            Slider(motivation,{motivation=it},valueRange=1f..10f,steps=8)
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Rate concentration","集中力を記録"),Modifier.weight(1f));Switch(rateConcentration,{rateConcentration=it})}
            if(rateConcentration){Text(tr("Concentration","集中力")+": ${concentration.toInt()}/10");Slider(concentration,{concentration=it},valueRange=1f..10f,steps=8)}
            OutlinedTextField(sleep,{sleep=it.take(5)},label={Text(tr("Sleep (hours)","睡眠時間"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,isError=sleep.isNotBlank()&&!valid,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(notes,{notes=it},label={Text(tr("What went well? What got in the way?","うまくいったこと、妨げになったことは？"))},modifier=Modifier.fillMaxWidth(),minLines=3)
        }})
}
