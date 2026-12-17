package com.secretary.planner

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.LocalDate
import java.time.LocalTime
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun TaskEditor(task:Task?,day:LocalDate,seed:String,examples:List<Task>,options:List<TaskCategory>,dismiss:()->Unit,save:(Task)->Unit){
    var reminder by rememberSaveable{mutableStateOf(task?.reminder?:false)}
    var title by rememberSaveable{mutableStateOf(task?.title ?: seed)}
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("secretary-settings",android.content.Context.MODE_PRIVATE) }
    val presets = durationChoices(prefs.getString("times",DEFAULT_TIMES).orEmpty()).orEmpty()
    val initial=options.firstOrNull { it.key==task?.categoryKey() }
        ?: options.firstOrNull { !it.hidden && it.key==Area.OTHER.name }
        ?: options.firstOrNull { !it.hidden && it.area!=Area.REST } ?: TaskCategory(Area.OTHER.name)
    val defaults = task?.details ?: TaskDetails(category=initial.custom)
    var extra by rememberSaveable(stateSaver=extraSaver){mutableStateOf(defaults.extra)}
    val useChat = prefs.getBoolean("taskAi",false)
    val originalText = if (defaults.offlineDescription) "" else defaults.description
    val originalDifficulty = if (defaults.offlineDifficulty) 0 else defaults.difficulty
    val originalMinutes = task?.minutes?.takeIf { task.reminder==false && !defaults.offlineMinutes }?.toString().orEmpty()
    var habit by rememberSaveable { mutableStateOf(task?.details?.habit==true) }
    var category by rememberSaveable { mutableStateOf(defaults.category) }
    var description by rememberSaveable { mutableStateOf(originalText) }
    var difficulty by rememberSaveable { mutableIntStateOf(originalDifficulty) }
    var exclude by rememberSaveable { mutableStateOf(defaults.exclude) }
    var editedDescription by rememberSaveable { mutableStateOf(false) }
    val fallback = remember(title,reminder,habit,examples,appLanguage) {
        if(reminder) offlineAdvice(title,true,false) else personalAdvice(title,habit,examples)
    }
    var online by remember(title,habit,reminder) { mutableStateOf<TaskAdvice?>(null) }
    var loading by remember { mutableStateOf(false) }
    val advice = online ?: fallback
    var date by rememberSaveable{mutableStateOf(if(task?.unscheduled==true)null else task?.date?:day)}
    var time by rememberSaveable{mutableStateOf(task?.time)}
    var mins by rememberSaveable{mutableStateOf(originalMinutes)}
    var area by rememberSaveable{mutableStateOf(task?.area?:initial.area)}
    var repeat by rememberSaveable{mutableStateOf(task?.repeat?:Repeat.NONE)}
    var priority by rememberSaveable{mutableIntStateOf(task?.priority?:2)}
    var interval by rememberSaveable{mutableStateOf((task?.interval?:1).toString())}
    var weekdays by rememberSaveable{mutableStateOf(task?.weekdays?:emptySet())}
    var picker by remember{mutableStateOf("")}
    LaunchedEffect(title,habit,reminder,appLanguage) {
        loading=false
        if (title.isBlank() || !useChat) return@LaunchedEffect
        if (description.isNotBlank() && (reminder || (mins.isNotBlank() && difficulty>0))) return@LaunchedEffect
        kotlinx.coroutines.delay(if(task?.title==title) 100L else 1200L)
        loading=true
        val type=if(habit) "habit" else if(reminder) "reminder" else "task"
        online=taskAdvice(context,title,type,appLanguage)
        loading=false
    }
    val proposedText=if (title.isBlank() || editedDescription || description.isNotEmpty()) description else advice.description
    val history=task?.completed?.isNotEmpty()==true
    val locale=Locale.forLanguageTag(appLanguage)
    val today=LocalDate.now()
    val duration=if(reminder)0 else if(mins.isBlank()) advice.minutes else mins.toIntOrNull()
    val every=interval.toIntOrNull()
    val valid=title.isNotBlank()&&duration!=null&&duration in 0..1440&&(repeat==Repeat.NONE||(date!=null&&every!=null&&every in 1..10000))
    val due=runCatching{LocalDate.parse(extra.deadline)}.getOrNull()?:task?.source?.get("Дедлайн")?.let{
        DailyPlanner.deadline(task.withExtra(extra))
    }
    val prep=due?.minusDays(1)?.takeIf{it>=today && !history && !reminder && repeat==Repeat.NONE}
    val homework=isHomework(title,task?.listName())
    var prepare by rememberSaveable(due,homework){mutableStateOf(homework &&
        (task==null || defaults.extra.deadline!=extra.deadline) &&
        (task==null && date==day || date==null || date==due))}
    val plannedDate=if(prepare && prep!=null)prep else date
    fun submit(){
        val anchor=plannedDate?:LocalDate.of(1970,1,1)
        val preserve=task!=null&&task.repeat==repeat
        save((task?:Task(title=title,date=anchor)).copy(
            details=TaskDetails(
                habit,proposedText.trim(),if(reminder) 0 else difficulty.takeIf{it>0} ?: advice.difficulty,category,exclude,
                offlineDescription=online==null && description.isBlank() && !editedDescription,
                offlineMinutes=online==null && mins.isBlank() && !reminder,
                offlineDifficulty=online==null && difficulty==0 && !reminder,extra=extra
            ),
            title=title.trim(),date=anchor,time=time.takeIf { plannedDate != null },minutes=duration?:0,reminder=reminder,area=area,repeat=repeat,priority=priority,
            unscheduled=plannedDate==null,interval=if(history)task?.interval?:1 else if(repeat==Repeat.NONE)1 else every?:1,
            weekdays=if(history)task?.weekdays?:emptySet() else if(repeat==Repeat.WEEKLY)weekdays else emptySet(),
            skipped=when {
                repeat!=Repeat.NONE -> task?.skipped.orEmpty()
                task?.skippedOneOff()==true && task.unscheduled==(plannedDate==null) &&
                    (task.unscheduled || task.date==anchor) -> task.skipped
                else -> emptySet()
            },
            until=if(preserve)task?.until else null,maxOccurrences=if(preserve)task?.maxOccurrences else null,
            monthDay=if(preserve)task?.monthDay else null,monthWeek=if(preserve)task?.monthWeek else null,monthWeekday=if(preserve)task?.monthWeekday else null
        ))
    }
    val initialDate = if(task?.unscheduled==true) null else task?.date ?: day
    val dirty = extra!=defaults.extra || title != (task?.title ?: seed) || description != originalText ||
        habit != (task?.details?.habit==true) || category != defaults.category ||
        difficulty != originalDifficulty || exclude != defaults.exclude ||
        reminder != (task?.reminder ?: false) || plannedDate != initialDate || time != task?.time ||
        mins != originalMinutes || area != (task?.area ?: initial.area) ||
        repeat != (task?.repeat ?: Repeat.NONE) || priority != (task?.priority ?: 2) ||
        interval != (task?.interval ?: 1).toString() || weekdays != task?.weekdays.orEmpty()
    var discard by remember { mutableStateOf(false) }
    fun close() { if (dirty) discard=true else dismiss() }
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest={close()},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=true)){
        Surface(Modifier.fillMaxWidth().heightIn(max=(LocalConfiguration.current.screenHeightDp.dp-32.dp).coerceAtLeast(120.dp)).fillMaxHeight().safeDrawingPadding().imePadding(),color=MaterialTheme.colorScheme.background){
            Scaffold(modifier=Modifier.fillMaxSize().colorWash().secretaryArrival(),containerColor=androidx.compose.ui.graphics.Color.Transparent,contentColor=MaterialTheme.colorScheme.onSurface,contentWindowInsets=WindowInsets(0,0,0,0),
                topBar={TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent),windowInsets=WindowInsets(0,0,0,0),title={Text(if(task==null)tr("New item","新規項目") else tr("Edit item","項目を編集"),fontWeight=FontWeight.SemiBold)},
                    navigationIcon={MotionIconButton(onClick={close()}){Icon(Icons.Default.Close,tr("Close","閉じる"))}},
                    actions={MotionButton(enabled=valid,onClick={submit()},modifier=Modifier.padding(end=12.dp)){Text(tr("Save","保存"))}})}
            ){padding->
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(start=20.dp,end=20.dp,top=12.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                    LaunchedEffect(Unit) { if(task==null && title.isEmpty()) focus.requestFocus() }
                    TextField(value=title,onValueChange={title=it},placeholder={Text(tr("What needs to be done?","何をしますか？"))},label={Text(tr("Task name","タスク名"))},
                        modifier=Modifier.fillMaxWidth().floatingField().focusRequester(focus),shape=RoundedCornerShape(20.dp),textStyle=MaterialTheme.typography.titleLarge,
                        colors=TextFieldDefaults.colors(focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent),maxLines=3)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        MotionFilterChip(!reminder && !habit,{reminder=false;habit=false},label={Text(tr("Task","タスク"))})
                        MotionFilterChip(reminder,{reminder=true;habit=false},label={Text(tr("Reminder","リマインダー"))})
                        MotionFilterChip(habit,{
                            habit=true
                            reminder=false
                            if(date==null) date=today
                            if(!history){repeat=Repeat.DAILY;interval="1"}
                        },enabled=!history || habit || (repeat==Repeat.DAILY && interval=="1"),label={Text(tr("Habit","習慣"))})
                    }
                    TaskExtras(extra,task,examples,habit,proposedText){extra=it}
                    if(prep!=null)Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(prepare,{prepare=it})
                        Text(tr("Prepare the day before","前日に準備する")+" · "+prep)
                    }
                    if (habit && repeat==Repeat.DAILY && interval=="1") {
                        val streak=task?.streak(today) ?: Streak(0,0)
                        Text(tr("Daily streak","連続日数")+" · "+streak.current+"   "+tr("Best","最高")+" · "+streak.best,
                            style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(proposedText,{
                        description=it
                        editedDescription=true
                    },label={Text(tr("Description","説明"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=6,
                        supportingText={if (!editedDescription && originalText.isBlank() && title.isNotBlank()) {
                            Text(when {
                                loading -> tr("Getting suggestions…","提案を取得中…")
                                online!=null -> tr("ChatGPT suggestion","ChatGPTの提案")
                                else -> tr("Offline suggestion","オフラインの提案")
                            })
                        }})
                    EditorGroup(tr("Schedule","スケジュール"),Icons.Default.DateRange){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            MotionFilterChip(selected=plannedDate==today,onClick={prepare=false;date=today},enabled=!history,label={Text(tr("Today","今日"))})
                            MotionFilterChip(selected=plannedDate==today.plusDays(1),onClick={prepare=false;date=today.plusDays(1)},enabled=!history,label={Text(tr("Tomorrow","明日"))})
                            MotionFilterChip(selected=plannedDate==null,onClick={prepare=false;date=null;time=null;repeat=Repeat.NONE},enabled=!history&&!habit,label={Text(tr("No date","日付なし"))})
                        }
                        EditorRow(Icons.Default.CalendarMonth,tr("Date","日付"),plannedDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))?:tr("Not scheduled","未設定"),enabled=!history){picker="date"}
                        EditorRow(Icons.Default.AccessTime,tr("Time","時刻"),time?.format(DateTimeFormatter.ofPattern("HH:mm"))?:tr("Any time","指定なし"),enabled=plannedDate!=null){picker="time"}
                        if(time!=null)MotionTextButton(onClick={time=null}){Text(tr("Clear time","時刻をクリア"))}
                    }
                    if(!reminder) EditorGroup(tr("Duration","所要時間"),Icons.Default.Timer){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            presets.forEach{m->MotionFilterChip(selected=duration==m,onClick={mins=m.toString()},label={Text(minutesLabel(m))})}
                        }
                        OutlinedTextField(mins,{mins=it.filter(Char::isDigit).take(4)},placeholder={Text(minutesLabel(advice.minutes))},label={Text(if(mins.isBlank())tr("Estimated minutes","推定時間（分）")else tr("Custom minutes","分数を指定"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=duration==null||duration !in 0..1440,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp))
                    }
                    if (!reminder) {
                        Text(tr("Difficulty","難易度"),style=MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf(tr("Easy","簡単"),tr("Moderate","普通"),tr("Hard","難しい")).forEachIndexed { i,label ->
                                MotionFilterChip((difficulty.takeIf{it>0} ?: advice.difficulty)==i+1,
                                    {difficulty=if(difficulty==i+1) 0 else i+1},
                                    label={Text(label + if(difficulty==0 && advice.difficulty==i+1) " · "+tr("Auto","自動") else "")})
                            }
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(tr("Exclude from suggestions","提案から除外"),Modifier.weight(1f))
                            TouchSwitch(exclude,{exclude=it})
                        }
                    }
                    EditorGroup(tr("Category","カテゴリ"),Icons.Default.Label){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            options.filter{!it.hidden || it.key==task?.categoryKey()}.forEach{item->
                                MotionFilterChip(categoryKey(area,category)==item.key,{area=item.area;category=item.custom},label={Text(item.label())})
                            }
                        }
                    }
                    EditorGroup(tr("Priority","優先度"),Icons.Default.Flag){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            listOf(tr("Low","低"),tr("Medium","中"),tr("High","高")).forEachIndexed{i,label->MotionFilterChip(selected=priority==i+1,onClick={priority=i+1},label={Text(label)},modifier=Modifier.weight(1f))}
                        }
                    }
                    EditorGroup(tr("Repeat","繰り返し"),Icons.Default.Repeat){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Repeat.entries.filter{!habit||it!=Repeat.NONE}.forEach{r->MotionFilterChip(selected=repeat==r,enabled=!history,onClick={repeat=r;if(r!=Repeat.NONE&&date==null)date=today},label={Text(r.label())})}
                        }
                        if(repeat!=Repeat.NONE){
                            OutlinedTextField(interval,{interval=it.filter(Char::isDigit).take(5)},enabled=!history,label={Text(tr("Repeat interval","繰り返し間隔"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=every==null||every !in 1..10000,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp))
                            if(repeat==Repeat.WEEKLY){
                                Text(tr("Days of week","曜日"),style=MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    listOf(tr("Mon","月"),tr("Tue","火"),tr("Wed","水"),tr("Thu","木"),tr("Fri","金"),tr("Sat","土"),tr("Sun","日")).forEachIndexed{i,label->
                                        val selected=i+1 in weekdays.ifEmpty{setOf(date?.dayOfWeek?.value?:1)}
                                        MotionFilterChip(selected=selected,enabled=!history,onClick={val current=weekdays.ifEmpty{setOf(date?.dayOfWeek?.value?:1)};val next=if(selected)current-(i+1)else current+(i+1);if(next.isNotEmpty())weekdays=next},label={Text(label)})
                                    }
                                }
                            }
                            if(task?.until!=null||task?.maxOccurrences!=null||task?.monthDay!=null||task?.monthWeek!=null)Text(tr("Existing advanced recurrence settings are retained if the repeat type is unchanged.","繰り返しの種類が同じ場合、詳細設定は保持されます。"),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    if(history)Text(tr("Date and recurrence are locked to protect completion history. Changing duration or category also changes past planned statistics.","完了履歴を保護するため、日付と繰り返しは固定されています。時間やカテゴリの変更は過去の統計にも反映されます。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (discard) AlertDialog(
            onDismissRequest={discard=false},
            title={Text(tr("Discard changes?","変更を破棄しますか？"))},
            confirmButton={MotionTextButton(onClick=dismiss){Text(tr("Discard","破棄"),color=MaterialTheme.colorScheme.error)}},
            dismissButton={MotionTextButton(onClick={discard=false}){Text(tr("Keep editing","編集を続ける"))}}
        )
        val context=LocalContext.current
        val config=remember(appLanguage,context){Configuration(context.resources.configuration).apply{setLocale(locale)}}
        val localized=remember(config,context){context.createConfigurationContext(config)}
        CompositionLocalProvider(LocalContext provides localized,LocalConfiguration provides config){
            if(picker=="date"){
                ScheduleDatePicker(plannedDate?:today,{picker=""}) { prepare=false;date=it;picker="" }
            }
            if(picker=="time"){
                val timeState=rememberTimePickerState(initialHour=time?.hour?:9,initialMinute=time?.minute?:0,is24Hour=true)
                AlertDialog(onDismissRequest={picker=""},title={Text(tr("Select time","時刻を選択"))},text={Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){TimePicker(state=timeState)}},confirmButton={MotionTextButton(onClick={time=LocalTime.of(timeState.hour,timeState.minute);picker=""}){Text(tr("Select","選択"))}},dismissButton={MotionTextButton(onClick={picker=""}){Text(tr("Cancel","キャンセル"))}})
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ScheduleDatePicker(initial: LocalDate, dismiss: () -> Unit, select: (LocalDate) -> Unit) {
    val dateState=rememberDatePickerState(initialSelectedDateMillis=initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(onDismissRequest=dismiss,confirmButton={
        MotionTextButton(enabled=dateState.selectedDateMillis!=null,onClick={
            dateState.selectedDateMillis?.let { select(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
        }) { Text(tr("Select","選択")) }
    },dismissButton={MotionTextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}}) { DatePicker(state=dateState) }
}

@Composable private fun EditorGroup(title:String,icon:ImageVector,content:@Composable ColumnScope.()->Unit){
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(icon,null,tint=MaterialTheme.colorScheme.primary)
                Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            }
            content()
        }
    }
}
@Composable private fun EditorRow(icon:ImageVector,label:String,value:String,enabled:Boolean=true,click:()->Unit){
    Surface(onClick=click,enabled=enabled,shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(icon,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)){Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.bodyLarge)}
            Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
