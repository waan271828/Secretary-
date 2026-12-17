package com.secretary.planner

import java.time.LocalDate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.ui.Alignment

internal data class WeekDayPlan(val date:LocalDate,val tasks:List<Task>,val fixedMinutes:Int,val workLimit:Int,val recoveryMinutes:Int,val retainedMinutes:Int=0){
    val totalMinutes get()=fixedMinutes+retainedMinutes+tasks.sumOf{WeeklyPlanner.minutes(it)}+recoveryMinutes
    val overBudget get()=(totalMinutes-workLimit).coerceAtLeast(0)
}
internal data class WeeklyPlan(val days:List<WeekDayPlan>,val deferred:List<Task>,val snapshot:State){
    val assignments get()=days.flatMap{d->d.tasks.map{it.id to d.date}}.toMap()
}

/** Date-only assignments intentionally preserve uninterrupted work and never overwrite appointments. */
internal object WeeklyPlanner {
    fun minutes(t:Task)=t.minutes.takeIf{it>0}?:30
    fun create(state:State,start:LocalDate,budget:Int,energy:Int,maxDaily:Int=2,recovery:Int=45,protectedIds:Set<String> = emptySet()):WeeklyPlan {
        val dates=(0L..6L).map{start.plusDays(it)}
        val last=dates.last()
        val work=state.tasks.filter{it.isActionable()&&!it.reminder}
        val eligible=work.filter{t->
            t.suggestible()&&!t.blocked(work)&&t.id !in protectedIds&&t.repeat==Repeat.NONE&&t.area!=Area.REST&&t.time==null&&
                !t.isDone(t.date)&&t.planningStart(start)<=last&&(t.unscheduled||t.occurs(t.date))
        }
        val ids=eligible.map{it.id}.toSet()
        val need=GoalProjects.needByTask(state,start)
        val candidates=eligible.sortedWith(compareBy<Task>{DailyPlanner.deadline(it)?:LocalDate.MAX}
            .thenByDescending{it.priority}.thenByDescending{need[it.id]?:0.0}
            .thenBy{if(it.unscheduled)LocalDate.MAX else it.date}.thenBy{it.id})
        val chosen=mutableSetOf<String>()
        val areaCount=mutableMapOf<Area,Int>()
        val days=dates.map{date->
            val check=state.checkins.find{it.date==date}
            val dayEnergy=(check?.capacity()?:energy).coerceIn(1,10)
            val adjustedEnergy=if(check!=null&&check.sleep<6)minOf(dayEnergy,4) else dayEnergy
            val fixed=work.filter{it.id !in ids&&it.occurs(date)&&!it.isDone(date)}
            val fixedMinutes=fixed.filter{it.area!=Area.REST}.sumOf(::minutes)
            val existingRest=fixed.filter{it.area==Area.REST}.sumOf(::minutes)
            val reserve=maxOf(recovery.coerceIn(0,180), existingRest)
            val limit=DailyPlanner.workLimit(budget,adjustedEnergy)
            var available=(limit-fixedMinutes-reserve).coerceAtLeast(0)
            val selected=mutableListOf<Task>()
            // Keep existing future dates as earliest dates, except unscheduled/overdue work.
            // Choose deadlines first, then priority, then rotate among goal areas.
            repeat(maxDaily.coerceIn(1,2)){
                val next=candidates.asSequence().filter{it.id !in chosen&&
                    it.planningStart(start)<=date&&
                    (it.preparationDay()?.let{prep->date<=maxOf(start,prep)}?:true)&&minutes(it)<=available}
                    .sortedWith(compareBy<Task>{DailyPlanner.deadline(it)?:LocalDate.MAX}
                        .thenBy{it.effortPenalty(check)}
                        .thenByDescending{it.priority}
                        .thenBy{if(selected.isNotEmpty()&&it.area==selected.first().area)0 else 1}
                        .thenBy{areaCount[it.area]?:0}
                        .thenByDescending{need[it.id]?:0.0}
                        .thenBy{if(it.unscheduled)LocalDate.MAX else it.date}.thenBy{it.id})
                    .firstOrNull()
                if(next!=null){selected.add(next);chosen.add(next.id);available-=minutes(next)
                    areaCount[next.area]=(areaCount[next.area]?:0)+1}
            }
            WeekDayPlan(date,selected.toList(),fixedMinutes,limit,reserve)
        }
        val deferred=candidates.filter{it.id !in chosen}
        val actualDays=days.map{d->d.copy(retainedMinutes=deferred.filter{it.occurs(d.date)&&!it.isDone(d.date)}.sumOf(::minutes))}
        return WeeklyPlan(actualDays,deferred,state)
    }
    fun apply(state:State,plan:WeeklyPlan):State?{
        if(state.tasks!=plan.snapshot.tasks||state.goals!=plan.snapshot.goals||state.checkins!=plan.snapshot.checkins)return null
        val assignments=plan.assignments
        return state.copy(tasks=state.tasks.map{t->assignments[t.id]?.let{date->
            t.copy(date=date,unscheduled=false,time=null)
        }?:t})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun WeeklyPlanDialog(state:State,start:LocalDate,dismiss:()->Unit,apply:(WeeklyPlan)->Unit,protectedIds:Set<String> = emptySet()){
    var budget by remember{mutableFloatStateOf(360f)}
    var energy by remember{mutableFloatStateOf(6f)}
    var recovery by remember{mutableFloatStateOf(45f)}
    var two by remember{mutableStateOf(false)}
    var preview by remember{mutableStateOf<WeeklyPlan?>(null)}
    val plan=preview
    PlannerScreen(
        onBack={if(preview!=null)preview=null else dismiss()},
        title={Text(tr("Adaptive week","週間適応計画"),maxLines=1)},
        action={
            if(plan==null)MotionButton(onClick={preview=WeeklyPlanner.create(state,start,budget.toInt(),energy.toInt(),if(two)2 else 1,recovery.toInt(),protectedIds)}){Text(tr("Preview","プレビュー"))}
            else if(plan.assignments.isEmpty())MotionButton(onClick={preview=null}){Text(tr("Adjust","調整"))}
            else MotionButton(onClick={apply(plan)}){Text(tr("Apply","適用"))}
        },
        content={
                LazyColumn(Modifier.fillMaxSize().secretaryArrival(plan==null,if(plan==null)-1 else 1),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=16.dp,bottom=36.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    if(plan==null)item{
                        Text(start.toString()+" — "+start.plusDays(6),style=MaterialTheme.typography.titleMedium)
                        Text(tr("Protect uninterrupted work. Assign dates, not start or finish times. Timed appointments, recurring tasks, reminders and existing rest stay unchanged.","時間制限のない作業を確保します。時刻ではなく日付を割り当てます。時刻指定、繰り返し、通知、休憩は変更しません。"))
                        Text(tr("Daily time budget","一日の時間予算")+": "+minutesLabel(budget.toInt()))
                        TouchSlider(budget,{budget=it},valueRange=60f..720f,steps=21)
                        Text(tr("Expected energy","予想活力")+": "+energy.toInt()+"/10")
                        TouchSlider(energy,{energy=it},valueRange=1f..10f,steps=8)
                        Text(tr("Recovery reserve","回復時間の確保")+": "+minutesLabel(recovery.toInt()))
                        TouchSlider(recovery,{recovery=it},valueRange=0f..120f,steps=7)
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(tr("Allow two main priorities","主な優先事項を2件まで許可"),Modifier.weight(1f))
                            TouchSwitch(two,{two=it})
                        }
                        Text(tr("Daily check-ins override expected energy. Low sleep reduces capacity. Durations are estimates, not countdowns.","日々の記録を優先し、睡眠不足では作業量を減らします。所要時間は目安です。"),style=MaterialTheme.typography.bodySmall)
                    }
                    else{
                        item{Text(tr("Review your week","週間計画を確認"),style=MaterialTheme.typography.headlineSmall)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                MotionOutlinedButton(onClick={preview=null}){Text(tr("Adjust settings","設定を調整"))}
                                if(plan.assignments.isEmpty())MotionTextButton(onClick=dismiss){Text(tr("Keep schedule","予定を維持"))}
                            }
                            Text(tr("Only listed priorities change dates. Unassigned tasks remain in place; deadlines are flagged rather than silently ignored.","表示された優先事項のみ日付を変更します。未割当タスクはそのまま残ります。期限超過は表示されます。"),style=MaterialTheme.typography.bodyMedium)
                            Text(tr("Priorities selected: ","選択した優先事項：")+plan.assignments.size+" · "+tr("Date changes: ","日付変更：")+plan.days.sumOf{d->d.tasks.count{it.unscheduled||it.date!=d.date}},style=MaterialTheme.typography.bodySmall)
                            if(plan.assignments.isEmpty())Text(tr("No eligible tasks fit. Increase the budget only if realistic, or keep the existing schedule.","条件に合うタスクがありません。無理のない範囲で上限を調整するか、現在の予定を維持してください。"),color=MaterialTheme.colorScheme.error)}
                        items(plan.days,key={it.date.toString()}){d->
                            ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                Text(d.date.toString()+" · "+d.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT,java.util.Locale.forLanguageTag(appLanguage)),style=MaterialTheme.typography.titleMedium)
                                Text(tr("Fixed work","固定作業")+": "+minutesLabel(d.fixedMinutes)+" · "+tr("Recovery reserve","回復時間")+": "+minutesLabel(d.recoveryMinutes))
                                Text(tr("Priority work","優先作業")+": "+minutesLabel(d.tasks.sumOf{WeeklyPlanner.minutes(it)})+" / "+minutesLabel((d.workLimit-d.fixedMinutes-d.recoveryMinutes).coerceAtLeast(0)))
                                if(d.retainedMinutes>0)Text(tr("Other tasks staying on this date","この日に残る他のタスク")+": "+minutesLabel(d.retainedMinutes),style=MaterialTheme.typography.bodySmall)
                                if(d.overBudget>0)Text(tr("Over budget by ","予算超過：")+minutesLabel(d.overBudget),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                                if(d.tasks.isEmpty())Text(tr("No additional priority","追加優先事項なし"),style=MaterialTheme.typography.bodySmall)
                                d.tasks.forEach{task->
                                    Text(task.displayTitle(),style=MaterialTheme.typography.titleSmall)
                                    val deadline=DailyPlanner.deadline(task)
                                    if(deadline!=null&&deadline<d.date)Text(tr("Deadline missed: ","期限超過：")+deadline,color=MaterialTheme.colorScheme.error)
                                }
                            }}
                        }
                        item{Text(tr("Not assigned","未割当")+" · "+plan.deferred.size,style=MaterialTheme.typography.titleMedium)}
                        items(plan.deferred,key={it.id}){task->Column{
                            Text(task.displayTitle())
                            val deadline=DailyPlanner.deadline(task)
                            if(deadline!=null&&deadline<=start.plusDays(6))Text(tr("Needs attention · deadline ","要確認・期限 ")+deadline,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                        }}
                    }
                }
        })
}
