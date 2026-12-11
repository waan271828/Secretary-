package com.secretary.planner

import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

/** A day focus is a local, reversible view preference, not a schedule mutation. */
internal class DayFocus(context:Context){
    private val prefs=context.getSharedPreferences("secretary-day-focus",Context.MODE_PRIVATE)
    private var revision by mutableIntStateOf(0)
    fun enabled(day:LocalDate):Boolean { val observed=revision;return prefs.getBoolean("enabled:$day",false) }
    fun priorities(day:LocalDate):List<String>{val observed=revision;return prefs.getString("priorities:$day","").orEmpty().split("|").filter{it.isNotBlank()}.take(2)}
    fun setEnabled(day:LocalDate,value:Boolean){prefs.edit().putBoolean("enabled:$day",value).apply();revision++}
    fun choose(day:LocalDate,ids:List<String>){prefs.edit().putString("priorities:$day",ids.distinct().take(2).joinToString("|")).apply();revision++}
}

/** A stopwatch has no deadline or alarm. It persists across app restarts. */
internal class OpenFocus(context:Context){
    private val prefs=context.getSharedPreferences("secretary-open-focus",Context.MODE_PRIVATE)
    var taskId by mutableStateOf(prefs.getString("task","").orEmpty());private set
    private var sessionId=prefs.getString("sessionId","").orEmpty()
    var day by mutableStateOf(prefs.getString("day","").orEmpty());private set
    var started by mutableLongStateOf(prefs.getLong("started",0));private set
    var accumulated by mutableLongStateOf(prefs.getLong("accumulated",0));private set
    var elapsed by mutableLongStateOf(0);private set
    val running get()=started>0
    val active get()=taskId.isNotBlank()
    init{tick()}
    fun tick(){elapsed=accumulated+if(running)(System.currentTimeMillis()-started).coerceAtLeast(0)/1000 else 0}
    private fun save(){prefs.edit().putString("task",taskId).putString("sessionId",sessionId).putString("day",day).putLong("started",started).putLong("accumulated",accumulated).apply()}
    fun start(id:String,date:LocalDate){
        if(active||id.isBlank())return
        taskId=id;sessionId=java.util.UUID.randomUUID().toString();day=date.toString();accumulated=0;started=System.currentTimeMillis();tick();save()
    }
    fun toggle(){if(!active)return;if(running){tick();accumulated=elapsed;started=0}else started=System.currentTimeMillis();tick();save()}
    fun finish(timer:FocusTimer){
        if(!active)return
        tick()
        val minutes=(elapsed/60).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val date=runCatching{LocalDate.parse(day)}.getOrDefault(LocalDate.now())
        val id=taskId
        if(sessionId.isBlank()){sessionId=java.util.UUID.randomUUID().toString();save()}
        timer.recordOpenFocus(date,id,minutes,sessionId)
        taskId="";sessionId="";day="";started=0;accumulated=0;elapsed=0;save()
    }
}

@Composable internal fun DayPriorityPicker(tasks:List<Task>,initial:List<String>,dismiss:()->Unit,save:(List<String>)->Unit){
    var selected by remember{mutableStateOf(initial.filter{id->tasks.any{it.id==id}})}
    var query by remember{mutableStateOf("")}
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Day priorities","今日の優先事項"))},confirmButton={Button(onClick={save(selected)}){Text(tr("Save","保存"))}},scrollContent=false,text={
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Choose one or two meaningful tasks. Everything else stays in your schedule.","大切なタスクを1〜2件選択します。他の予定は残ります。"),style=MaterialTheme.typography.bodyMedium)
            OutlinedTextField(query,{query=it},singleLine=true,modifier=Modifier.fillMaxWidth(),placeholder={Text(tr("Search tasks","タスクを検索"))},leadingIcon={Icon(Icons.Outlined.Search,null)})
            Text("${selected.size}/2",style=MaterialTheme.typography.labelMedium)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                items(tasks.filter{it.displayTitle().contains(query,true)||it.title.contains(query,true)},key={it.id}){task->
                    val checked=task.id in selected
                    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerLow){
                        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
                            Checkbox(checked,{on->selected=if(on&&selected.size<2)selected+task.id else if(!on)selected-task.id else selected},enabled=checked||selected.size<2)
                            Text(task.displayTitle(),Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    })
}

@Composable internal fun OpenFocusPanel(session:OpenFocus,timer:FocusTimer,task:Task?,day:LocalDate,activeTitle:String?=null){
    val seconds=session.elapsed
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(tr("Open focus","自由集中"),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(Modifier.size(200.dp),shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerLow){
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Text(String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60),style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Medium)
                val interaction=remember{MutableInteractionSource()}
                val corner by animateDpAsState(if(session.running)18.dp else 30.dp,secretarySpring(),label="open focus shape")
                FilledIconButton(onClick={if(session.active)session.toggle()else task?.let{session.start(it.id,day)}},enabled=session.active||(!timer.running&&timer.remaining==timer.duration&&task!=null),modifier=Modifier.size(56.dp).secretaryPress(interaction),interactionSource=interaction,shape=RoundedCornerShape(corner)){
                    SecretaryPlayIcon(session.running)
                }
            }
        }
        Text(activeTitle?:task?.displayTitle()?:tr("Choose a day priority first","優先事項を選択してください"),style=MaterialTheme.typography.titleMedium)
        if(session.active)TextButton(onClick={session.finish(timer)}){Text(tr("Finish & record focus time","終了して集中時間を記録"))}
        else if(timer.running||timer.remaining!=timer.duration)Text(tr("Finish or reset the Pomodoro timer first.","先にポモドーロを終了またはリセットしてください。"),style=MaterialTheme.typography.bodySmall)
        Text(tr("No countdown. Take breaks, eat and finish when you need to.","時間制限なし。必要に応じて休憩・食事を取り、終了してください。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
