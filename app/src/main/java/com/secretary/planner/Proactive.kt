package com.secretary.planner

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal enum class NudgeKind { CHECK_IN, DEADLINE, OVERDUE, PRIORITIES, RECOVERY, LOAD }
internal data class Nudge(val kind:NudgeKind,val count:Int=0,val title:String="")
/** Deterministic, local rules. No task changes or network requests. */
internal object Proactive{
    fun review(state:State,day:LocalDate,priorityIds:List<String>,focused:Boolean,workMinutes:Int,recoveryMinutes:Int):List<Nudge>{
        val tasks=state.tasks.filter{it.isActionable()&&!it.reminder&&it.area!=Area.REST}
        val pending=tasks.filter{!it.isDone(day)&&it.occurs(day)}
        val open=tasks.filter{it.repeat==Repeat.NONE&&!it.isDone(it.date)}
        val deadlines=open.mapNotNull{t->DailyPlanner.deadline(t)?.let{t to it}}.filter{it.second<=day.plusDays(1)}.sortedBy{it.second}
        val overdue=open.count{!it.unscheduled&&it.date<day&&it.occurs(it.date)}
        val check=state.checkins.find{it.date==day}
        val estimate=pending.sumOf{it.minutes.takeIf{m->m>0}?:30}
        return buildList{
            if(deadlines.isNotEmpty())add(Nudge(NudgeKind.DEADLINE,deadlines.size,deadlines.first().first.displayTitle()))
            if(check!=null&&(check.energy<=4||check.sleep<6))add(Nudge(NudgeKind.RECOVERY))
            else if(workMinutes>=120&&recoveryMinutes<20)add(Nudge(NudgeKind.RECOVERY))
            if(focused&&pending.isNotEmpty()&&pending.none{it.id in priorityIds})add(Nudge(NudgeKind.PRIORITIES))
            if(overdue>0)add(Nudge(NudgeKind.OVERDUE,overdue))
            if(check!=null&&estimate>DailyPlanner.workLimit(240,check.energy))add(Nudge(NudgeKind.LOAD,estimate))
            if(check==null)add(Nudge(NudgeKind.CHECK_IN))
        }
    }
}
internal class ProactivePreferences(private val p:SharedPreferences){
    var enabled by mutableStateOf(p.getBoolean("proactiveSuggestions",true));private set
    var briefing by mutableStateOf(p.getBoolean("proactiveBriefing",false));private set
    var hour by mutableIntStateOf(p.getInt("proactiveBriefingHour",8).coerceIn(6,12));private set
    private var dismissed by mutableStateOf(p.getStringSet("proactiveDismissed",emptySet()).orEmpty().toSet())
    fun updateEnabled(value:Boolean){enabled=value;p.edit().putBoolean("proactiveSuggestions",value).apply()}
    fun updateBriefing(value:Boolean){briefing=value;p.edit().putBoolean("proactiveBriefing",value).apply()}
    fun updateHour(value:Int){hour=value.coerceIn(6,12);p.edit().putInt("proactiveBriefingHour",hour).apply()}
    fun hidden(day:LocalDate,kind:NudgeKind)=("$day:${kind.name}" in dismissed)
    fun dismiss(day:LocalDate,kind:NudgeKind){dismissed=dismissed.filter{it.startsWith("$day:")}.toSet()+"$day:${kind.name}";p.edit().putStringSet("proactiveDismissed",dismissed).apply()}
}
@Composable internal fun ProactiveCard(nudges:List<Nudge>,onAction:(NudgeKind)->Unit,onDismiss:(NudgeKind)->Unit){
    if(nudges.isEmpty())return
    Surface(shape=RoundedCornerShape(24.dp),color=androidx.compose.ui.graphics.Color.Transparent,modifier=Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(24.dp))){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Icon(Icons.Outlined.Lightbulb,null,tint=MaterialTheme.colorScheme.primary)
                Text(tr("Secretary suggestions","Secretaryの提案"),style=MaterialTheme.typography.titleMedium)
            }
            nudges.take(2).forEach{n->
                val (title,action)=when(n.kind){
                    NudgeKind.DEADLINE->tr("${n.count} deadlines due by tomorrow: ${n.title}","明日までの期限 ${n.count}件：${n.title}") to tr("Review tasks","タスクを確認")
                    NudgeKind.OVERDUE->tr("${n.count} overdue tasks. Review what still matters.","期限超過 ${n.count}件。必要なタスクを確認しましょう。") to tr("Review tasks","タスクを確認")
                    NudgeKind.PRIORITIES->tr("Choose one or two main priorities before starting.","始める前に1〜2件の優先事項を選びましょう。") to tr("Choose priorities","優先事項を選択")
                    NudgeKind.RECOVERY->tr("Consider a recovery break before adding more work.","作業を増やす前に休憩を検討しましょう。") to tr("Review plan","計画を確認")
                    NudgeKind.LOAD->tr("Your estimated workload exceeds today's energy-adjusted reference budget.","予定作業量が今日の活力に応じた目安を超えています。") to tr("Review plan","計画を確認")
                    NudgeKind.CHECK_IN->tr("Log energy and sleep to make today's plan more realistic.","活力と睡眠を記録して現実的な計画を作りましょう。") to tr("Check in","振り返り")
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.bodyMedium);TextButton(onClick={onAction(n.kind)},contentPadding=PaddingValues(0.dp)){Text(action)}}
                    IconButton(onClick={onDismiss(n.kind)}){Icon(Icons.Outlined.Close,tr("Dismiss for today","今日は表示しない"))}
                }
            }
        }
    }
}
