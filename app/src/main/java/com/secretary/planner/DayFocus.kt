package com.secretary.planner

import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

/** A day focus is a local, reversible view preference, not a schedule mutation. */
internal class DayFocus(private val context:Context){
    private val prefs=context.getSharedPreferences("secretary-day-focus",Context.MODE_PRIVATE)
    private var revision by mutableIntStateOf(0)
    fun enabled(day:LocalDate):Boolean { val observed=revision;return prefs.getBoolean("enabled:$day",false) }
    fun priorities(day:LocalDate):List<String>{val observed=revision;return prefs.getString("priorities:$day","").orEmpty().split("|").filter{it.isNotBlank()}.take(2)}
    fun setEnabled(day:LocalDate,value:Boolean){prefs.edit().putBoolean("enabled:$day",value).apply();revision++;SecretaryWidgets.refreshTimer(context)}
    fun choose(day:LocalDate,ids:List<String>){prefs.edit().putString("priorities:$day",ids.distinct().take(2).joinToString("|")).apply();revision++}
}

/** A stopwatch has no deadline or alarm. It persists across app restarts. */
internal class OpenFocus(private val context:Context){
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
    private fun save(){prefs.edit().putString("task",taskId).putString("sessionId",sessionId).putString("day",day).putLong("started",started).putLong("accumulated",accumulated).apply();SecretaryWidgets.refreshTimer(context)}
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
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Day priorities","今日の優先事項"))},confirmButton={MotionButton(onClick={save(selected)}){Text(tr("Save","保存"))}},scrollContent=false,text={
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Choose one or two meaningful tasks. Everything else stays in your schedule.","大切なタスクを1〜2件選択します。他の予定は残ります。"),style=MaterialTheme.typography.bodyMedium)
            OutlinedTextField(query,{query=it},singleLine=true,modifier=Modifier.fillMaxWidth(),placeholder={Text(tr("Search tasks","タスクを検索"))},leadingIcon={Icon(SecretaryIcons.Search,null)})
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

@Composable internal fun PriorityFocus(
    session: OpenFocus, timer: FocusTimer, day: LocalDate, eligible: List<Task>,
    ids: List<String>, activeTitle: String?, choose: (List<String>) -> Unit, onStats: () -> Unit,
    categories:List<TaskCategory>, priorityMode:Boolean, expand:(String)->Unit
) {
    val priorities = ids.mapNotNull { id -> eligible.find { it.id==id } }.take(2)
    var selectedId by androidx.compose.runtime.saveable.rememberSaveable(day.toString(),priorityMode) { mutableStateOf<String?>(null) }
    var picking by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val selected = if(priorityMode) priorities.find { it.id==selectedId } ?: priorities.firstOrNull()
        else eligible.find { it.id==selectedId }
    val chooseLabel=if(priorityMode)tr("Choose priorities","優先事項を選択") else tr("Choose task","タスクを選択")
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        val id=if(session.active)session.taskId else selected?.id
        FocusHeader(timer,categories,if(priorityMode)tr("Day focus","一日集中") else tr("Stopwatch","ストップウォッチ"),id!=null) {
            id?.let(expand)
        }
        if (priorityMode && !session.active && priorities.size > 1) {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                priorities.forEach { task ->
                    MotionFilterChip(selected=task==selected,onClick={selectedId=task.id},modifier=Modifier.weight(1f),
                        label={Text(task.displayTitle(),maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)})
                }
            }
        }
        OpenFocusDashboard(session,timer,selected,day,activeTitle,onStats,chooseLabel,eligible.isNotEmpty()){picking=true}
        if (!session.active && selected==null) {
            if (eligible.isEmpty()) Text(tr("Add a task on Today to start a priority session.","今日にタスクを追加して集中を始めましょう。"))
        }
        FocusSummary(timer,onStats)
    }
    if(picking){
        if(priorityMode) DayPriorityPicker(eligible,ids,{picking=false},{choose(it);picking=false})
        else FocusTaskPicker(eligible,selectedId.orEmpty(),{picking=false}){selectedId=it;picking=false}
    }
}
