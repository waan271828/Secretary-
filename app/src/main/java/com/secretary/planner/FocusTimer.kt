package com.secretary.planner
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.PlayArrow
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
  val wasFocus=phase==Phase.FOCUS
  val kind=if(phase==Phase.FOCUS)ActivityKind.POMODORO else ActivityKind.BREAK
  activityLog.add(ActivityEntry("timer:"+end+":"+phase.name,completedAt,kind,(duration/60).toInt(),if(phase==Phase.FOCUS)taskId else "",end))
  revision++
  if(phase==Phase.FOCUS){
   count++
   phase=if(count%cycle==0)Phase.LONG else Phase.SHORT
  }else phase=Phase.FOCUS
  val auto=(wasFocus || count % cycle != 0) && settings.getBoolean("autoBreak",false) && DeviceFeatures.allowed(context) && System.currentTimeMillis()-deadline in 0..60000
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
@Composable internal fun FocusSummary(timer:FocusTimer){
 val day=LocalDate.now()
 Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow)){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text(tr("Focus time","集中時間"),style=MaterialTheme.typography.titleLarge)
  Text(minutesLabel(timer.minutes(day)),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
  Text(tr("Last 7 days","過去7日間"),style=MaterialTheme.typography.labelLarge)
  val values=(6 downTo 0).map{timer.minutes(day.minusDays(it.toLong()))}
  val max=maxOf(1,values.maxOrNull()?:1)
  values.forEachIndexed{i,v->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Text(day.minusDays((6-i).toLong()).toString().takeLast(5),Modifier.width(48.dp))
   MotionProgress(v.toFloat()/max,modifier=Modifier.weight(1f))
   Text(minutesLabel(v))
  }}
 }}
}
@Composable internal fun FocusScreen(timer:FocusTimer,tasks:List<Task>,onStats:()->Unit){
 var taskMenu by rememberSaveable{mutableStateOf(false)}
 Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)){
  Text(tr("Focus timer","集中タイマー"),Modifier.fillMaxWidth(),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
  TimerDashboard(timer,tasks.find{it.id==timer.taskId}?.displayTitle(),{timer.startPause()},onStats)
  Box(Modifier.fillMaxWidth()){
   TonalAction(onClick={taskMenu=true},enabled=!timer.running&&timer.remaining==timer.duration,modifier=Modifier.fillMaxWidth()){Text(tasks.find{it.id==timer.taskId}?.displayTitle() ?: tr("Choose task (optional)","タスクを選択（任意）"),maxLines=1)}
   if(taskMenu)FocusTaskPicker(tasks,timer.taskId,{taskMenu=false},{id->timer.attach(id,tasks.find{it.id==id}?.categoryKey().orEmpty());taskMenu=false})
  }
  TimerSettingsButton(timer)
  FocusSummary(timer)
  Text(tr("Timer continues by saved deadline. Completion is recorded when the app is active or reopened.","保存した終了時刻に基づき計測を継続し、アプリ起動中または再起動時に完了を記録します。"),style=MaterialTheme.typography.bodySmall)
 }
}

@Composable internal fun TimerSettingsButton(timer:FocusTimer,modifier:Modifier=Modifier){
 var settings by remember{mutableStateOf(false)}
 TonalAction(onClick={settings=true},enabled=!timer.running,modifier=modifier.fillMaxWidth(),contentPadding=PaddingValues(horizontal=8.dp,vertical=10.dp)){Text(tr("Timer settings","タイマー設定"))}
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
  MotionIconButton(onClick={change((number-1).coerceIn(1,max).toString())},enabled=number>1){Icon(Icons.Outlined.Remove,tr("Decrease","減らす"))}
  OutlinedTextField(value,{change(it.filter(Char::isDigit).take(3))},modifier=Modifier.width(72.dp),shape=RoundedCornerShape(16.dp),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,isError=number !in 1..max,textStyle=MaterialTheme.typography.titleMedium.copy(textAlign=androidx.compose.ui.text.style.TextAlign.Center))
  MotionIconButton(onClick={change((number+1).coerceIn(1,max).toString())},enabled=number<max){Icon(Icons.Outlined.Add,tr("Increase","増やす"))}
 }
}

@Composable internal fun SecretaryTimerRing(timer:FocusTimer,title:String?,onPlay:()->Unit){
 val colors=MaterialTheme.colorScheme
 val ring by focusProgress(timer)
 val gradient=if(dynamicPalette) listOf(colors.primary,colors.tertiary.copy(alpha=.75f)) else when(accentChoice){
 "rose"->listOf(Color(0xFFFFB34F),Color(0xFFF52E63))
 "violet"->listOf(Color(0xFF7831D5),Color(0xFFC5A0FF))
 "teal"->listOf(Color(0xFF008D85),Color(0xFF38E4CA))
 "graphite"->listOf(colors.onSurfaceVariant,colors.onSurface)
 else->listOf(Color(0xFF004DEB),Color(0xFF00DFFF))
 }
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
  MotionIconButton(onClick={timer.reset()}){Icon(Icons.Outlined.Replay,tr("Reset","リセット"),Modifier.size(28.dp))}
  Box(Modifier.weight(1f,fill=false).widthIn(max=248.dp).aspectRatio(1f),contentAlignment=Alignment.Center){
   Canvas(Modifier.fillMaxSize()){
    val stroke=14.dp.toPx()
    val d=size.minDimension-stroke
    val origin=Offset((size.width-d)/2,(size.height-d)/2)
    drawArc(colors.surfaceVariant,-90f,360f,false,origin,Size(d,d),style=Stroke(stroke,cap=StrokeCap.Round))
    if(ring>0f)drawArc(Brush.linearGradient(gradient,start=Offset(0f,size.height),end=Offset(size.width,0f)),-90f,ring*360f,false,origin,Size(d,d),style=Stroke(stroke,cap=StrokeCap.Round))
   }
   Column(Modifier.padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)){
    Text(timer.phase.display(),maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    Text(String.format(Locale.ROOT,"%02d:%02d",timer.remaining/60,timer.remaining%60),style=MaterialTheme.typography.displayLarge.copy(fontSize=44.sp,letterSpacing=(-1).sp),fontWeight=FontWeight.Medium)
     val interaction=remember{MutableInteractionSource()}
     val corner by animateDpAsState(if(timer.running)17.dp else 28.dp,response(),label="play shape")
     FilledIconButton(onClick=onPlay,modifier=Modifier.size(56.dp).secretaryPress(interaction),interactionSource=interaction,shape=RoundedCornerShape(corner),colors=IconButtonDefaults.filledIconButtonColors(containerColor=colors.onBackground,contentColor=colors.background)){
      SecretaryPlayIcon(timer.running)
     }
    if(timer.count>0)Text(tr("Sessions","セッション")+": "+timer.count,style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
   }
  }
  MotionIconButton(onClick={timer.skip()}){Icon(Icons.Outlined.SkipNext,tr("Skip phase","フェーズをスキップ"),Modifier.size(28.dp))}
 }
}

@Composable internal fun FocusTaskPicker(tasks:List<Task>,selected:String,dismiss:()->Unit,choose:(String)->Unit){
 var query by rememberSaveable{mutableStateOf("")}
 val today=LocalDate.now()
 val choices=remember(tasks,today){focusChoices(tasks,today)}
 val groups=choices.filter{it.task.displayTitle().contains(query.trim(),true)||it.task.title.contains(query.trim(),true)}.groupBy{it.group}
 SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Choose task","タスクを選択"))},confirmButton={
  MotionTextButton(onClick=dismiss){Text(tr("Close","閉じる"))}
 },scrollContent=false,text={
  Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
   OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(24.dp),
    placeholder={Text(tr("Search tasks","タスクを検索"))},leadingIcon={Icon(Icons.Outlined.Search,null)},
    trailingIcon={if(query.isNotEmpty())MotionIconButton({query=""}){Icon(Icons.Outlined.Close,tr("Clear","クリア"))}
      else if(selected.isNotEmpty())MotionTextButton({choose("")}){Text(tr("No task","タスクなし"))}})
   key(query){
    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
     if(groups.isEmpty())item{Text(tr("No matching tasks","該当するタスクはありません"))}
     groups.forEach{(group,rows)->
      item{Text(group.label()+" · "+rows.size,Modifier.padding(top=8.dp,start=6.dp),
       style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)}
      items(rows,key={it.task.id}){row->
       val task=row.task
       Surface(onClick={choose(task.id)},shape=RoundedCornerShape(22.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){
        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically){
         Text(task.displayTitle(),Modifier.weight(1f))
         val detail=when(group){
          FocusGroup.TODAY->task.time?.toString()?.take(5)
          FocusGroup.OVERDUE,FocusGroup.LATER->row.date?.toString()
          else->null
         }
         if(detail!=null)Text(detail,Modifier.padding(start=8.dp),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
         if(task.id==selected)Icon(Icons.Outlined.Check,null)
        }
       }
      }
     }
    }
   }
  }
 })
}

@Composable internal fun FocusOptions(timer:FocusTimer,categories:List<TaskCategory>,busy:Boolean,openFullScreen:()->Unit){
    val context=androidx.compose.ui.platform.LocalContext.current
    val settings=DeviceFeatures.prefs(context)
    var options by remember{mutableStateOf(false)}
    Strip{
        MotionTextButton({options=true}){Text("Focus options")}
        MotionTextButton(openFullScreen,enabled=!busy||timer.running||timer.remaining!=timer.duration){Text("Full screen")}
        if(timer.running||timer.remaining!=timer.duration)MotionTextButton({timer.finishEarly()}){Text("Finish & log")}
    }
    if(options) ToolPanel("Focus options",{options=false}){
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
