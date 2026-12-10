package com.secretary.planner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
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

private val bg = Color(0xFF101219)
private val panel = Color(0xFF1D202B)
private val lavender = Color(0xFFB5A4FF)
private val muted = Color(0xFFA4A8B9)
private val secretaryColorScheme = darkColorScheme(primary = lavender, onPrimary = Color(0xFF24174E), background = bg, surface = panel, onBackground = Color(0xFFF0F0F8), onSurface = Color(0xFFF0F0F8), onSurfaceVariant = muted, secondary = Color(0xFF7BDAC4))
private fun Area.tint() = when(this) { Area.STUDY -> Color(0xFF82B4FF); Area.JAPANESE -> lavender; Area.PROJECT -> Color(0xFFFFC878); Area.JAPAN -> Color(0xFFFF9AB6); Area.REST -> Color(0xFF7BDAC4); Area.OTHER -> muted }
private fun dateLabel(day: LocalDate) = day.format(DateTimeFormatter.ofPattern("d MMMM · EEEE", Locale.forLanguageTag("ru")))
private fun Repeat.label() = when(this) { Repeat.NONE -> "Без повторения"; Repeat.DAILY -> "Каждый день"; Repeat.WEEKLY -> "Каждую неделю"; Repeat.MONTHLY -> "Каждый месяц"; Repeat.YEARLY -> "Каждый год" }

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(this)
        val loaded = runCatching { store.load() }
        setContent { MaterialTheme(colorScheme = secretaryColorScheme) { Secretary(store, loaded.getOrDefault(State()), loaded.exceptionOrNull()?.message) } }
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
    var error by remember { mutableStateOf(loadError?.let { "Ошибка чтения базы: $it. Восстанови резервную копию в настройках." }) }
    var readBlocked by remember { mutableStateOf(loadError != null) }
    var importCandidate by remember { mutableStateOf<State?>(null) }
    var sheetCandidate by remember { mutableStateOf<SheetImportResult?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun commit(next: State, recovery: Boolean = false) {
        if (readBlocked && !recovery) { error = "Запись заблокирована: сначала восстанови резервную копию."; return }
        runCatching { store.save(next) }.onSuccess { state = next; readBlocked = false }.onFailure { error = "Не удалось сохранить: ${it.message}" }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(Store.encode(state).toByteArray(Charsets.UTF_8)) } ?: throw IllegalStateException("Не удалось открыть файл") }.onFailure { error = it.message }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { Store.decode(it.readText()) } ?: throw IllegalStateException("Не удалось открыть файл") }.onSuccess { importCandidate = it }.onFailure { error = "Импорт невозможен: ${it.message}" }
    }
    val sheetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { SheetImport.decode(it.readText()) } ?: error("Не удалось открыть CSV") }.onSuccess { sheetCandidate = it }.onFailure { error = "Импорт CSV: ${it.message}" }
    }
    val nav = listOf("День", "Календарь", "Цели", "Статистика", "AI")
    val icons = listOf("◷", "▦", "◎", "▥", "✦")
    Scaffold(containerColor = bg, topBar = { TopAppBar(title = { Text("Secretary", fontWeight = FontWeight.Bold) }, actions = { TextButton(onClick = { settings = true }) { Text("Настройки") } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)) }, bottomBar = {
        NavigationBar(containerColor = panel) { nav.forEachIndexed { i, name -> NavigationBarItem(selected = tab == i, onClick = { tab = i; if(i == 0) day = LocalDate.now(); if(i == 1) month = YearMonth.from(day) }, icon = { Text(icons[i], style = MaterialTheme.typography.titleLarge) }, label = { Text(name, maxLines = 1) }) } }
    }, floatingActionButton = { if(tab in 0..2) FloatingActionButton(onClick = { if(tab == 2) { goalEdit = null; goalOpen = true } else { editor = null; editOpen = true } }, containerColor = lavender, contentColor = secretaryColorScheme.onPrimary) { Text("+", style = MaterialTheme.typography.headlineMedium) } }) { padding ->
        val onDay = tasksOn(state.tasks, day)
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 92.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when(tab) {
                0, 1 -> {
                    if(tab == 1) item { MonthCalendar(month, day, state.tasks, { month = month.minusMonths(1) }, { month = month.plusMonths(1) }, { day = it }) }
                    item { Row(verticalAlignment = Alignment.CenterVertically) { TextButton(onClick = { day = day.minusDays(1); month = YearMonth.from(day) }) { Text("‹") }; Column(Modifier.weight(1f)) { Text(if(day == LocalDate.now()) "今日の計画" else "予定", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(dateLabel(day), color = muted) }; TextButton(onClick = { day = day.plusDays(1); month = YearMonth.from(day) }) { Text("›") } } }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Задачи", "${onDay.count { it.isDone(day) }}/${onDay.size}", Modifier.weight(1f)); Metric("Работа", "${onDay.filter { it.area != Area.REST }.sumOf { it.minutes }} мин", Modifier.weight(1f)); Metric("Отдых", "${onDay.filter { it.area == Area.REST }.sumOf { it.minutes }} мин", Modifier.weight(1f)) } }
                    if(tab == 0) item { Section { Text("✦  Локальные рекомендации", color = lavender, fontWeight = FontWeight.SemiBold); suggestions(state,day).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }; TextButton(onClick = { checkOpen = true }) { Text("Самочувствие и итоги дня") } } }
                    item { Text("Расписание", style = MaterialTheme.typography.titleLarge) }
                    if(onDay.isEmpty()) item { Section { Text("Нет задач", fontWeight = FontWeight.SemiBold); Text("Нажми +, чтобы добавить задачу.", color = muted) } }
                    items(onDay, key = { it.id }) { task -> TaskCard(task, day, { commit(state.copy(tasks = state.tasks.map { if(it.id == task.id) it.toggle(day) else it })) }, { editor = task; editOpen = true }, { move = task }, { remove = task }) }
                    val overdue = state.tasks.filter { !it.unscheduled && it.repeat == Repeat.NONE && it.date < day && !it.isDone(it.date) && it.occurs(it.date) }
                    if(tab == 0 && overdue.isNotEmpty()) { item { Text("Просроченные · ${overdue.size}", color = Color(0xFFFFC878), style = MaterialTheme.typography.titleLarge) }; items(overdue, key = { "overdue-${it.id}" }) { task -> TaskCard(task, task.date, { commit(state.copy(tasks = state.tasks.map { if(it.id == task.id) it.toggle(task.date) else it })) }, { editor = task; editOpen = true }, { move = task }, { remove = task }) } }
                    if(tab == 0) {
                        val backlog=state.tasks.filter { it.unscheduled && !it.isDone(it.date) }
                        if(backlog.isNotEmpty()) {
                            item { Text("Без даты · ${backlog.size}", style=MaterialTheme.typography.titleLarge) }
                            items(backlog,key={"backlog-${it.id}"}) { task -> TaskCard(task,task.date,{commit(state.copy(tasks=state.tasks.map { if(it.id==task.id)it.toggle(task.date) else it }))},{editor=task;editOpen=true},{move=task},{remove=task}) }
                        }
                    }
                }
                2 -> {
                    item { Heading("Долгосрочные цели", "Прогресс по завершённым минутам задач с даты старта.") }
                    if(state.goals.isEmpty()) item { Section { Text("Создай первую цель через +.") } }
                    items(state.goals, key = { it.id }) { g -> val done = completedMinutes(state.tasks,g.start,LocalDate.now(),g.area); Section { Row(verticalAlignment = Alignment.CenterVertically) { Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); Text("${(done.toDouble()/g.target*100).toInt().coerceIn(0,100)}%", color = g.area.tint()) }; LinearProgressIndicator(progress = { (done.toFloat()/g.target).coerceIn(0f,1f) }, modifier = Modifier.fillMaxWidth(), color = g.area.tint()); Text("$done / ${g.target} мин · ${g.area.label}", color = muted); Row { TextButton(onClick = { goalEdit = g; goalOpen = true }) { Text("Изменить") }; TextButton(onClick = { removeGoal = g }) { Text("Удалить") } } } }
                }
                3 -> {
                    val end = LocalDate.now(); val start = end.minusDays(6)
                    val rest = completedMinutes(state.tasks,start,end,Area.REST)
                    val total = completedMinutes(state.tasks,start,end)
                    item { Heading("Статистика", "Последние 7 дней · время по плану завершённых задач, не фактический таймер.") }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Metric("Продуктивность", "${total-rest} мин", Modifier.weight(1f)); Metric("Отдых", "$rest мин", Modifier.weight(1f)) } }
                    item { Section { Text("Активность по дням", style = MaterialTheme.typography.titleMedium); val values = (0L..6L).map { val d = start.plusDays(it); completedMinutes(state.tasks,d,d) }; val max = maxOf(1,values.maxOrNull() ?: 1); values.forEachIndexed { i, value -> Row(verticalAlignment = Alignment.CenterVertically) { Text(start.plusDays(i.toLong()).format(DateTimeFormatter.ofPattern("dd.MM")), Modifier.width(52.dp), color = muted); LinearProgressIndicator(progress = { value.toFloat()/max }, modifier = Modifier.weight(1f)); Text("$value", Modifier.width(48.dp).padding(start=8.dp)) } } } }
                    item { Section { Text("Распределение по сферам", style = MaterialTheme.typography.titleMedium); Area.entries.forEach { area -> val mins = completedMinutes(state.tasks,start,end,area); Row(verticalAlignment = Alignment.CenterVertically) { Text(area.label, Modifier.weight(1f)); Text("$mins мин", color = area.tint()) }; LinearProgressIndicator(progress = { if(total == 0) 0f else mins.toFloat()/total }, modifier = Modifier.fillMaxWidth(), color = area.tint()) } } }
                    item { Section { Text("Дневник состояния", style = MaterialTheme.typography.titleMedium); TextButton(onClick = { day = LocalDate.now(); checkOpen = true }) { Text("Заполнить сегодня") }; state.checkins.sortedByDescending { it.date }.take(7).forEach { c -> Text("${c.date} · энергия ${c.energy}/10 · сон ${c.sleep} ч · мотивация ${c.motivation}/10", style = MaterialTheme.typography.bodySmall); if(c.notes.isNotBlank()) Text(c.notes,color=muted) } } }
                }
                else -> {
                    item { Heading("Secretary AI", "Режим офлайн · ChatGPT пока не подключён") }
                    item { Section { Text("✦  Анализ сегодняшнего плана", color = lavender, style = MaterialTheme.typography.titleMedium); suggestions(state,LocalDate.now()).forEach { Text(it) } } }
                    item { Section { Text("Интеграция ChatGPT", style = MaterialTheme.typography.titleMedium); Text("В этой версии работает только локальный алгоритм. Авторизация, MCP и синхронизация с действующим Secretary будут отдельными модулями.", color = muted); Text("Данные не отправляются внешним сервисам.", color = secretaryColorScheme.secondary) } }
                }
            }
        }
    }
    if(editOpen) TaskEditor(editor, day, { editOpen = false }, { t -> commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + t)); editOpen = false })
    if(checkOpen) CheckEditor(day,state.checkins.find { it.date == day }, { checkOpen = false }, { c -> commit(state.copy(checkins = state.checkins.filterNot { it.date == c.date } + c)); checkOpen = false })
    if(goalOpen) GoalEditor(goalEdit,{ goalOpen = false }, { g -> commit(state.copy(goals = state.goals.filterNot { it.id == g.id } + g)); goalOpen = false })
    removeGoal?.let { g -> AlertDialog(onDismissRequest = { removeGoal = null }, title = { Text("Удалить цель?") }, text = { Text(g.title) }, confirmButton = { TextButton(onClick = { commit(state.copy(goals = state.goals.filterNot { it.id == g.id })); removeGoal = null }) { Text("Удалить") } }, dismissButton = { TextButton(onClick = { removeGoal = null }) { Text("Отмена") } }) }
    move?.let { t -> val occurrence = if(t.occurs(day)) day else t.date; MoveDialog(occurrence, { move = null }, { target -> commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id } + reschedule(t,occurrence,target))); move = null }) }
    remove?.let { t -> AlertDialog(onDismissRequest = { remove = null }, title = { Text("Удалить задачу?") }, text = { Text(if(t.repeat == Repeat.NONE) t.title else "${t.title}. Будет удалена вся серия вместе с историей.") }, confirmButton = { TextButton(onClick = { commit(state.copy(tasks = state.tasks.filterNot { it.id == t.id })); remove = null }) { Text("Удалить") } }, dismissButton = { TextButton(onClick = { remove = null }) { Text("Отмена") } }) }
    if(settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("Настройки · 0.2.0") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Локальное хранение. Экспортируй резервную копию перед удалением приложения."); OutlinedButton(onClick = { settings = false; export.launch("secretary-backup.json") }, enabled = !readBlocked, modifier = Modifier.fillMaxWidth()) { Text("Экспорт JSON") }; OutlinedButton(onClick = { settings = false; importLauncher.launch(arrayOf("application/json","text/plain","application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text("Импорт JSON") }; OutlinedButton(onClick={settings=false;sheetLauncher.launch(arrayOf("text/csv","text/plain","application/vnd.ms-excel","application/octet-stream","*/*"))},enabled=!readBlocked,modifier=Modifier.fillMaxWidth()){Text("Импорт Google Sheets CSV")}; Text("Импорт CSV добавляет новые ID, не перезаписывает локальные задачи. Таблица не изменяется.",color=muted) } }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Закрыть") } })
    sheetCandidate?.let { result ->
        val ids=state.tasks.map { it.id }.toSet()
        val fresh=result.tasks.filter { it.id !in ids }
        AlertDialog(onDismissRequest={sheetCandidate=null},title={Text("Импорт Secretary")},text={LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){ item { Text("Будет добавлено: ${fresh.size}. Уже есть: ${result.tasks.size-fresh.size}. Ошибки: ${result.rejected.size}.") }; item { Text("Исходная таблица не меняется. Неизвестная длительность учитывается как 0 минут; дополнительные поля сохранены в резервной копии.") }; items(result.rejected.take(30)){Text(it,color=secretaryColorScheme.error)} }},confirmButton={TextButton(enabled=fresh.isNotEmpty(),onClick={commit(state.copy(tasks=state.tasks+fresh));sheetCandidate=null}){Text("Добавить")}},dismissButton={TextButton(onClick={sheetCandidate=null}){Text("Закрыть")}})
    }
    importCandidate?.let { candidate -> AlertDialog(onDismissRequest = { importCandidate = null }, title = { Text("Восстановить резервную копию?") }, text = { Text("Текущие данные будут заменены. В файле: ${candidate.tasks.size} задач, ${candidate.goals.size} целей, ${candidate.checkins.size} записей.") }, confirmButton = { TextButton(onClick = { commit(candidate,true); importCandidate = null }) { Text("Заменить") } }, dismissButton = { TextButton(onClick = { importCandidate = null }) { Text("Отмена") } }) }
    error?.let { e -> AlertDialog(onDismissRequest = { error = null }, title = { Text("Ошибка") }, text = { Text(e) }, confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } }) }
}

@Composable private fun Heading(title: String, subtitle: String) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(subtitle,color=muted) } }
@Composable private fun Section(content: @Composable ColumnScope.() -> Unit) { Surface(color = panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } }
@Composable private fun Metric(label: String, value: String, modifier: Modifier) { Surface(modifier, shape = RoundedCornerShape(14.dp), color = panel) { Column(Modifier.padding(12.dp)) { Text(label,color=muted,style=MaterialTheme.typography.labelSmall); Text(value,color=lavender,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold) } } }
@Composable private fun TaskCard(t: Task, day: LocalDate, toggle: () -> Unit, edit: () -> Unit, move: () -> Unit, remove: () -> Unit) {
    Surface(color=panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) { Box(Modifier.width(4.dp).height(70.dp).background(t.area.tint(),RoundedCornerShape(2.dp))); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f).clickable(onClick=edit)) { Text("${t.time?.toString() ?: "Без времени"} · ${if(t.minutes==0) "Без оценки" else "${t.minutes} мин"} · ${t.area.label}",color=muted,style=MaterialTheme.typography.labelSmall); Text(t.title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Medium); if(t.english.isNotBlank()) Text(t.english,color=muted,style=MaterialTheme.typography.bodySmall); if(t.repeat != Repeat.NONE) Text(t.repeat.label() + if(t.interval>1) " · интервал ${t.interval}" else "",color=muted,style=MaterialTheme.typography.labelSmall); if(t.source["Дедлайн"].orEmpty().isNotBlank()) Text("Дедлайн: ${t.source["Дедлайн"]}",color=muted,style=MaterialTheme.typography.labelSmall) }; Checkbox(checked=t.isDone(day),onCheckedChange={toggle()}); var expanded by remember { mutableStateOf(false) }; Box { TextButton(onClick={expanded=true},contentPadding=PaddingValues(0.dp),modifier=Modifier.width(32.dp)) { Text("⋮",style=MaterialTheme.typography.titleLarge) }; DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) { DropdownMenuItem(text={Text("Изменить${if(t.repeat != Repeat.NONE) " серию" else ""}")},onClick={expanded=false;edit()}); DropdownMenuItem(text={Text("Перенести")},enabled=!t.isDone(day),onClick={expanded=false;move()}); DropdownMenuItem(text={Text("Удалить")},onClick={expanded=false;remove()}) } } } }
}
@Composable private fun MonthCalendar(month: YearMonth, day: LocalDate, tasks: List<Task>, prev: () -> Unit, next: () -> Unit, select: (LocalDate) -> Unit) { Section { Row(verticalAlignment=Alignment.CenterVertically) { TextButton(onClick=prev){Text("‹")}; Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("ru"))),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium); TextButton(onClick=next){Text("›")} }; Row { listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Text(it,color=muted,style=MaterialTheme.typography.labelSmall)} } }; val offset=month.atDay(1).dayOfWeek.value-1; val cells=((offset+month.lengthOfMonth()+6)/7)*7; (0 until cells step 7).forEach { row -> Row { (row until row+7).forEach { i -> val n=i-offset+1; Box(Modifier.weight(1f).height(44.dp),contentAlignment=Alignment.Center) { if(n in 1..month.lengthOfMonth()) { val d=month.atDay(n); Column(Modifier.fillMaxSize().background(if(d==day) lavender.copy(alpha=.22f) else Color.Transparent,RoundedCornerShape(9.dp)).clickable{select(d)},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) { Text("$n",color=if(d==day) lavender else secretaryColorScheme.onSurface); if(tasks.any{it.occurs(d) && !it.isDone(d)}) Box(Modifier.size(4.dp).background(lavender,RoundedCornerShape(2.dp))) } } } } } } } }

@Composable private fun Field(value: String, change: (String)->Unit, label: String, numeric: Boolean=false) { OutlinedTextField(value=value,onValueChange=change,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric) KeyboardType.Number else KeyboardType.Text)) }
@Composable private fun <T> Choice(label: String, options: List<T>, current: T, show: (T)->String, change: (T)->Unit) { var open by remember { mutableStateOf(false) }; Box { OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) { Text("$label: ${show(current)}") }; DropdownMenu(expanded=open,onDismissRequest={open=false}) { options.forEach { value -> DropdownMenuItem(text={Text(show(value))},onClick={change(value);open=false}) } } } }
@Composable private fun TaskEditor(task: Task?, day: LocalDate, dismiss: ()->Unit, save: (Task)->Unit) {
    var title by remember { mutableStateOf(task?.title ?: "") }; var english by remember { mutableStateOf(task?.english ?: "") }; var date by remember { mutableStateOf(if(task?.unscheduled==true) "" else (task?.date ?: day).toString()) }; var time by remember { mutableStateOf(task?.time?.toString() ?: "") }; var mins by remember { mutableStateOf((task?.minutes ?: 30).toString()) }; var area by remember { mutableStateOf(task?.area ?: Area.OTHER) }; var repeat by remember { mutableStateOf(task?.repeat ?: Repeat.NONE) }; var priority by remember { mutableStateOf(task?.priority ?: 2) }; var err by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=dismiss,title={Text(if(task==null) "Новая задача" else if(task.repeat!=Repeat.NONE) "Редактирование серии" else "Изменить задачу")},text={ LazyColumn(Modifier.heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) { item { Field(title,{title=it},"Название (日本語)") }; item { Field(english,{english=it},"English translation") }; item { Field(date,{date=it},"Дата YYYY-MM-DD (необязательно)") }; item { Field(time,{time=it},"Время HH:MM (необязательно)") }; item { Field(mins,{mins=it},"Длительность, мин",true) }; item { Choice("Сфера",Area.entries.toList(),area,{it.label},{area=it}) }; item { Choice("Повторение",Repeat.entries.toList(),repeat,{it.label()},{repeat=it}) }; item { Choice("Приоритет",listOf(1,2,3),priority,{listOf("Низкий","Средний","Высокий")[it-1]},{priority=it}) }; if(task!=null && task.completed.isNotEmpty()) item { Text("Изменение длительности или сферы изменит расчёт прошлой статистики для этой серии.",color=muted) }; if(err.isNotBlank()) item { Text(err,color=secretaryColorScheme.error) } } },confirmButton={TextButton(onClick={runCatching { require(title.isNotBlank()) { "Введи название" }; val undated=date.isBlank(); val d=if(undated)LocalDate.of(1970,1,1) else LocalDate.parse(date.trim()); require(!undated || repeat==Repeat.NONE) { "Повтор требует даты" }; val t=time.trim().takeIf{it.isNotBlank()}?.let(LocalTime::parse); val m=mins.toInt(); require(m in 0..1440) { "Длительность 0–1440 минут" }; require(task == null || task.completed.isEmpty() || (d == task.date && repeat == task.repeat)) { "Нельзя менять дату старта или повторение серии с историей. Создай новую серию." }; (task ?: Task(title=title,date=d)).copy(title=title.trim(),english=english.trim(),date=d,time=t,minutes=m,area=area,repeat=repeat,priority=priority,unscheduled=undated,interval=if(task!=null && task.repeat==repeat)task.interval else 1,weekdays=if(task!=null && task.repeat==repeat)task.weekdays else emptySet(),until=if(task!=null && task.repeat==repeat)task.until else null,maxOccurrences=if(task!=null && task.repeat==repeat)task.maxOccurrences else null,monthDay=if(task!=null && task.repeat==repeat)task.monthDay else null,monthWeek=if(task!=null && task.repeat==repeat)task.monthWeek else null,monthWeekday=if(task!=null && task.repeat==repeat)task.monthWeekday else null) }.onSuccess(save).onFailure { err=it.message ?: "Проверь данные" } }){Text("Сохранить")}},dismissButton={TextButton(onClick=dismiss){Text("Отмена")}})
}
@Composable private fun MoveDialog(day: LocalDate, dismiss: ()->Unit, save: (LocalDate)->Unit) { var target by remember { mutableStateOf(day.plusDays(1).toString()) }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text("Перенести задачу")},text={Column { Text("Переносится только выбранный экземпляр."); Field(target,{target=it},"Дата YYYY-MM-DD"); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching{LocalDate.parse(target.trim())}.onSuccess(save).onFailure{err="Неверная дата"}}){Text("Перенести")}},dismissButton={TextButton(onClick=dismiss){Text("Отмена")}}) }
@Composable private fun GoalEditor(goal: Goal?, dismiss: ()->Unit, save: (Goal)->Unit) { var title by remember { mutableStateOf(goal?.title ?: "") }; var target by remember { mutableStateOf((goal?.target ?: 600).toString()) }; var area by remember { mutableStateOf(goal?.area ?: Area.JAPANESE) }; var start by remember { mutableStateOf((goal?.start ?: LocalDate.now()).toString()) }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text("Цель")},text={Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Field(title,{title=it},"Название"); Field(target,{target=it},"Целевое время, мин",true); Field(start,{start=it},"Дата начала YYYY-MM-DD"); Choice("Сфера",Area.entries.toList(),area,{it.label},{area=it}); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching { require(title.isNotBlank()); val m=target.toInt(); require(m>0); val d=LocalDate.parse(start); (goal ?: Goal(title=title,target=m,area=area)).copy(title=title.trim(),target=m,area=area,start=d) }.onSuccess(save).onFailure{err="Проверь название, дату и целевое время"}}){Text("Сохранить")}},dismissButton={TextButton(onClick=dismiss){Text("Отмена")}}) }
@Composable private fun CheckEditor(day: LocalDate, check: Checkin?, dismiss: ()->Unit, save: (Checkin)->Unit) { var energy by remember { mutableStateOf((check?.energy ?: 5).toFloat()) }; var motivation by remember { mutableStateOf((check?.motivation ?: 5).toFloat()) }; var sleep by remember { mutableStateOf(check?.sleep?.toString() ?: "") }; var notes by remember { mutableStateOf(check?.notes ?: "") }; var err by remember { mutableStateOf("") }; AlertDialog(onDismissRequest=dismiss,title={Text("Итоги дня · $day")},text={Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Энергия: ${energy.toInt()}/10"); Slider(value=energy,onValueChange={energy=it},valueRange=1f..10f,steps=8); Text("Мотивация: ${motivation.toInt()}/10"); Slider(value=motivation,onValueChange={motivation=it},valueRange=1f..10f,steps=8); Field(sleep,{sleep=it},"Сон, часы (например 7.5)"); OutlinedTextField(value=notes,onValueChange={notes=it},label={Text("Что получилось? Что помешало?")},modifier=Modifier.fillMaxWidth(),minLines=2); if(err.isNotBlank()) Text(err,color=secretaryColorScheme.error) }},confirmButton={TextButton(onClick={runCatching{val h=sleep.replace(',','.').toDouble(); require(h in 0.0..24.0); Checkin(day,energy.toInt(),motivation.toInt(),h,notes.trim())}.onSuccess(save).onFailure{err="Укажи количество часов сна от 0 до 24"}}){Text("Сохранить")}},dismissButton={TextButton(onClick=dismiss){Text("Отмена")}}) }
