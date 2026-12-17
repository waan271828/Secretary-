package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal data class PlanSlot(val task:Task,val start:Int,val minutes:Int)
internal data class DailyPlan(val day:LocalDate,val slots:List<PlanSlot>,val deferred:List<Task>,val snapshot:List<Task>,val workLimit:Int,val fixedWork:Int,val estimatedCount:Int=0,val goalAware:Boolean=false,val goalSnapshot:List<Goal> = emptyList(),val fixedTasks:List<Task> = emptyList(),val checkinSnapshot:Checkin?=null)
internal object DailyPlanner{
    private fun time(t:LocalTime)=t.hour*60+t.minute
    private fun at(n:Int)=LocalTime.of(n/60,n%60)
    private fun duration(t:Task)=t.minutes.takeIf{it>0}?:30
    fun workLimit(budget:Int,energy:Int)=budget.coerceIn(30,720)*when(energy){in 1..3->50;in 4..5->75;else->100}/100
    fun deadline(t:Task):LocalDate?{
        val value=t.extra.deadline.ifBlank { t.source["Дедлайн"].orEmpty() }?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching{LocalDate.parse(value)}.getOrNull()?:runCatching{LocalDate.parse(value,sheetDate)}.getOrNull()
    }
    private val sheetDate = DateTimeFormatter.ofPattern("d.M.uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)
    // Goals break ties only after deadline and explicit priority.
    fun goalNeed(state:State,day:LocalDate):Map<Area,Double> =
        state.goals.filter{!it.archived&&it.kind==GoalKind.TIME&&it.taskIds.isEmpty()&&it.start<=day&&it.target>0&&it.area!=Area.REST}.groupBy{it.area}.mapValues{(_,goals)->
            goals.maxOf{g->(1.0-completedMinutes(state.tasks,g.start,day,g.area).toDouble()/g.target).coerceIn(0.0,1.0)}
        }
    fun create(state:State,day:LocalDate,start:Int,end:Int,budget:Int,energy:Int,goalAware:Boolean=false,protectedIds:Set<String> = emptySet(),calendar:List<Task> = emptyList()):DailyPlan{
        val tasks=state.tasks.filter{it.isActionable()&&!it.reminder}
        val fixed=(tasks+calendar).filter{it.occurs(day)&&!it.isDone(day)&&(it.time!=null||it.repeat!=Repeat.NONE||it.area==Area.REST||it.id in protectedIds)}
        val occupied=fixed.filter{it.time!=null}.map{val a=time(it.time!!);(a-it.extra.buffer) until (a+duration(it)+it.extra.buffer).coerceAtMost(1440)}.toMutableList()
        val fixedWork=fixed.filter{it.area!=Area.REST}.sumOf{duration(it)}
        val limit=workLimit(budget,energy)
        var remaining=(limit-fixedWork).coerceAtLeast(0)
        val need=if(goalAware)GoalProjects.needByTask(state,day)else emptyMap()
        val candidates=tasks.filter{it.suggestible()&&!it.blocked(tasks)&&it.id !in protectedIds&&it.repeat==Repeat.NONE&&it.area!=Area.REST&&!it.isDone(it.date)&&!it.isDone(day)&&it.planningStart(day)<=day&&(it.unscheduled||(it.time==null&&it.occurs(it.date)))}
            .sortedWith(compareBy<Task>{deadline(it)?:LocalDate.MAX}.thenBy{it.effortPenalty(state.checkins.find{c->c.date==day})}.thenByDescending{it.priority}.thenByDescending{need[it.id]?:0.0}.thenBy{if(it.unscheduled)LocalDate.MAX else it.date}.thenBy{it.id})
        val slots=mutableListOf<PlanSlot>()
        val deferred=mutableListOf<Task>()
        var cursor=start.coerceIn(0,1439)
        val workSinceBreak=mutableListOf<Task>()
        fun find(duration:Int,from:Int):Int?{
            var pos=from
            while(pos+duration<=end.coerceIn(0,1440)){
                val collision=occupied.filter{pos<it.last+1&&pos+duration>it.first}.maxByOrNull{it.last}
                if(collision==null)return pos
                pos=collision.last+1
            }
            return null
        }
        for(task in candidates){
            val duration=task.minutes.takeIf{it>0}?:30
            val rest=if(AgendaBreak.dueBefore(workSinceBreak,task)){
                if(energy<=5||workSinceBreak.any{it.planningEffort()==3})20 else 10
            }else 0
            val restAt=if(rest>0)find(rest,cursor)else cursor
            val pos=restAt?.let{find(duration+task.extra.buffer*2,it+rest)?.plus(task.extra.buffer)}
            if(duration>remaining||pos==null){deferred.add(task);continue}
            if(rest>0)workSinceBreak.clear()
            slots.add(PlanSlot(task,pos,duration));cursor=pos+duration+task.extra.buffer;remaining-=duration
            workSinceBreak.add(task)
        }
        return DailyPlan(day,slots,deferred,state.tasks,limit,fixedWork,fixed.count{it.area!=Area.REST&&it.minutes==0}+slots.count{it.task.minutes==0},goalAware,state.goals,fixed,state.checkins.find{it.date==day})
    }
    fun apply(state:State,plan:DailyPlan):State?{
        if(state.tasks!=plan.snapshot||(plan.goalAware&&state.goals!=plan.goalSnapshot)||state.checkins.find{it.date==plan.day}!=plan.checkinSnapshot)return null
        val changes=plan.slots.associate{slot->
            slot.task.id to slot.task.copy(date=plan.day,time=at(slot.start),minutes=slot.minutes,unscheduled=false)
        }
        return state.copy(tasks=state.tasks.map{changes[it.id]?:it})
    }
    fun label(n:Int)=String.format(java.util.Locale.ROOT,"%02d:%02d",n/60,n%60)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun DailyPlanDialog(state:State,day:LocalDate,dismiss:()->Unit,apply:(DailyPlan)->Unit,openWeek:()->Unit={},protectedIds:Set<String> = emptySet(),saveCheck:(Checkin)->Boolean={false},keepSchedule:()->Unit=dismiss){
    val now=LocalTime.now()
    val settingsContext=androidx.compose.ui.platform.LocalContext.current
    val settings=DeviceFeatures.prefs(settingsContext)
    val from=settings.getInt("workingStart",8)*60
    val startDefault=if(day==LocalDate.now())maxOf(from,((now.hour*60+now.minute+14)/15)*15).coerceAtMost(1439)else from
    var start by remember{mutableStateOf(DailyPlanner.label(startDefault))}
    var end by remember{mutableStateOf(DailyPlanner.label(settings.getInt("workingEnd",22)*60))}
    var budget by remember{mutableFloatStateOf(240f)}
    val check=state.checkins.find{it.date==day}
    var energy by remember(day){mutableFloatStateOf((check?.capacity()?:6).toFloat())}
    var checkExpanded by androidx.compose.runtime.saveable.rememberSaveable(day){mutableStateOf(check==null && day==LocalDate.now())}
    var preview by remember{mutableStateOf<DailyPlan?>(null)}
    var showDeferred by remember{mutableStateOf(true)}
    var goalAware by remember{mutableStateOf(true)}
    fun parse(value:String)=if(value=="24:00")1440 else runCatching{LocalTime.parse(value)}.getOrNull()?.let{it.hour*60+it.minute}
    val a=parse(start);val b=parse(end)
    val busy=rememberBusy(day,1)
    val canPlan=busy!=null&&day>=LocalDate.now()&&a!=null&&b!=null&&a<b
    val current=preview
    val fixed=remember(state.tasks,day,protectedIds){DailyPlanner.create(state,day,0,1440,30,10,protectedIds=protectedIds).fixedWork}
    fun generate(){if(canPlan){preview=DailyPlanner.create(state,day,a,b,budget.toInt(),energy.toInt(),goalAware,protectedIds,busy.orEmpty());showDeferred=true}}
    PlannerScreen(
        onBack={if(preview!=null)preview=null else dismiss()},
        title={Column{Text(tr("Daily routine","毎日のルーティン"),style=MaterialTheme.typography.titleMedium,maxLines=2);Text(day.toString(),style=MaterialTheme.typography.bodySmall)}},
        action={
            if(current==null)MotionButton(onClick={generate()},enabled=canPlan){Text(tr("Preview","プレビュー"))}
            else MotionButton(onClick={apply(current)}){Text(tr("Apply plan","計画を適用"))}
        },
        content={
                if(current==null)LazyColumn(Modifier.fillMaxSize().secretaryArrival(direction=-1),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=16.dp,bottom=36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                  if(day==LocalDate.now())item{
                    Column(Modifier.fillMaxWidth().lightPool()){
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                            val sleep=remember(day){SleepJournal.read(settingsContext)}
                            if(sleep.wake>0 && sleep.wake.local().toLocalDate()==day){
                                Dawn(56)
                                Text(tr("Good morning","おはようございます"),style=MaterialTheme.typography.headlineMedium)
                                Text(tr("Wake time","起床")+" · "+sleep.wake.clockLabel()+
                                    (sleep.suggestion(day)?.let{"   ·   "+sleepLength(sleep.total(day))} ?: ""),
                                    color=MaterialTheme.colorScheme.primary)
                            }
                            Text(tr("1. Check-in","1. 振り返り"),style=MaterialTheme.typography.titleLarge)
                            Text(if(check==null)tr("Record how you feel to personalize today's workload.","今日の状態を記録して作業量を調整します。")else tr("Check-in saved","振り返りを保存しました"),style=MaterialTheme.typography.bodyMedium)
                            if(checkExpanded)CheckinFields(day,check){c->
                                val saved=saveCheck(c)
                                if(saved){energy=c.capacity().toFloat();checkExpanded=false}
                                saved
                            }else MotionOutlinedButton(onClick={checkExpanded=true},modifier=Modifier.fillMaxWidth()){Text(if(check==null)tr("Check-in","振り返り")else tr("Edit check-in","振り返りを編集"))}
                        }
                    }
                  }
                  item{Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                    if(day==LocalDate.now())Text(tr("2. Plan your day","2. 一日の計画"),style=MaterialTheme.typography.titleLarge)
                    MotionOutlinedButton(onClick=keepSchedule,modifier=Modifier.fillMaxWidth()){Text(tr("Keep schedule","予定を維持"))}
                    if(busy==null)Text("Checking device calendars. If unavailable, retry or disable calendars in Planning & focus.")
                    else if(busy.isNotEmpty())Text("Reserved ${busy.size} calendar events")
                    Text(tr("Build a realistic schedule","無理のない予定を作成"),style=MaterialTheme.typography.headlineSmall)
                    if(day<LocalDate.now())Text(tr("Past days cannot be automatically replanned. Use Adaptive week to plan from today.","過去の日は自動計画できません。週間計画は今日から作成できます。"),color=MaterialTheme.colorScheme.error)
                    MotionOutlinedButton(onClick=openWeek,modifier=Modifier.fillMaxWidth()){Text(tr("Adaptive week · 1–2 priorities per day","週間計画・毎日1〜2件の優先事項"))}
                    Text(tr("Existing timed and recurring tasks stay in place. Flexible one-off tasks are ranked by deadline and priority.","時刻指定と繰り返しタスクを維持し、単発タスクを期限と優先度で並べます。"))
                  }}
                  item{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        OutlinedTextField(start,{start=it.take(5)},label={Text(tr("Start (HH:mm)","開始"))},modifier=Modifier.weight(1f),singleLine=true)
                        OutlinedTextField(end,{end=it.take(5)},label={Text(tr("End (HH:mm)","終了"))},modifier=Modifier.weight(1f),singleLine=true)
                    }
                  }
                  item{Column{
                    Text(tr("Base work budget","基本作業時間")+": "+minutesLabel(budget.toInt()),style=MaterialTheme.typography.titleMedium)
                    TouchSlider(budget,{budget=it},valueRange=60f..720f,steps=21)
                  }}
                  item{Column{
                    Text(tr("Energy","活力")+": "+energy.toInt()+"/10",style=MaterialTheme.typography.titleMedium)
                    TouchSlider(energy,{energy=it},valueRange=1f..10f,steps=8)
                  }}
                  item{
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Text(tr("Goal-aware planning","目標を考慮した計画"),style=MaterialTheme.typography.titleMedium)
                            Text(tr("Prefer unfinished goal areas when deadlines and priorities are equal.","期限と優先度が同じ場合に未達成の目標分野を優先します。"),style=MaterialTheme.typography.bodySmall)
                        }
                        TouchSwitch(goalAware,{goalAware=it})
                    }
                  }
                  item{
                    val limit=DailyPlanner.workLimit(budget.toInt(),energy.toInt())
                    Card(Modifier.fillMaxWidth()){
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text(tr("Adjusted work limit","調整後の作業上限")+": "+minutesLabel(limit))
                            Text(tr("Protected work","固定作業")+": "+minutesLabel(fixed))
                            Text(tr("Available for more tasks","追加できる作業")+": "+minutesLabel((limit-fixed).coerceAtLeast(0)),style=MaterialTheme.typography.titleMedium)
                            if(fixed>=limit)Text(tr("Existing work already fills the budget. You can still preview and confirm your current schedule.","現在の予定が上限に達しています。プレビューして現在の予定を確定できます。"),color=MaterialTheme.colorScheme.error)
                            Text(tr("Tasks without a duration are estimated at 30 minutes.","所要時間がないタスクは30分と推定します。"),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                  }
                }else LazyColumn(Modifier.fillMaxSize().secretaryArrival(direction=1),contentPadding=PaddingValues(start=20.dp,end=20.dp,top=16.dp,bottom=36.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    item{
                        val count=current.slots.size
                        Text(if(count>0)tr("Ready to apply","適用できます")else tr("Ready to confirm","確認できます"),style=MaterialTheme.typography.headlineSmall)
                        Text(if(count>0)tr("Tap Apply plan at the top to save these proposed times to your calendar. Your protected tasks will stay unchanged.","上部の「計画を適用」を押すと、提案された時刻がカレンダーに保存されます。固定タスクは変更されません。")else tr("No additional tasks fit. Apply plan to confirm your existing schedule and finish planning without moving tasks.","追加できるタスクがありません。計画を適用すると、タスクを移動せず現在の予定を確定できます。"),style=MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            MotionOutlinedButton(onClick={preview=null}){Text(tr("Adjust settings","設定を調整"))}
                        }
                        Card(Modifier.fillMaxWidth()){
                            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                Text(tr("Work limit","作業上限")+": "+minutesLabel(current.workLimit))
                                Text(tr("Existing unfinished work","未完了の予定作業")+": "+minutesLabel(current.fixedWork))
                                Text(tr("New work","追加作業")+": "+minutesLabel(current.slots.sumOf{it.minutes}))
                                Text(tr("Tasks to schedule","計画するタスク")+": "+current.slots.size)
                                if(current.estimatedCount>0)Text(tr("Estimated tasks (30 min each): ","30分と推定したタスク：")+current.estimatedCount,style=MaterialTheme.typography.bodySmall)
                                if(count==0)Text(when{
                                    current.deferred.isEmpty()->tr("No eligible flexible tasks. Timed tasks, recurring tasks, reminders, completed tasks, and active focus tasks are not moved.","対象の柔軟なタスクがありません。時刻指定、繰り返し、通知、完了済み、集中中のタスクは移動しません。")
                                    current.fixedWork>=current.workLimit->tr("Protected work already uses the entire work budget. Applying this plan will keep those tasks and add no more work.","固定作業が作業上限に達しています。適用しても作業は追加されず、現在の予定が維持されます。")
                                    else->tr("Flexible tasks exist, but none fit the remaining time window and work budget.","柔軟なタスクはありますが、残り時間と作業上限に収まるものがありません。")
                                },color=MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    item{Text(tr("Protected tasks · unchanged","固定タスク・変更なし")+" ("+current.fixedTasks.size+")",style=MaterialTheme.typography.titleMedium)}
                    items(current.fixedTasks,key={"fixed:"+it.id}){task->Text((task.time?.toString()?.plus(" · ")?:"")+task.displayTitle()+" · "+minutesLabel(task.minutes.takeIf{it>0}?:30),style=MaterialTheme.typography.bodyMedium)}
                    item{Text(tr("Proposed additions","追加提案")+" ("+current.slots.size+")",style=MaterialTheme.typography.titleMedium)}
                    items(current.slots,key={"new:"+it.task.id}){slot->
                        ElevatedCard(Modifier.fillMaxWidth()){
                            Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                                Text(DailyPlanner.label(slot.start)+"\n"+DailyPlanner.label(slot.start+slot.minutes),color=MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)){Text(slot.task.displayTitle(),style=MaterialTheme.typography.titleMedium);Text(minutesLabel(slot.minutes)+(if(slot.task.minutes==0)tr(" · estimated"," · 推定")else ""),style=MaterialTheme.typography.bodySmall);if(current.goalAware&&state.goals.any{g->g.start<=day&&GoalProjects.matches(g,slot.task)&&!GoalProjects.progress(g,state.tasks,day).complete})Text(tr("Advances an unfinished goal area","未達成の目標分野"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)}
                            }
                        }
                    }
                    item{
                        MotionOutlinedButton(onClick={showDeferred=!showDeferred},modifier=Modifier.fillMaxWidth()){Text(tr("Not scheduled","未計画")+" · "+current.deferred.size);Spacer(Modifier.weight(1f));Icon(Icons.Default.ExpandMore,null,Modifier.disclosure(showDeferred))}
                        Text(tr("Unscheduled tasks remain in their original positions. Nothing is deleted.","未計画タスクは元の位置に残ります。削除されません。"),style=MaterialTheme.typography.bodySmall)
                    }
                    if(showDeferred)items(current.deferred,key={"deferred:"+it.id}){task->Column(rowMotion()){Text(task.displayTitle(),style=MaterialTheme.typography.bodyMedium);Text(minutesLabel(task.minutes.takeIf{it>0}?:30)+" · "+tr("Does not fit the remaining time or work budget","残り時間または作業上限に収まりません"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
                }
        })
}
