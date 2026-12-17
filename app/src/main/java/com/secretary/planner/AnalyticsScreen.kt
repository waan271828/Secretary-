package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

@Composable private fun AnalyticsCard(title:String,body:@Composable ColumnScope.()->Unit){
    ElevatedCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(26.dp),colors=CardDefaults.elevatedCardColors(containerColor=MaterialTheme.colorScheme.surfaceContainerLow)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(title,style=MaterialTheme.typography.titleLarge)
            body()
        }
    }
}
@Composable private fun Stat(label:String,value:String,modifier:Modifier=Modifier){
    Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)){
        Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value,style=MaterialTheme.typography.headlineSmall)
    }
}
@Composable private fun AnalyticsBar(label:String,value:Int,max:Int,rest:Boolean=false){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Text(label,Modifier.width(52.dp),style=MaterialTheme.typography.labelSmall)
        MotionProgress((value.toFloat()/max.coerceAtLeast(1)).coerceIn(0f,1f),modifier=Modifier.weight(1f),color=if(rest)MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
        Text(minutesLabel(value),style=MaterialTheme.typography.labelSmall,modifier=Modifier.widthIn(min=62.dp))
    }
}
@Composable internal fun AnalyticsScreen(state:State,timer:FocusTimer,dayFocus:DayFocus,onCheckin:()->Unit){
    var length by remember{mutableIntStateOf(7)}
    var logOpen by remember{mutableStateOf(false)}
    var historyOpen by remember{mutableStateOf(false)}
    var chartOpen by remember{mutableStateOf(true)}
    var remove by remember{mutableStateOf<ActivityEntry?>(null)}
    val today=LocalDate.now()
    val records=timer.records()
    val report=Analytics.build(state,today,length,records,timer::minutes,dayFocus::enabled)
    val tasks=state.tasks.associateBy{it.id}
    fun number(value:Double?)=value?.let{String.format(Locale.ROOT,"%.1f",it)}?:"—"
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            MotionFilterChip(selected=length==7,onClick={length=7},label={Text(tr("7 days","7日間"))})
            MotionFilterChip(selected=length==30,onClick={length=30},label={Text(tr("30 days","30日間"))})
        }
        Text(report.days.first().date.toString()+" — "+today,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            MotionButton(onClick={logOpen=true},modifier=Modifier.weight(1f)){Text(tr("Log activity","活動を記録"))}
            GlassTonalButton(onClick=onCheckin,modifier=Modifier.weight(1f)){Text(tr("Daily routine","毎日のルーティン"))}
        }
        AnalyticsCard(tr("Completed tasks","完了タスク")){
            Row{Stat(tr("Total completed","完了合計"),report.completedTasks.toString(),Modifier.weight(1f));Stat(tr("Daily average","一日平均"),number(report.completedTasks.toDouble()/length),Modifier.weight(1f))}
            val maximum=report.days.maxOfOrNull{it.completed}?.coerceAtLeast(1)?:1
            report.days.forEach{d->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(d.date.toString().takeLast(5),Modifier.width(52.dp),style=MaterialTheme.typography.labelSmall)
                    MotionProgress(d.completed.toFloat()/maximum,modifier=Modifier.weight(1f))
                    Text(d.completed.toString(),Modifier.widthIn(min=32.dp),style=MaterialTheme.typography.labelMedium)
                }
            }
            Text(tr("Counts completed task occurrences on their recorded dates; reminders, skipped items and rest are excluded. Deleted tasks are not retained in these totals.","記録された日付ごとの完了タスク数。通知、スキップ、休憩、削除済みタスクを除きます。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Time tracked","記録した時間")){
            Row{Stat(tr("Work","作業"),minutesLabel(report.work),Modifier.weight(1f));Stat(tr("Recovery","回復"),minutesLabel(report.recovery),Modifier.weight(1f))}
            Row{Stat(tr("Focus timer","集中タイマー"),minutesLabel(report.days.sumOf{it.focus}),Modifier.weight(1f));Stat(tr("Manual work","手動作業"),minutesLabel(report.days.sumOf{it.manualWork}),Modifier.weight(1f))}
            Text(tr("Work recorded on ","作業記録日：")+report.observedDays+"/"+length,style=MaterialTheme.typography.bodySmall)
            Text(tr("Completed timer sessions and manually logged activity only. Untracked time is unknown; do not log the same activity twice.","完了したタイマーと手動記録のみ。未記録時間は不明です。二重記録を避けてください。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Tracked vs planned","記録と予定")){
            val max=maxOf(1,report.estimated,report.work,report.completedEstimate)
            Text(tr("Scheduled work estimate","予定作業時間の見積もり"));AnalyticsBar(tr("Plan","予定"),report.estimated,max)
            Text(tr("Completed task estimate","完了タスクの見積もり"));AnalyticsBar(tr("Done","完了"),report.completedEstimate,max)
            Text(tr("Tracked work","記録作業時間"));AnalyticsBar(tr("Actual","実測"),report.work,max)
            Text(tr("Planned recovery: ","予定休憩：")+minutesLabel(report.estimatedRest),style=MaterialTheme.typography.bodySmall)
            Text(tr("Estimates reflect the current task calendar, not an immutable historical plan. Tracked time is not added to estimated time.","見積もりは現在の予定表に基づき、過去の計画の固定記録ではありません。実測時間と合算しません。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Daily activity","日別活動")){
            val max=report.days.maxOfOrNull{maxOf(it.work,it.recordedRest)}?:1
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Work / recovery","作業／回復"),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall);MotionTextButton(onClick={chartOpen=!chartOpen}){Text(if(chartOpen)tr("Hide","非表示") else tr("Show","表示"))}}
            if(chartOpen)report.days.forEach{d->
                Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
                    AnalyticsBar(d.date.toString().takeLast(5),d.work,max)
                    AnalyticsBar(tr("Rest","休憩"),d.recordedRest,max,true)
                }
            }
        }
        AnalyticsCard(tr("Focus patterns","集中の傾向")){
            Row{Stat(tr("Longest recorded session","最長記録"),report.longestFocus?.let{minutesLabel(it)}?:"—",Modifier.weight(1f));Stat(tr("Open sessions","自由集中"),report.records.count{it.kind==ActivityKind.OPEN_FOCUS}.toString(),Modifier.weight(1f))}
            val (focusedN,focused)=report.averageWork(true);val (normalN,normal)=report.averageWork(false)
            Text(tr("Day Focus enabled","一日集中オン")+": "+(focused?.let{minutesLabel(it.toInt())}?:"—")+" · n=$focusedN")
            Text(tr("Day Focus disabled","一日集中オフ")+": "+(normal?.let{minutesLabel(it.toInt())}?:"—")+" · n=$normalN")
            Text(tr("Average tracked work on days with records. Focus settings are local and may have changed; this comparison does not establish causation.","記録のある日の平均作業時間。集中設定は変更されることがあり、因果関係は示しません。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(report.legacyFocus>0)Text(tr("Older focus totals without session detail: ","詳細のない以前の集中時間：")+minutesLabel(report.legacyFocus),style=MaterialTheme.typography.bodySmall)
        }
        AnalyticsCard(tr("Extended focus / hyperfocus patterns","長時間集中の傾向")){
            val pattern=AdaptiveEngine.patterns(state,records,today,length)
            Row{Stat(tr("90+ min sessions","90分以上の自由集中"),pattern.extended.toString(),Modifier.weight(1f));Stat(tr("Days with long focus","長時間集中の日"),pattern.days.toString(),Modifier.weight(1f))}
            Text(tr("Longest open session: ","最長自由集中：")+minutesLabel(pattern.longest)+" · n="+pattern.sessions)
            pattern.area?.let{Text(tr("Most frequent recorded area: ","最多記録分野：")+it.display())}
            if(pattern.concentration!=null)Text(tr("Mean concentration on those days: ","該当日の平均集中力：")+number(pattern.concentration)+"/10 · n="+pattern.checkCount)
            Text(tr("Long timer sessions are possible sustained-focus signals, not proof of hyperfocus or uninterrupted work.","長いタイマー記録は持続的集中の目安であり、過集中や中断のない作業を証明しません。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Goal areas","目標分野")){
            val options=state.taskCategories.orEmpty()
            val grouped=report.records.filter{it.kind.work}.groupBy{entry->
                tasks[entry.taskId]?.categoryLabel(options) ?: entry.area?.let { area ->
                    options.find { it.key==area.name }?.label() ?: area.display()
                }
            }
            val unknown=(grouped[null].orEmpty().sumOf{it.minutes}+report.legacyFocus)
            grouped.keys.filterNotNull().sorted().forEach{label->
                val mins=grouped[label].orEmpty().sumOf{it.minutes}
                Row{Text(label,Modifier.weight(1f));Text(minutesLabel(mins))}
                MotionProgress((mins.toFloat()/report.work.coerceAtLeast(1)).coerceIn(0f,1f),modifier=Modifier.fillMaxWidth())
            }
            if(unknown>0)Text(tr("Unattributed work: ","未分類作業：")+minutesLabel(unknown),style=MaterialTheme.typography.bodySmall)
            Text(tr("Timer categories use current task metadata; deleted tasks may be unattributed.","タイマーの分類は現在のタスク情報を使用します。削除済みタスクは未分類になることがあります。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Wellbeing","コンディション")){
            val checks=report.checks
            Row{Stat(tr("Energy /10","活力 /10"),number(checks.map{it.energy}.average().takeIf{checks.isNotEmpty()}),Modifier.weight(1f));Stat(tr("Motivation /10","意欲 /10"),number(checks.map{it.motivation}.average().takeIf{checks.isNotEmpty()}),Modifier.weight(1f))}
            val concentration=checks.mapNotNull{it.concentration}
            val stress=checks.map{it.stress}.filter{it>0}
            if(stress.isNotEmpty()) Text(tr("Stress","ストレス")+" · "+number(stress.average())+"/10")
            Row{Stat(tr("Sleep (h)","睡眠（時間）"),number(checks.map{it.sleep}.average().takeIf{checks.isNotEmpty()}),Modifier.weight(1f));Stat(tr("Concentration /10","集中力 /10"),number(concentration.average().takeIf{concentration.isNotEmpty()}),Modifier.weight(1f))}
            Text(tr("Check-ins: ","振り返り：")+checks.size+"/"+length+" · "+tr("Concentration entries: ","集中力記録：")+concentration.size,style=MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text(tr("Relationship with tracked work","記録作業との相関"),style=MaterialTheme.typography.titleMedium)
            val metrics=listOf(tr("Sleep","睡眠") to {c:Checkin->c.sleep as Double?},tr("Energy","活力") to {c:Checkin->c.energy.toDouble() as Double?},tr("Motivation","意欲") to {c:Checkin->c.motivation.toDouble() as Double?},tr("Concentration","集中力") to {c:Checkin->c.concentration?.toDouble()})
            metrics.forEach{(label,metric)->
                val pairs=report.pairs(metric);val r=Analytics.correlation(pairs)
                Row{Text(label,Modifier.weight(1f));Text(if(r==null)tr("Insufficient data","データ不足")+" · n="+pairs.size else "r="+String.format(Locale.ROOT,"%+.2f",r)+" · n="+pairs.size,style=MaterialTheme.typography.bodySmall)}
            }
            Text(tr("At least seven paired days with varying values are needed. Correlations are exploratory, not evidence of cause.","変動のある7日以上のペア記録が必要です。相関は因果関係を示しません。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnalyticsCard(tr("Session history","セッション履歴")){
            Text(tr("Recorded sessions: ","記録セッション：")+report.records.size)
            if(report.records.isEmpty())Text(tr("New sessions will appear here.","新しいセッションがここに表示されます。"),style=MaterialTheme.typography.bodySmall)
            else{
                MotionTextButton(onClick={historyOpen=!historyOpen}){Text(if(historyOpen)tr("Show recent","最近のみ")else tr("Show all in period","期間内をすべて表示"))}
                (if(historyOpen)report.records else report.records.take(8)).forEach{entry->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Text(entry.kind.label()+" · "+minutesLabel(entry.minutes),style=MaterialTheme.typography.titleSmall)
                            Text(listOfNotNull(entry.day.toString(),tasks[entry.taskId]?.displayTitle(),tasks[entry.taskId]?.categoryLabel(state.taskCategories.orEmpty()) ?: entry.area?.display()).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                        }
                        if(entry.kind.manual)MotionIconButton(onClick={remove=entry}){Icon(Icons.Outlined.Delete,tr("Delete manual entry","手動記録を削除"))}
                    }
                }
            }
        }
        AnalyticsCard(tr("Check-in history","振り返り履歴")){
            if(report.checks.isEmpty())Text(tr("No check-ins yet.","振り返り記録がありません。"))
            report.checks.asReversed().take(14).forEach{c->
                Text(c.date.toString()+" · "+tr("Energy","活力")+" ${c.energy}/10 · "+tr("Sleep","睡眠")+" ${c.sleep}h"+
                    if(c.stress>0) " · "+tr("Stress","ストレス")+" ${c.stress}/10" else "",style=MaterialTheme.typography.bodyMedium)
                if(c.notes.isNotBlank())Text(c.notes,style=MaterialTheme.typography.bodySmall)
            }
        }
    }
    if(logOpen)ManualActivityDialog(today,{logOpen=false},{d,k,min,area->timer.recordManual(d,k,min,area);logOpen=false})
    remove?.let{entry->AlertDialog(onDismissRequest={remove=null},title={Text(tr("Delete activity?","活動を削除しますか？"))},text={Text(entry.kind.label()+" · "+minutesLabel(entry.minutes))},confirmButton={MotionTextButton(onClick={timer.removeManual(entry.id);remove=null}){Text(tr("Delete","削除"))}},dismissButton={MotionTextButton(onClick={remove=null}){Text(tr("Cancel","キャンセル"))}})}
}
@Composable private fun ManualActivityDialog(today:LocalDate,dismiss:()->Unit,save:(LocalDate,ActivityKind,Int,Area)->Unit){
    var work by remember{mutableStateOf(true)}
    var date by remember{mutableStateOf(today.toString())}
    var duration by remember{mutableStateOf("")}
    var area by remember{mutableStateOf(Area.OTHER)}
    val parsed=runCatching{LocalDate.parse(date)}.getOrNull()?.takeIf{it<=today&&it.year>=1900}
    val minutes=duration.toIntOrNull()?.takeIf{it in 1..1440}
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Log activity","活動を記録"))},actionsAtTop=true,
        confirmButton={MotionButton(enabled=parsed!=null&&minutes!=null,onClick={save(parsed!!,if(work)ActivityKind.MANUAL_WORK else ActivityKind.MANUAL_REST,minutes!!,if(work)area else Area.REST)}){Text(tr("Save","保存"))}},
        text={Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Record activity not already measured by the timer.","タイマーで測定していない活動を記録します。"))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                MotionFilterChip(selected=work,onClick={work=true},label={Text(tr("Work","作業"))})
                MotionFilterChip(selected=!work,onClick={work=false},label={Text(tr("Recovery","回復"))})
            }
            OutlinedTextField(date,{date=it.take(10)},label={Text(tr("Date (YYYY-MM-DD)","日付"))},singleLine=true,isError=parsed==null,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(duration,{duration=it.filter(Char::isDigit).take(4)},label={Text(tr("Minutes","分"))},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true,modifier=Modifier.fillMaxWidth(),isError=duration.isNotBlank()&&minutes==null)
            if(work)Area.entries.filter{it!=Area.REST}.forEach{a->Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=area==a,onClick={area=a});Text(a.display())}}
        }})
}
