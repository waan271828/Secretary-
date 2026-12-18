package com.secretary.planner
import android.content.Context
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import java.util.Locale
import kotlin.math.ceil

enum class Phase { FOCUS, SHORT, LONG }
internal fun Phase.canAutoAdvance(delayMillis: Long) = this != Phase.LONG && delayMillis in 0..60000
internal class FocusTimer(private val context:Context) {
 private val p=context.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
 private val settings=DeviceFeatures.prefs(context)
 var completedSession by mutableStateOf<String?>(null);private set
 fun reviewedDay():LocalDate? = p.getString("reviewDay",null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
 fun acknowledge(){completedSession=null;p.edit().remove("reviewTask").remove("reviewDay").apply()}
 private val activityLog=ActivityLog(context)
 var focus by mutableIntStateOf(25); private set
 var short by mutableIntStateOf(5); private set
 var long by mutableIntStateOf(15); private set
 var cycle by mutableIntStateOf(4); private set
 var phase by mutableStateOf(Phase.FOCUS); private set
 var remaining by mutableLongStateOf(0L); private set
 var end by mutableLongStateOf(0L); private set
 var count by mutableIntStateOf(0); private set
 var taskId by mutableStateOf(""); private set
 var revision by mutableIntStateOf(0); private set
 val duration:Long get()=when(phase){Phase.FOCUS->focus;Phase.SHORT->short;Phase.LONG->long}*60L
 val running:Boolean get()=end>0
 fun save(){p.edit().putInt("focus",focus).putInt("short",short).putInt("long",long).putInt("cycle",cycle).putString("phase",phase.name).putLong("remaining",remaining).putLong("end",end).putInt("count",count).putString("task",taskId).apply();DeviceFeatures.scheduleFocus(context,end);SecretaryWidgets.refreshTimer(context);runCatching{DeviceFeatures.session(context,this)}}
 init { readTimer() }

 // Old installations can contain inconsistent durations or an invalid cycle.
 // Normalize both paths before tick(), including a resume after a widget action.
 private fun readTimer() {
  completedSession=p.getString("reviewTask",null)
  focus=p.getInt("focus",25).takeIf { it in 1..180 } ?: 25
  short=p.getInt("short",5).takeIf { it in 1..60 } ?: 5
  long=p.getInt("long",15).takeIf { it in 1..120 } ?: 15
  cycle=p.getInt("cycle",4).takeIf { it in 1..12 } ?: 4
  phase=Phase.entries.firstOrNull { it.name==p.getString("phase",null) } ?: Phase.FOCUS
  remaining=p.getLong("remaining",duration).takeIf { it in 1..duration } ?: duration
  end=p.getLong("end",0).coerceAtLeast(0L)
  count=p.getInt("count",0).coerceAtLeast(0)
  taskId=p.getString("task","").orEmpty()
 }
 fun reload(){readTimer();revision++}
 fun startForTask(id:String,category:String=""):Boolean{tick();if(context.getSharedPreferences("secretary-open-focus",Context.MODE_PRIVATE).getString("task","").orEmpty().isNotBlank()||context.getSharedPreferences("secretary-day-focus",Context.MODE_PRIVATE).getBoolean("enabled:"+LocalDate.now(),false)||running||remaining!=duration)return false
  select(Phase.FOCUS);attach(id,category);startPause();return true}
 fun tick(){if(end>0){remaining=ceil((end-System.currentTimeMillis())/1000.0).toLong().coerceIn(0L,duration);if(remaining==0L)finish()}}
 private fun finish(){
  DeviceFeatures.focusFinished(context,end,phase.name)
  val completedAt=java.time.Instant.ofEpochMilli(end).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
  val deadline=end
  val finishedPhase=phase
  val wasFocus=phase==Phase.FOCUS
  val kind=if(phase==Phase.FOCUS)ActivityKind.POMODORO else ActivityKind.BREAK
  activityLog.add(ActivityEntry("timer:"+end+":"+phase.name,completedAt,kind,(duration/60).toInt(),if(phase==Phase.FOCUS)taskId else "",end))
  revision++
  if(phase==Phase.FOCUS){
   count++
   phase=if(count%cycle==0)Phase.LONG else Phase.SHORT
  }else phase=Phase.FOCUS
  val auto=finishedPhase.canAutoAdvance(System.currentTimeMillis()-deadline) && settings.getBoolean("autoBreak",false) && DeviceFeatures.allowed(context)
  end=if(auto)System.currentTimeMillis()+duration*1000 else 0
  if(wasFocus&&!auto){
   completedSession=taskId
   p.edit().putString("reviewTask",taskId).putString("reviewDay",completedAt.toString()).apply()
  }
  remaining=duration;save();SecretaryWidgets.refreshProgressAsync(context)
 }
 fun finishEarly(){
  val original=phase
  tick()
  if(phase!=original)return
  val minutes=((duration-remaining)/60).toInt()
  if(minutes>0){
   activityLog.add(ActivityEntry(java.util.UUID.randomUUID().toString(),LocalDate.now(),
      if(phase==Phase.FOCUS)ActivityKind.POMODORO else ActivityKind.BREAK,minutes,
      if(phase==Phase.FOCUS)taskId else "",System.currentTimeMillis()))
   revision++
   SecretaryWidgets.refreshProgressAsync(context)
  }
  skip()
 }
 fun startPause(){
  acknowledge()
  if(running) {
   val activeEnd=end
   tick()
   // A late tap belongs to the expired phase, never the newly started break.
   if(end!=activeEnd)return
   end=0
  } else end=System.currentTimeMillis()+remaining.coerceAtLeast(1)*1000
  save()
 }
 fun skip(){end=0;phase=if(phase==Phase.FOCUS)Phase.SHORT else Phase.FOCUS;remaining=duration;save()}
 fun reset(){end=0;remaining=duration;save()}
 fun select(value:Phase){if(!running){phase=value;remaining=duration;save()}}
 fun attach(id:String,category:String=""){if(!running&&remaining==duration){
  taskId=id
  if(!p.contains("defaultFocus"))p.edit().putInt("defaultFocus",focus).apply()
  focus=settings.getInt("preset:$category",0).takeIf { it in 1..180 }
      ?: p.getInt("defaultFocus",focus).takeIf { it in 1..180 } ?: focus
  remaining=duration;save()
 }}
 fun configure(f:Int,b:Int,l:Int,c:Int){if(!running){focus=f.coerceIn(1,180);p.edit().putInt("defaultFocus",focus).apply();short=b.coerceIn(1,60);long=l.coerceIn(1,120);cycle=c.coerceIn(1,12);remaining=duration;save()}}
 fun recordOpenFocus(day:LocalDate,id:String,minutes:Int,sessionId:String){if(minutes<=0)return;activityLog.add(ActivityEntry("open:"+sessionId,day,ActivityKind.OPEN_FOCUS,minutes,id,System.currentTimeMillis()));revision++;SecretaryWidgets.refreshProgressAsync(context)}
 fun records():List<ActivityEntry>{val observed=revision;return activityLog.entries()}
 fun recordManual(day:LocalDate,kind:ActivityKind,minutes:Int,area:Area){
  require(kind==ActivityKind.MANUAL_WORK||kind==ActivityKind.MANUAL_REST)
  activityLog.add(ActivityEntry(java.util.UUID.randomUUID().toString(),day,kind,minutes,"",System.currentTimeMillis(),area));revision++
 }
 fun removeManual(id:String){activityLog.removeManual(id);revision++}
 fun minutes(day:LocalDate):Int { val observed=revision;return p.getInt("minutes:"+day,0) }
 fun taskMinutes(day:LocalDate,id:String):Int { val observed=revision;return p.getInt("taskMinutes:"+day+":"+id,0) }
}
internal fun Phase.display()=when(this){Phase.FOCUS->tr("Focus","集中");Phase.SHORT->tr("Short break","短い休憩");Phase.LONG->tr("Long break","長い休憩")}
@Composable internal fun FocusSummary(timer:FocusTimer,onStats:()->Unit) {
    val c=MaterialTheme.colorScheme
    val day=LocalDate.now()
    val locale=Locale.forLanguageTag(appLanguage)
    val days=remember(day,timer.revision){
        (6 downTo 0).map{day.minusDays(it.toLong())}.map{it to timer.minutes(it)}
    }
    val peak=days.maxOf{it.second}.coerceAtLeast(1)
    var selected by rememberSaveable(day.toString()){mutableIntStateOf(6)}
    val (date,minutes)=days[selected]
    val formatter=java.time.format.DateTimeFormatter.ofPattern(
        if(appLanguage in listOf("ja","zh-Hans","zh-Hant")) "M月d日" else "d MMM",locale)
    Column(Modifier.fillMaxWidth().tonalSurface().padding(horizontal=12.dp,vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick=onStats)
            .padding(horizontal=6.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Last 7 days","過去7日間"),style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
                Text(minutesLabel(days.sumOf{it.second}),style=MaterialTheme.typography.titleLarge)
            }
            Text(date.format(formatter)+"  ·  "+minutesLabel(minutes),style=MaterialTheme.typography.labelMedium,
                color=c.primary)
            Icon(SecretaryIcons.ChevronRight,null,tint=c.onSurfaceVariant,modifier=Modifier.size(18.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            val feedback=rememberFeedback()
            days.forEachIndexed{i,(d,value)->
                val active=i==selected
                val height by animateDpAsState(4.dp+42.dp*(value.toFloat()/peak),travel(),label="Day total")
                val tint by animateColorAsState(if(active)c.primary else c.primary.copy(.24f),tone(),label="Day selection")
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .selectable(selected=active,role=androidx.compose.ui.semantics.Role.RadioButton){
                        if(!active){feedback.play(Cue.Select);selected=i}
                    }.semantics { contentDescription=d.format(formatter)+", "+minutesLabel(value) }
                    .padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.height(46.dp).fillMaxWidth(),contentAlignment=Alignment.BottomCenter){
                        Box(Modifier.width(13.dp).height(height).background(tint,CircleShape))
                    }
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW_STANDALONE,locale),
                        style=MaterialTheme.typography.labelMedium,color=if(active)c.primary else c.onSurfaceVariant)
                }
            }
        }
    }
}
@Composable internal fun FocusScreen(timer:FocusTimer,tasks:List<Task>,onStats:()->Unit){
 var taskMenu by rememberSaveable{mutableStateOf(false)}
 Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)){
  TimerDashboard(timer,tasks.find{it.id==timer.taskId}?.displayTitle(),{taskMenu=true},onStats)
  if(taskMenu)FocusTaskPicker(tasks,timer.taskId,{taskMenu=false},{id->
      timer.attach(id,tasks.find{it.id==id}?.categoryKey().orEmpty())
      taskMenu=false
  })
  FocusSummary(timer,onStats)
  if(timer.running) Text(tr("You can leave this screen while the timer runs.","画面を閉じてもタイマーは続きます。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

@Composable internal fun TimerSettingsButton(timer:FocusTimer,modifier:Modifier=Modifier){
 var settings by remember{mutableStateOf(false)}
 TonalAction(onClick={settings=true},enabled=!timer.running && timer.remaining==timer.duration,modifier=modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=8.dp,vertical=10.dp)){Text(tr("Timer settings","タイマー設定"))}
 if(settings){
  var f by remember{mutableStateOf(timer.focus.toString())};var b by remember{mutableStateOf(timer.short.toString())};var l by remember{mutableStateOf(timer.long.toString())};var c by remember{mutableStateOf(timer.cycle.toString())}
  val valid=(f.toIntOrNull()?:0) in 1..180 && (b.toIntOrNull()?:0) in 1..60 && (l.toIntOrNull()?:0) in 1..120 && (c.toIntOrNull()?:0) in 1..12
  SecretaryPanel(onDismissRequest={settings=false},title={Text(tr("Timer settings","タイマー設定"))},actionsAtTop=true,text={
   Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
    Text(tr("Pomodoro durations","ポモドーロの時間"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Surface(shape=RoundedCornerShape(26.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){
     Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
      TimerValueRow(tr("Focus","集中"),tr("Minutes","分"),f,{f=it},180)
      HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
      TimerValueRow(tr("Short break","短い休憩"),tr("Minutes","分"),b,{b=it},60)
      HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
      TimerValueRow(tr("Long break","長い休憩"),tr("Minutes","分"),l,{l=it},120)
     }
    }
    Text(tr("Session cycle","セッションの周期"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Surface(shape=RoundedCornerShape(26.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){
     Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
      TimerValueRow(tr("Sessions before long break","長い休憩までの回数"),tr("Sessions","回"),c,{c=it},12)
      Text(tr("A long break follows this many completed focus sessions.","設定回数の集中セッションの後に長い休憩を取ります。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    if(timer.remaining!=timer.duration)Text(tr("Saving resets the paused phase to the new duration.","保存すると一時停止中のタイマーが新しい時間にリセットされます。"),style=MaterialTheme.typography.bodySmall)
   }
  },confirmButton={MotionButton(enabled=valid&&!timer.running,onClick={timer.configure(f.toInt(),b.toInt(),l.toInt(),c.toInt());settings=false}){Text(tr("Save","保存"))}})
 }
}

@Composable private fun TimerValueRow(label:String,unit:String,value:String,change:(String)->Unit,max:Int){
 val number=value.toIntOrNull()?:0
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
  Column(Modifier.weight(1f)){
   Text(label,style=MaterialTheme.typography.titleMedium)
   Text(unit,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
  }
  MotionIconButton(onClick={change((number-1).coerceIn(1,max).toString())},enabled=number>1){Icon(SecretaryIcons.Remove,tr("Decrease","減らす"))}
  OutlinedTextField(value,{change(it.filter(Char::isDigit).take(3))},modifier=Modifier.width(72.dp),shape=RoundedCornerShape(16.dp),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=number !in 1..max,textStyle=MaterialTheme.typography.titleMedium.copy(textAlign=androidx.compose.ui.text.style.TextAlign.Center))
  MotionIconButton(onClick={change((number+1).coerceIn(1,max).toString())},enabled=number<max){Icon(SecretaryIcons.Add,tr("Increase","増やす"))}
 }
}

@Composable internal fun FocusTaskPicker(tasks:List<Task>,selected:String,dismiss:()->Unit,choose:(String)->Unit){
 var query by rememberSaveable{mutableStateOf("")}
 val today=LocalDate.now()
 val choices=remember(tasks,today){focusChoices(tasks,today)}
 val term=query.trim()
 val groups=remember(choices,term,appLanguage){
  choices.filter{it.task.displayTitle().contains(term,true)||it.task.title.contains(term,true)}.groupBy{it.group}
 }
 SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Choose task","タスクを選択"))},confirmButton={
  MotionTextButton(onClick=dismiss){Text(tr("Close","閉じる"))}
 },scrollContent=false,text={
  Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(24.dp),
    placeholder={Text(tr("Search tasks","タスクを検索"))},leadingIcon={Icon(SecretaryIcons.Search,null)},
    trailingIcon={if(query.isNotEmpty())MotionIconButton({query=""}){Icon(SecretaryIcons.Close,tr("Clear","クリア"))}
      else if(selected.isNotEmpty())MotionTextButton({choose("")}){Text(tr("No task","タスクなし"))}})
   key(query){
    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
     if(groups.isEmpty())item{
      Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally){
       Icon(SecretaryIcons.ListAlt,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
       Spacer(Modifier.height(8.dp))
       Text(if(term.isEmpty())tr("No tasks available","選択できるタスクはありません") else tr("No matching tasks","該当するタスクはありません"),
        style=MaterialTheme.typography.titleMedium)
       if(term.isNotEmpty()) MotionTextButton({query=""}){Text(tr("Clear search","検索をクリア"))}
      }
     }
     groups.forEach{(group,rows)->
      item{Text(group.label()+" · "+rows.size,Modifier.padding(top=8.dp,start=6.dp),
       style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)}
      items(rows,key={it.task.id}){row->
       val task=row.task
       Surface(selected=task.id==selected,onClick={choose(task.id)},shape=RoundedCornerShape(22.dp),
        color=if(task.id==selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
         Text(task.displayTitle(),Modifier.weight(1f).padding(end=8.dp),maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
         val detail=when(group){
          FocusGroup.TODAY->task.time?.toString()?.take(5)
          FocusGroup.OVERDUE,FocusGroup.LATER->row.date?.format(java.time.format.DateTimeFormatter
              .ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(Locale.forLanguageTag(appLanguage)))
          else->null
         }
         if(detail!=null)Text(detail,Modifier.padding(start=8.dp),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
         if(task.id==selected)Icon(SecretaryIcons.Check,null,Modifier.padding(start=6.dp),tint=MaterialTheme.colorScheme.primary)
        }
       }
      }
     }
    }
   }
  }
 })
}

@Composable internal fun FocusHeader(
    timer:FocusTimer,categories:List<TaskCategory>,title:String,canExpand:Boolean,openFullScreen:()->Unit
) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val settings=DeviceFeatures.prefs(context)
    var options by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Medium)
        MotionIconButton({options=true}) { Icon(SecretaryIcons.Tune,tr("Focus options","集中オプション")) }
        MotionIconButton(openFullScreen,enabled=canExpand) {
            Icon(SecretaryIcons.Fullscreen,tr("Full screen","全画面"))
        }
    }
    if(options) ToolPanel(tr("Focus options","集中オプション"),{options=false}){
        TimerSettingsButton(timer)
        var auto by remember{mutableStateOf(settings.getBoolean("autoBreak",false))}
        SettingToggle("Auto-start next phase","Continue when alarms finish on time. Stop after a long break.",auto,{
            auto=it;settings.edit().putBoolean("autoBreak",it).apply()
        })
        MotionOutlinedButton({runCatching{context.startActivity(android.content.Intent("android.settings.ZEN_MODE_SETTINGS"))}
            .onFailure{runCatching{context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))}}}){
            Text("Do Not Disturb settings")
        }
        Text("Focus presets · minutes when starting a task")
        categories.filterNot{it.hidden}.forEach { category->
            val key="preset:${category.key}"
            var n by remember(key){mutableIntStateOf(settings.getInt(key,0))}
            NumberChoice(category.label(),n,listOf(0,5,10,15,25,45,50,60,90)){
                n=it
                if(it==0)settings.edit().remove(key).apply()else settings.edit().putInt(key,it).apply()
            }
        }
        Text("0 uses the standard focus duration.")
    }
}

@Composable internal fun TimerModes(stopwatch:Boolean,locked:Boolean,select:(Boolean)->Unit) {
    val c=MaterialTheme.colorScheme
    val cue=rememberFeedback()
    val shape=RoundedCornerShape(50)
    Row(Modifier.fillMaxWidth().clip(shape).background(c.surfaceContainerHigh.copy(.72f)).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(4.dp)){
        listOf(tr("Pomodoro","ポモドーロ"),tr("Stopwatch","ストップウォッチ")).forEachIndexed { i, label ->
            val active=(i==1)==stopwatch
            val source=remember{MutableInteractionSource()}
            val bg by androidx.compose.animation.animateColorAsState(
                if(active)c.surfaceContainerLow else Color.Transparent,tone(),label="Focus mode")
            Box(Modifier.weight(1f).secretaryPress(source).clip(shape).background(bg)
                .selectable(selected=active,enabled=!locked,interactionSource=source,indication=null,role=androidx.compose.ui.semantics.Role.Tab){
                    if(!active){cue.play(Cue.Select);select(i==1)}
                }.heightIn(min=44.dp).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
                Text(label,color=if(active)c.primary else c.onSurfaceVariant.copy(if(locked).54f else 1f),style=MaterialTheme.typography.titleSmall,
                    textAlign=androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
