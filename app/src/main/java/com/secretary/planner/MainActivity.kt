package com.secretary.planner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
private fun Repeat.label() = when(this) { Repeat.NONE -> tr("Does not repeat","繰り返さない"); Repeat.DAILY -> tr("Daily","毎日"); Repeat.WEEKLY -> tr("Weekly","毎週"); Repeat.MONTHLY -> tr("Monthly","毎月"); Repeat.YEARLY -> tr("Yearly","毎年") }

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        val loaded = runCatching { store.load() }
        setContent {
            val context = LocalContext.current
            val prefs = remember { context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE) }
            LaunchedEffect(Unit) { appLanguage=prefs.getString("language","en") ?: "en"; appTheme=prefs.getString("theme","system") ?: "system"; dynamicPalette=prefs.getBoolean("dynamic",true) }
            val dark = when(appTheme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            val scheme = if(dynamicPalette && Build.VERSION.SDK_INT>=31) { if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) } else { if(dark) darkColorScheme(primary=Color(0xFFB5A4FF)) else lightColorScheme(primary=Color(0xFF65558F)) }
            MaterialTheme(colorScheme=scheme) { Secretary(store,loaded.getOrDefault(State()),loaded.exceptionOrNull()?.message) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Secretary(store: Store, initial: State, loadError: String?) {
    var state by remember { mutableStateOf(initial) }
    var tab by remember { mutableStateOf(0) }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var month by remember { mutableStateOf(YearMonth.from(day)) }
    var editor by remember { mutableStateOf<Task?>(null) }
    var editOpen by remember { mutableStateOf(false) }
    var checkOpen by remember { mutableStateOf(false) }
    var goalOpen by remember { mutableStateOf(false) }
    var goalEdit by remember { mutableStateOf<Goal?>(null) }
    var move by remember { mutableStateOf<Task?>(null) }
    var remove by remember { mutableStateOf<Task?>(null) }
    var removeGoal by remember { mutableStateOf<Goal?>(null) }
    var settings by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(loadError?.let { tr("Could not read data. Restore a backup in Settings.","データを読み込めません。設定からバックアップを復元してください。") }) }
    var readBlocked by remember { mutableStateOf(loadError != null) }
    var importCandidate by remember { mutableStateOf<State?>(null) }
    var sheetCandidate by remember { mutableStateOf<SheetImportResult?>(null) }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE) }
    val timer = remember { FocusTimer(context) }
    fun commit(next: State, recovery: Boolean = false) {
        if (readBlocked && !recovery) { error = tr("Restore a backup before saving.","保存する前にバックアップを復元してください。"); return }
        runCatching { store.save(next) }.onSuccess { state = next; readBlocked = false }.onFailure { error = tr("Could not save data.","データを保存できませんでした。") }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(Store.encode(state).toByteArray(Charsets.UTF_8)) } ?: throw IllegalStateException(tr("Could not open file","ファイルを開けませんでした")) }.onFailure { error = tr("Could not export backup.","バックアップを保存できませんでした。") }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { Store.decode(it.readText()) } ?: throw IllegalStateException(tr("Could not open file","ファイルを開けませんでした")) }.onSuccess { importCandidate = it }.onFailure { error = tr("Could not import backup.","バックアップを読み込めませんでした。") }
    }
    val sheetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { SheetImport.decode(it.readText()) } ?: error(tr("Could not open CSV","CSVを開けませんでした")) }.onSuccess { sheetCandidate = it }.onFailure { error = tr("Could not import CSV. Check the format.","CSVの形式を確認してください。") }
    }
    val nav = listOf(tr("Today","今日"),tr("Calendar","カレンダー"),tr("Goals","目標"),tr("Stats","統計"),tr("Focus","集中"),tr("AI","AI"))
    val icons = listOf(Icons.Default.Today,Icons.Default.DateRange,Icons.Default.Flag,Icons.Default.BarChart,Icons.Default.Timer,Icons.Default.AutoAwesome)
    Scaffold(containerColor = bg, topBar = { TopAppBar(title = { Text("Secretary", fontWeight = FontWeight.Bold) }, actions = { IconButton(onClick={settings=true}){Icon(Icons.Default.Settings,contentDescription=tr("Settings","設定"))} }, colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)) }, bottomBar = {
        NavigationBar(containerColor = panel) { nav.forEachIndexed { i, name -> NavigationBarItem(selected = tab == i, onClick = { tab = i; if(i == 0) day = LocalDate.now(); if(i == 1) month = YearMonth.from(day) }, icon = { Icon(icons[i],contentDescription=null) }, label = { Text(name, maxLines = 1) }) } }
    }, floatingActionButton = { if(tab in 0..2) FloatingActionButton(onClick = { if(tab == 2) { goalEdit = null; goalOpen = true } else { editor = null; editOpen = true } }, containerColor = lavender, contentColor = secretaryColorScheme.onPrimary) { Icon(Icons.Default.Add,contentDescription=tr("Add","追加")) } }) { padding ->
        val onDay = tasksOn(state.tasks, day)
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 92.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when(tab) {
                0, 1 -> {
                    if(tab == 1) item { MonthCalendar(month, day, state.tasks, { month = month.minusMonths(1) }, { month = month.plusMonths(1) }, { day = it }) }
                    item { Row(verticalAlignment = Alignment.CenterVertically) { TextButton(onClick = { day = day.minusDays(1); month = YearMonth.from(day) }) { Text("‹") }; Column(Modifier.weight(1f)) { Text(if(day == LocalDate.now()) tr("Today's plan","今日の計画") else tr("Schedule","予定"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(dateLabel(day), color = muted) }; TextButton(onClick = { day = day.plusDays(1); month = YearMonth.from(day) }) { Text("›") } } }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric(tr("Tasks","タスク"), "${onDay.count { it.isDone(day) }}/${onDay.size}", Modifier.weight(1f)); Metric(tr("Work","作業"), minutesLabel(onDay.filter { it.area != Area.REST }.sumOf { it.minutes }), Modifier.weight(1f)); Metric(tr("Rest","休憩"), minutesLabel(onDay.filter { it.area == Area.REST }.sumOf { it.minutes }), Modifier.weight(1f)) } }
                    if(tab == 0) item { Section { Text(tr("Local suggestions","おすすめ"), color = lavender, fontWeight = FontWeight.SemiBold); localizedSuggestions(state,day).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }; TextButton(onClick = { checkOpen = true }) { Text(tr("Daily check-in","今日の振り返り")) } } }
                    item { Text(tr("Schedule","スケジュール"), style = MaterialTheme.typography.titleLarge) }
                    if(onDay.isEmpty()) item { Section { Text(tr("No tasks","タスクはありません"), fontWeight = FontWeight.SemiBold); Text(tr("Tap + to add a task.","＋を押してタスクを追加。"), color = muted) } }
                    items(onDay, key = { it.id }) { task -> TaskCard(task, day, { commit(state.copy(tasks = state.tasks.map { if(it.id == task.id) it.toggle(day) else it })) }, { editor = task; editOpen = true }, { move = task }, { remove = task }) }
                    val overdue = state.tasks.filter { !it.unscheduled && it.repeat == Repeat.NONE && it.date < day && !it.isDone(it.date) && it.occurs(it.date) }
                    if(tab == 0 && overdue.isNotEmpty()) { item { Text(tr("Overdue","期限超過")+" · "+overdue.size, color = Color(0xFFFFC878), style = MaterialTheme.typography.titleLarge) }; items(overdue, key = { "overdue-${it.id}" }) { task -> TaskCard(task, task.date, { commit(state.copy(tasks = state.tasks.map { if(it.id == task.id) it.toggle(task.date) else it })) }, { editor = task; editOpen = true }, { move = task }, { remove = task }) } }
                    if(tab == 0) {
                        val backlog=state.tasks.filter { it.unscheduled && !it.isDone(it.date) }
                        if(backlog.isNotEmpty()) {
                            item { Text(tr("Unscheduled","日付なし")+" · "+backlog.size, style=MaterialTheme.typography.titleLarge) }
                            items(backlog,key={"backlog-${it.id}"}) { task -> TaskCard(task,task.date,{commit(state.copy(tasks=state.tasks.map { if(it.id==task.id)it.toggle(task.date) else it }))},{editor=task;editOpen=true},{move=task},{remove=task}) }
                        }
                    }
                }
                2 -> {
                    item { Heading(tr("Long-term goals","長期目標"), tr("Progress based on completed planned minutes since the start date.","開始日以降の完了タスクの予定時間に基づく進捗。")) }
                    if(state.goals.isEmpty()) item { Section { Text(tr("Tap + to create a goal.","＋を押して目標を追加。")) } }
                    items(state.goals, key = { it.id }) { g -> val done = completedMinutes(state.tasks,g.start,LocalDate.now(),g.area); Section { Row(verticalAlignment = Alignment.CenterVertically) { Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); Text("${(done.toDouble()/g.target*100).toInt().coerceIn(0,100)}%", color = g.area.tint()) }; LinearProgressIndicator(progress = { (done.toFloat()/g.target).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth(), color = g.area.tint()); Text("$done / "+minutesLabel(g.target)+" · "+g.area.display(), color = muted); Row { TextButton(onClick = { goalEdit = g; goalOpen = true }) { Text(tr("Edit","編集")) }; TextButton(onClick = { removeGoal = g }) { Text(tr("Delete","削除")) } } } }
                }
                3 -> {
                    val end = LocalDate.now(); val start = end.minusDays(6)
                    val rest = completedMinutes(state.tasks,start,end,Area.REST)
                    val total = completedMinutes(state.tasks,start,end)
                    item { Heading(tr("Stats","統計"), tr("Last 7 days · planned duration of completed tasks, separate from focus timer.","過去7日間 · 完了タスクの予定時間（集中タイマーとは別）。")) }
                    item { FocusSummary(timer) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Metric(tr("Productive time","作業時間"), minutesLabel(total-rest), Modifier.weight(1f)); Metric(tr("Rest","休憩"), minutesLabel(rest), Modifier.weight(1f)) } }
                    item { Section { Text(tr("Daily activity","日別の活動"), style = MaterialTheme.typography.titleMedium); val values = (0L..6L).map { val d = start.plusDays(it); completedMinutes(state.tasks,d,d) }; val max = maxOf(1,values.maxOrNull() ?: 1); values.forEachIndexed { i, value -> Row(verticalAlignment = Alignment.CenterVertically) { Text(start.plusDays(i.toLong()).format(DateTimeFormatter.ofPattern("dd.MM")), Modifier.width(52.dp), color = muted); LinearProgressIndicator(progress = { value.toFloat()/max }, modifier = Modifier.weight(1f)); Text("$value", Modifier.width(48.dp).padding(start=8.dp)) } } } }
                    item { Section { Text(tr("By category","カテゴリ別"), style = MaterialTheme.typography.titleMedium); Area.entries.forEach { area -> val mins = completedMinutes(state.tasks,start,end,area); Row(verticalAlignment = Alignment.CenterVertically) { Text(area.display(), Modifier.weight(1f)); Text(minutesLabel(mins), color = area.tint()) }; LinearProgressIndicator(progress = { if(total == 0) 0f else mins.toFloat()/total }, modifier = Modifier.fillMaxWidth(), color = area.tint()) } } }
                    item { Section { Text(tr("Check-in history","振り返り履歴"), style = MaterialTheme.typography.titleMedium); TextButton(onClick = { day = LocalDate.now(); checkOpen = true }) { Text(tr("Check in today","今日の振り返り")) }; state.checkins.sortedByDescending { it.date }.take(7).forEach { c -> Text("${c.date} · "+tr("Energy","活力")+" ${c.energy}/10 · "+tr("Sleep","睡眠")+" ${c.sleep} "+tr("h","時間")+" · "+tr("Motivation","意欲")+" ${c.motivation}/10", style = MaterialTheme.typography.bodySmall); if(c.notes.isNotBlank()) Text(c.notes,color=muted) } } }
                }
                4 -> { item { FocusScreen(timer,state.tasks) } }
                else -> {
                    item { Heading("Secretary AI", tr("Offline · ChatGPT is not connected","オフライン · ChatGPT未接続")) }
                    item { Section { Text(tr("Today's plan analysis","今日の計画の分析"), color = lavender, style = MaterialTheme.typography.titleMedium); localizedSuggestions(state,LocalDate.now()).forEach { Text(it) } } }
                    item { Section { Text(tr("ChatGPT integration","ChatGPT連携"), style = MaterialTheme.typography.titleMedium); Text(tr("Only local planning is available in this version. Sign-in, MCP and sync are future modules.","現在はローカル計画機能のみ利用可能です。ログイン、MCP、同期機能は今後追加予定です。"), color = muted); Text(tr("No data is sent to external services.","データは外部サービスに送信されません。"), color = secretaryColorScheme.secondary) } }
                }
            }
        }
    }
    if(editOpen) TaskEditor(editor, day, { editOpen = false }, { t -> commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + t)); editOpen = false })
    if(checkOpen) CheckEditor(day,state.checkins.find { it.date == day }, { checkOpen = false }, { c -> commit(state.copy(checkins = state.checkins.filterNot { it.date == c.date } + c)); checkOpen = false })
    if(goalOpen) GoalEditor(goalEdit,{ goalOpen = false }, { g -> commit(state.copy(goals = state.goals.filterNot { it.id == g.id } + g)); goalOpen = false })
    removeGoal?.let { g -> AlertDialog(onDismissRequest = { removeGoal = null }, title = { Text(tr("Delete goal?","目標を削除しますか？")) }, text = { Text(g.title) }, confirmButton = { TextButton(onClick = { commit(state.copy(goals = state.goals.filterNot { it.id == g.id })); removeGoal = null }) { Text(tr("Delete","削除")) } }, dismissButton = { TextButton(onClick = { removeGoal = null }) { Text(tr("Cancel","キャンセル")) } }) }
    move?.let { t -> val occurrence = if(t.occurs(day)) day else t.date; MoveDialog(occurrence, { move = null }, { target -> commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + reschedule(t,occurrence,target))); move = null }) }
    remove?.let { t -> AlertDialog(onDismissRequest = { remove = null }, title = { Text(tr("Delete task?","タスクを削除しますか？")) }, text = { Text(if(t.repeat == Repeat.NONE) t.displayTitle() else t.displayTitle()+"\n"+tr("The entire series and its history will be deleted.","シリーズと履歴がすべて削除されます。")) }, confirmButton = { TextButton(onClick = { commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id })); remove = null }) { Text(tr("Delete","削除")) } }, dismissButton = { TextButton(onClick = { remove = null }) { Text(tr("Cancel","キャンセル")) } }) }
    LaunchedEffect(timer) { while(true) { timer.tick(); kotlinx.coroutines.delay(500L) } }
    if(settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text(tr("Settings","設定")+" · 0.3.0") }, text = { Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) { PreferenceControls(prefs); HorizontalDivider(); Text(tr("Local storage. Export a backup before uninstalling.","端末内に保存されます。アンインストール前にバックアップを作成してください。")); OutlinedButton(onClick = { settings = false; export.launch("secretary-backup.json") }, enabled = !readBlocked, modifier = Modifier.fillMaxWidth()) { Text(tr("Export JSON","JSONをエクスポート")) }; OutlinedButton(onClick = { settings = false; importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Import JSON","JSONをインポート")) }; OutlinedButton(onClick={settings=false;sheetLauncher.launch(arrayOf("text/csv","text/plain","application/vnd.ms-excel","application/octet-stream","*/*"))},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text(tr("Import Google Sheets CSV","Google SheetsのCSVをインポート"))}; Text(tr("CSV import adds new IDs without overwriting local tasks or changing the sheet.","CSVは新しいIDのみ追加し、既存タスクや元のシートを変更しません。"),color=muted) } }, confirmButton = { TextButton(onClick = { settings = false }) { Text(tr("Close","閉じる")) } })
    sheetCandidate?.let { result ->
        val ids=state.tasks.map { it.id }.toSet()
        val fresh=result.tasks.filter { it.id !in ids }
        AlertDialog(onDismissRequest={sheetCandidate=null},title={Text(tr("Import Secretary","Secretaryをインポート"))},text={LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){ item { Text(tr("New","新規")+": ${fresh.size}. "+tr("Existing","既存")+": ${result.tasks.size-fresh.size}. "+tr("Errors","エラー")+": ${result.rejected.size}.") }; item { Text(tr("The original sheet is unchanged. Unknown durations count as zero; extra fields are retained in backups.","元のシートは変更されません。不明な時間は0分として扱い、追加項目はバックアップに保存されます。")) }; items(result.rejected.take(30)){line -> Text(tr("Invalid row","無効な行")+" "+(Regex("\\d+").find(line)?.value ?: "?"),color=secretaryColorScheme.error)} }},confirmButton={TextButton(enabled=fresh.isNotEmpty(),onClick={commit(state.copy(tasks=state.tasks+fresh));sheetCandidate=null}){Text(tr("Add","追加"))}},dismissButton={TextButton(onClick={sheetCandidate=null}){Text(tr("Close","閉じる"))}})
    }
    importCandidate?.let { candidate -> AlertDialog(onDismissRequest = { importCandidate = null }, title = { Text(tr("Restore backup?","バックアップを復元しますか？")) }, text = { Text(tr("Current data will be replaced.","現在のデータが置き換えられます。")+" "+tr("Tasks","タスク")+": ${candidate.tasks.size} · "+tr("Goals","目標")+": ${candidate.goals.size} · "+tr("Check-ins","振り返り")+": ${candidate.checkins.size}") }, confirmButton = { TextButton(onClick = { commit(candidate,true); importCandidate = null }) { Text(tr("Replace","置き換える")) } }, dismissButton = { TextButton(onClick = { importCandidate = null }) { Text(tr("Cancel","キャンセル")) } }) }
    error?.let { e -> AlertDialog(onDismissRequest = { error = null }, title = { Text(tr("Error","エラー")) }, text = { Text(e) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }) }
}

@Composable private fun Heading(title: String, subtitle: String) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(subtitle,color=muted) } }
@Composable private fun Section(content: @Composable ColumnScope.() -> Unit) { Surface(color = panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } }
@Composable private fun Metric(label: String, value: String, modifier: Modifier) { Surface(modifier, shape = RoundedCornerShape(14.dp), color = panel) { Column(Modifier.padding(12.dp)) { Text(label,color=muted,style=MaterialTheme.typography.labelSmall); Text(value,color=lavender,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) } } }
@Composable private fun TaskCard(t: Task, day: LocalDate, toggle: () -> Unit, edit: () -> Unit, move: () -> Unit, remove: () -> Unit) {
    Surface(color=panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Box(Modifier.width(4.dp).height(70.dp).background(t.area.tint(),RoundedCornerShape(2.dp))); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f).clickable(onClick=edit)) { Text("${t.time?.toString() ?: tr("No time","時刻なし")} · ${if(t.minutes==0) tr("No estimate","見積もりなし") else minutesLabel(t.minutes)} · ${t.area.display()}",color=muted,style=MaterialTheme.typography.labelSmall); Text(t.displayTitle(),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium); if(t.repeat != Repeat.NONE) Text(t.repeat.label() + if(t.interval>1) " · "+tr("Interval","間隔")+" ${t.interval}" else "",color=muted,style=MaterialTheme.typography.labelSmall); if(t.source["Дедлайн"].orEmpty().isNotBlank()) Text(tr("Deadline","期限")+": "+t.source["Дедлайн"].orEmpty(),color=muted,style=MaterialTheme.typography.labelSmall) }; Checkbox(checked=t.isDone(day),onCheckedChange={toggle()}); var expanded by remember { mutableStateOf(false) }; Box { TextButton(onClick={expanded=true},contentPadding=PaddingValues(0.dp),modifier=Modifier.width(32.dp)) { Text("⋮",style=MaterialTheme.typography.titleLarge) }; DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { DropdownMenuItem(text={Text(if(t.repeat != Repeat.NONE) tr("Edit series","シリーズを編集") else tr("Edit","編集"))},onClick={expanded=false;edit()}); DropdownMenuItem(text={Text(tr("Reschedule","日付を変更"))},enabled=!t.isDone(day),onClick={expanded=false;move()}); DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={expanded=false;remove()}) } } } }
}
@Composable private fun MonthCalendar(month: YearMonth, day: LocalDate, tasks: List<Task>, prev: () -> Unit, next: () -> Unit, select: (LocalDate) -> Unit) { Section { Row(verticalAlignment=Alignment.CenterVertically) { TextButton(onClick=prev){Text("‹")}; Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag(appLanguage))),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium); TextButton(onClick=next){Text("›")} }; Row { listOf(tr("Mon","月"),tr("Tue","火"),tr("Wed","水"),tr("Thu","木"),tr("Fri","金"),tr("Sat","土"),tr("Sun","日")).forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=muted,style=MaterialTheme.typography.labelSmall)} } }; val offset=month.atDay(1).dayOfWeek.value-1; val cells=((offset+month.lengthOfMonth()+6)/7)*7; (0 until cells step 7).forEach { row -> Row { (row until row+7).forEach { i -> val n=i-offset+1; Box(Modifier.weight(1f).height(44.dp),contentAlignment=Alignment.Center) { if(n in 1..month.lengthOfMonth()) { val d=month.atDay(n); Column(Modifier.fillMaxSize().background(if(d==day) lavender.copy(alpha=.22f) else Color.Transparent,RoundedCornerShape(9.dp)).clickable{select(d)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) { Text("$n",color=if(d==day) lavender else secretaryColorScheme.onSurface); if(tasks.any{it.occurs(d) && !it.isDone(d)}) Box(Modifier.size(4.dp).background(lavender,RoundedCornerShape(2.dp))) } } } } } } } }

@Composable private fun Field(value: String, change: (String)->Unit, label: String, numeric: Boolean=false) { OutlinedTextField(value=value,onValueChange=change,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text)) }
@Composable private fun <T> Choice(label: String, options: List<T>, current: T, show: (T)->String, change: (T)->Unit) { var open by remember { mutableStateOf(false) }; Box { OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) { Text("$label: ${show(current)}") }; DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { value -> DropdownMenuItem(text={Text(show(value))},onClick={change(value);open=false}) } } } }
@Composable private fun TaskEditor(task: Task?, day: LocalDate, dismiss: ()->Unit, save: (Task)->Unit) {
    var title by remember { mutableStateOf(task?.title ?: "") }; var english by remember { mutableStateOf(task?.english ?: "") }; var date by remember { mutableStateOf(if(task?.unscheduled==true) "" else (task?.date ?: day).toString()) }; var time by remember { mutableStateOf(task?.time?.toString() ?: "") }; var mins by remember { mutableStateOf((task?.minutes ?: 30).toString()) }; var area by remember { mutableStateOf(task?.area ?: Area.OTHER) }; var repeat by remember { mutableStateOf(task?.repeat ?: Repeat.NONE) }; var priority by remember { mutableStateOf(task?.priority ?: 2) }; var err by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=dismiss,title={Text(if(task==null) tr("New task","新しいタスク") else if(task.repeat!=Repeat.NONE) tr("Edit recurring series","繰り返しを編集") else tr("Edit task","タスクを編集"))},text={ LazyColumn(Modifier.heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { item { Field(title,{title=it},tr("Task title","タスク名")) }; item { Field(english,{english=it},tr("English translation (optional)","英語訳（任意）")) }; item { Field(date,{date=it},tr("Date YYYY-MM-DD (optional)","日付 YYYY-MM-DD（任意）")) }; item { Field(time,{time=it},tr("Time HH:MM (optional)","時刻 HH:MM（任意）")) }; item { Field(mins,{mins=it},tr("Duration (minutes)","所要時間（分）"),true) }; item { Choice(tr("Category","カテゴリ"),Area.entries.toList(),area,{it.display()},{area=it}) }; item { Choice(tr("Repeat","繰り返し"),Repeat.entries.toList(),repeat,{it.label()},{repeat=it}) }; item { Choice(tr("Priority","優先度"),listOf(1,2,3),priority,{listOf(tr("Low","低"),tr("Medium","中"),tr("High","高"))[it-1]},{priority=it}) }; if(task!=null && task.completed.isNotEmpty()) item { Text(tr("Changing duration or category also changes past statistics for this series.","時間やカテゴリを変更すると、このシリーズの過去の統計も変わります。"),color=muted) }; if(err.isNotBlank()) item { Text(err,color=secretaryColorScheme.error) } } },confirmButton={TextButton(onClick={runCatching { require(title.isNotBlank()) { tr("Enter a title","名前を入力してください") }; val undated=date.isBlank(); val d=if(undated)LocalDate.of(1970,1,1) else LocalDate.parse(date.trim()); require(!undated || repeat==Repeat.NONE) { tr("Repeating tasks need a date","繰り返しには日付が必要です") }; val t=time.trim().takeIf{it.isNotBlank()}?.let(LocalTime::parse); val m=mins.toInt(); require(m in 0..1440) { tr("Duration must be 0–1440 minutes","所要時間は0〜1440分です") }; require(task == null || task.completed.isEmpty() || (d == task.date && repeat == task.repeat)) { tr("Create a new series to change recurrence or start date after completion.","完了履歴のあるシリーズの日付や繰り返しを変更するには新しいシリーズを作成してください。") }; (task ?: Task(title=title,date=d)).copy(title=title.trim(),english=english.trim(),date=d,time=t,minutes=m,area=area,repeat=repeat,priority=priority,unscheduled=undated,interval=if(task!=null && task.repeat==repeat)task.interval else 1,weekdays=if(task!=null && task.repeat==repeat)task.weekdays else emptySet(),until=if(task!=null && task.repeat==repeat)task.until else null,maxOccurrences=if(task!=null && task.repeat==repeat)task.maxOccurrences else null,monthDay=if(task!=null && task.repeat==repeat)task.monthDay else null,monthWeek=if(task!=null && task.repeat==repeat)task.monthWeek else null,monthWeekday=if(task!=null && task.repeat==repeat)task.monthWeekday else null) }.onSuccess(save).onFailure { err=tr("Check the entered values","入力内容を確認してください") } }){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}})
}
@Composable private fun MoveDialog(day: LocalDate, dismiss: ()->Unit, save: (LocalDate)->Unit) { var target by remember { mutableStateOf(day.plusDays(1).toString()) }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text(tr("Reschedule task","タスクの日付を変更"))},text={Column { Text(tr("Only the selected occurrence is moved.","選択した回のみ変更します。")); Field(target,{target=it},tr("Date YYYY-MM-DD","日付 YYYY-MM-DD")); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching{LocalDate.parse(target.trim())}.onSuccess(save).onFailure{err=tr("Invalid date","無効な日付")}}){Text(tr("Reschedule","日付を変更"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}}) }
@Composable private fun GoalEditor(goal: Goal?, dismiss: ()->Unit, save: (Goal)->Unit) { var title by remember { mutableStateOf(goal?.title ?: "") }; var target by remember { mutableStateOf((goal?.target ?: 600).toString()) }; var area by remember { mutableStateOf(goal?.area ?: Area.JAPANESE) }; var start by remember { mutableStateOf((goal?.start ?: LocalDate.now()).toString()) }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text(tr("Goal","目標"))},text={Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Field(title,{title=it},tr("Title","名前")); Field(target,{target=it},tr("Target time (minutes)","目標時間（分）"),true); Field(start,{start=it},tr("Start date YYYY-MM-DD","開始日 YYYY-MM-DD")); Choice(tr("Category","カテゴリ"),Area.entries.toList(),area,{it.display()},{area=it}); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching { require(title.isNotBlank()); val m=target.toInt(); require(m>0); val d=LocalDate.parse(start); (goal ?: Goal(title=title,target=m,area=area)).copy(title=title.trim(),target=m,area=area,start=d) }.onSuccess(save).onFailure{err=tr("Check the title, date and target time","名前、日付、目標時間を確認してください")}}){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}}) }
@Composable private fun CheckEditor(day: LocalDate, check: Checkin?, dismiss: ()->Unit, save: (Checkin)->Unit) { var energy by remember { mutableStateOf((check?.energy ?: 5).toFloat()) }; var motivation by remember { mutableStateOf((check?.motivation ?: 5).toFloat()) }; var sleep by remember { mutableStateOf(check?.sleep?.toString() ?: "") }; var notes by remember { mutableStateOf(check?.notes ?: "") }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text(tr("Daily check-in","今日の振り返り")+" · $day")},text={Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(tr("Energy","活力")+": ${energy.toInt()}/10"); Slider(value=energy,onValueChange={energy=it},valueRange=1f..10f,steps=8); Text(tr("Motivation","意欲")+": ${motivation.toInt()}/10"); Slider(value=motivation,onValueChange={motivation=it},valueRange=1f..10f,steps=8); Field(sleep,{sleep=it},tr("Sleep (hours, e.g. 7.5)","睡眠時間（例：7.5）")); OutlinedTextField(value=notes,onValueChange={notes=it},label={Text(tr("What went well? What got in the way?","うまくいったこと、妨げになったことは？"))},modifier=Modifier.fillMaxWidth(),minLines=2); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching{val h=sleep.replace(',','.').toDouble(); require(h in 0.0..24.0); Checkin(day,energy.toInt(),motivation.toInt(),h,notes.trim())}.onSuccess(save).onFailure{err=tr("Enter sleep hours from 0 to 24","睡眠時間は0〜24時間で入力してください")}}){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}}) }
