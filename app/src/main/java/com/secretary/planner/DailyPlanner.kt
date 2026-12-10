package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal data class PlanSlot(val task:Task?,val start:Int,val minutes:Int)
internal data class DailyPlan(val day:LocalDate,val slots:List<PlanSlot>,val deferred:List<Task>,val snapshot:List<Task>,val workLimit:Int,val fixedWork:Int)
internal object DailyPlanner{
    private fun time(t:LocalTime)=t.hour*60+t.minute
    private fun at(n:Int)=LocalTime.of(n/60,n%60)
    fun deadline(t:Task):LocalDate?{
        val value=t.source["Дедлайн"].orEmpty()
        return runCatching{LocalDate.parse(value)}.getOrNull()?:runCatching{LocalDate.parse(value,DateTimeFormatter.ofPattern("dd.MM.yyyy"))}.getOrNull()
    }
    fun create(state:State,day:LocalDate,start:Int,end:Int,budget:Int,energy:Int):DailyPlan{
        val tasks=state.tasks.filter{it.isActionable()}
        val fixed=tasks.filter{it.occurs(day)&&!it.isDone(day)&&(it.time!=null||it.repeat!=Repeat.NONE||it.area==Area.REST)}
        val occupied=fixed.filter{it.time!=null}.map{val a=time(it.time!!);a until (a+it.minutes.coerceAtLeast(30)).coerceAtMost(1440)}.toMutableList()
        val fixedWork=fixed.filter{it.area!=Area.REST}.sumOf{it.minutes.coerceAtLeast(30)}
        val limit=budget.coerceIn(30,720)*when(energy){in 1..3->50;in 4..5->75;else->100}/100
        var remaining=(limit-fixedWork).coerceAtLeast(0)
        val candidates=tasks.filter{it.repeat==Repeat.NONE&&it.area!=Area.REST&&!it.isDone(it.date)&&!it.isDone(day)&&(it.unscheduled||(!it.unscheduled&&it.date<day)||it.date==day&&it.time==null)}
            .sortedWith(compareBy<Task>{deadline(it)?:LocalDate.MAX}.thenByDescending{it.priority}.thenBy{if(it.unscheduled)LocalDate.MAX else it.date}.thenBy{it.id})
        val slots=mutableListOf<PlanSlot>()
        val deferred=mutableListOf<Task>()
        var cursor=start.coerceIn(0,1439)
        var workSinceBreak=0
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
            val rest=if(workSinceBreak>=60)if(energy<=5)20 else 10 else 0
            val restAt=if(rest>0)find(rest,cursor)else cursor
            val pos=restAt?.let{find(duration,it+rest)}
            if(duration>remaining||pos==null){deferred.add(task);continue}
            if(rest>0&&restAt!=null){slots.add(PlanSlot(null,restAt,rest));workSinceBreak=0}
            slots.add(PlanSlot(task,pos,duration));cursor=pos+duration;remaining-=duration;workSinceBreak+=duration
        }
        return DailyPlan(day,slots,deferred,state.tasks,limit,fixedWork)
    }
    fun apply(state:State,plan:DailyPlan):State?{
        if(state.tasks!=plan.snapshot)return null
        val changes=plan.slots.mapNotNull{s->s.task?.let{it.id to it.copy(date=plan.day,time=at(s.start),minutes=s.minutes,unscheduled=false)}}.toMap()
        val rest=plan.slots.filter{it.task==null}.map{Task(title="休憩",english="Rest",date=plan.day,time=at(it.start),minutes=it.minutes,area=Area.REST)}
        return state.copy(tasks=state.tasks.map{changes[it.id]?:it}+rest)
    }
    fun label(n:Int)=String.format(java.util.Locale.ROOT,"%02d:%02d",n/60,n%60)
}
@Composable internal fun DailyPlanDialog(state:State,day:LocalDate,dismiss:()->Unit,apply:(DailyPlan)->Unit){
    val now=LocalTime.now()
    val startDefault=if(day==LocalDate.now())maxOf(8*60,((now.hour*60+now.minute+14)/15)*15).coerceAtMost(1439)else 8*60
    var start by remember{mutableStateOf(DailyPlanner.label(startDefault))}
    var end by remember{mutableStateOf("22:00")}
    var budget by remember{mutableFloatStateOf(240f)}
    val check=state.checkins.find{it.date==day}
    var energy by remember{mutableFloatStateOf((check?.energy?:6).toFloat())}
    var preview by remember{mutableStateOf<DailyPlan?>(null)}
    fun parse(value:String)=runCatching{LocalTime.parse(value)}.getOrNull()?.let{it.hour*60+it.minute}
    val a=parse(start);val b=parse(end)
    AlertDialog(onDismissRequest=dismiss,title={Text(tr("Plan my day","今日の計画を作成")+" · "+day)},text={
        val plan=preview
        if(plan==null)Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Keep existing timed appointments and repeating tasks. Schedule only flexible, overdue and undated one-off tasks.","時刻指定・繰り返しタスクは維持します。未設定・期限超過・単発タスクを計画します。"),style=MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(start,{start=it.take(5)},label={Text(tr("Start","開始"))},modifier=Modifier.weight(1f),singleLine=true)
                OutlinedTextField(end,{end=it.take(5)},label={Text(tr("End","終了"))},modifier=Modifier.weight(1f),singleLine=true)
            }
            Text(tr("Work budget","作業時間の上限")+": "+minutesLabel(budget.toInt()))
            Slider(budget,{budget=it},valueRange=60f..480f,steps=13)
            Text(tr("Energy","活力")+": "+energy.toInt()+"/10")
            Slider(energy,{energy=it},valueRange=1f..10f,steps=8)
        }else LazyColumn(Modifier.heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item{Text(tr("Proposed additions","追加する計画"),style=MaterialTheme.typography.titleMedium);Text(tr("Work limit","作業上限")+": "+minutesLabel(plan.workLimit)+" · "+tr("Already scheduled","予定済み")+": "+minutesLabel(plan.fixedWork),style=MaterialTheme.typography.bodySmall)}
            items(plan.slots){slot->Text(DailyPlanner.label(slot.start)+"–"+DailyPlanner.label(slot.start+slot.minutes)+"  "+(slot.task?.displayTitle()?:tr("Rest","休憩")))}
            item{Text(tr("Not scheduled","未計画")+": "+plan.deferred.size,style=MaterialTheme.typography.titleSmall);Text(tr("Nothing is removed. Unscheduled tasks remain in the backlog.","タスクは削除されません。未計画のタスクは残ります。"),style=MaterialTheme.typography.bodySmall)}
            items(plan.deferred.take(10)){Text(it.displayTitle(),style=MaterialTheme.typography.bodySmall)}
        }
    },confirmButton={TextButton(enabled=if(preview==null)a!=null&&b!=null&&a<b else preview?.slots?.isNotEmpty()==true,onClick={val current=preview;if(current==null&&a!=null&&b!=null)preview=DailyPlanner.create(state,day,a,b,budget.toInt(),energy.toInt())else if(current!=null)apply(current)}){Text(if(preview==null)tr("Preview","プレビュー")else tr("Apply plan","計画を適用"))}},dismissButton={TextButton(onClick={if(preview!=null)preview=null else dismiss()}){Text(if(preview!=null)tr("Back","戻る")else tr("Cancel","キャンセル"))}})
}
