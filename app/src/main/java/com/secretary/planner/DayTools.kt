package com.secretary.planner

import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

internal val LocalTaskTools=staticCompositionLocalOf<(Task,LocalDate)->Unit>{{_,_->}}
internal fun Task.summary()=listOfNotNull(if(unscheduled)"Inbox" else date.toString(),time?.toString(),minutesLabel(minutes),extra.tags.ifBlank{null}).joinToString(" · ")

@Composable internal fun TaskTools(t:Task,day:LocalDate,tasks:List<Task>,close:()->Unit,apply:(List<Task>)->Unit,
    copy:(Task)->Unit,one:(Task)->Unit){
    val c=LocalContext.current
    val p=DeviceFeatures.prefs(c)
    val now=LocalDateTime.now().withSecond(0).withNano(0)
    val today=now.toLocalDate()
    val open=!t.isDone(day)
    ToolPanel(t.title,close){
        Text(t.summary())
        if(open){
            Text("Postpone",style=MaterialTheme.typography.titleMedium)
            val anchor=maxOf(now,if(t.unscheduled)now else day.atTime(t.time?:LocalTime.MIN))
            Strip {
                listOf("+15 min" to anchor.plusMinutes(15),"+1 hour" to anchor.plusHours(1),
                    "Tonight" to today.atTime(20,0),"Tomorrow" to today.plusDays(1).atTime(t.time?:LocalTime.of(9,0)),
                    "Next week" to maxOf(today,day).plusWeeks(1).atTime(t.time?:LocalTime.of(9,0))).forEach{(label,target)->
                    if(target>now && target>=anchor)MotionOutlinedButton({apply(t.postpone(day,target))}){Text(label)}
                }
            }
            if(t.repeat!=Repeat.NONE)MotionOutlinedButton({one(t)}){Text("Edit only this occurrence")}
            if(t.extra.moves>=3)Text("Postponed ${t.extra.moves} times. Try a five-minute start or split it into steps.")
            Text("Find free time · next 7 days",style=MaterialTheme.typography.titleMedium)
            val busy=rememberBusy(today,7)
            val slots=if(busy==null)emptyList()else findSlots((tasks+busy).filterNot{it.id==t.id&&it.repeat==Repeat.NONE},now,WeeklyPlanner.minutes(t)+2*t.extra.buffer,
                p.getInt("workingStart",8),p.getInt("workingEnd",22))
            if(busy==null)Text("Checking availability. If unavailable, review calendar access.")else if(slots.isEmpty())Text("No available window during working hours.")
            slots.forEach{free->
                val start=free.plusMinutes(t.extra.buffer.toLong())
                MotionOutlinedButton({apply(t.postpone(day,start))},Modifier.fillMaxWidth()){Text("${start.toLocalDate()} · ${start.toLocalTime()} – ${start.plusMinutes(WeeklyPlanner.minutes(t).toLong()).toLocalTime()}")}
            }
        }
        HorizontalDivider()
        Strip {
            MotionOutlinedButton({copy(t.fresh(maxOf(day,today)))}){Text("Duplicate")}
            MotionOutlinedButton({apply(listOf(t.withExtra(t.extra.copy(pinned=!t.extra.pinned))))}){Text(if(t.extra.pinned)"Unpin" else "Pin")}
            MotionOutlinedButton({apply(listOf(t.withExtra(t.extra.copy(archived=true))))}){Text(tr("Archive","アーカイブ"))}
        }
        MotionOutlinedButton({
            val begin=maxOf(day,if(t.unscheduled)today else day).atTime(t.time?:LocalTime.of(9,0)).atZone(ZoneId.systemDefault())
            val intent=Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE,t.title)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,begin.toInstant().toEpochMilli())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,begin.plusMinutes(WeeklyPlanner.minutes(t).toLong()).toInstant().toEpochMilli())
            runCatching { c.startActivity(intent) }.onFailure { Toast.makeText(c,"No calendar app installed",Toast.LENGTH_SHORT).show() }
        }){Text("Add to device or Google Calendar")}
    }
}

@Composable internal fun WeekTimeline(tasks:List<Task>,initial:LocalDate,now:LocalTime,close:()->Unit,
    edit:(Task)->Unit,move:(Task,LocalDate,LocalDateTime)->Unit){
    var start by rememberSaveable {mutableStateOf(initial)}
    var day by rememberSaveable {mutableStateOf(initial)}
    var proposed by remember{mutableStateOf<Pair<Task,LocalDateTime>?>(null)}
    val busy=rememberBusy(day,1)
    val onDay=tasksOn(tasks+busy.orEmpty(),day)
    val timed=onDay.filter{it.time!=null}
    val today=LocalDate.now()
    ToolPanel(tr("Week & timeline","週間予定と時間割"),close){
        Strip{
            MotionTextButton({start=start.minusWeeks(1);day=start}){Text(tr("← Week","← 前週"))}
            MotionTextButton({start=today;day=today}){Text(tr("Today","今日"))}
            MotionTextButton({start=start.plusWeeks(1);day=start}){Text(tr("Week →","翌週 →"))}
        }
        Strip{repeat(7){i->
            val date=start.plusDays(i.toLong())
            val items=tasksOn(tasks,date)
            MotionFilterChip(day==date,{day=date},{Text("${date.dayOfWeek.name.take(3)} ${date.dayOfMonth}\n${items.size} · ${items.sumOf{it.minutes}}m")})
        }}
        if(busy==null)Text("Calendar availability pending")
        Text(day.toString(),style=MaterialTheme.typography.titleLarge)
        onDay.filter{it.time==null}.forEach{ t->MotionTextButton({edit(t)}){Text("Any time · ${t.title}")} }
        Text("Hold a block and drag vertically to change time in 15-minute steps.",style=MaterialTheme.typography.bodySmall)
        if(timed.isEmpty())Text(tr("No timed events","時間指定の予定はありません"))
        val first=minOf(8,timed.minOfOrNull{it.time!!.hour}?:8,if(today==day)now.hour else 8)
        val last=maxOf(21,timed.maxOfOrNull{(it.time!!.toSecondOfDay()/60+WeeklyPlanner.minutes(it))/60}?:21,if(today==day)now.hour else 0).coerceAtMost(23)
        Box(Modifier.fillMaxWidth().height(((last-first+1)*60+48).dp)){
            for(h in first..last)Row(Modifier.offset(y=((h-first)*60).dp)){
                Text("%02d".format(h),Modifier.width(34.dp));HorizontalDivider()
            }
            val lanes=mutableListOf<Int>()
            val blocks=timed.sortedBy{it.time}.map{task->
                val minute=task.time!!.toSecondOfDay()/60
                val lane=lanes.indexOfFirst{it<=minute}.let{if(it<0)lanes.size else it}
                val end=minute+maxOf(45,WeeklyPlanner.minutes(task))
                if(lane==lanes.size)lanes.add(end)else lanes[lane]=end
                Triple(task,minute,lane)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start=34.dp)){
                val width=maxWidth/lanes.size.coerceAtLeast(1)
                blocks.forEach{(t,m,lane)->
                    val clash=blocks.any{(other,n,_)->other.id!=t.id && n<m+WeeklyPlanner.minutes(t)&&m<n+WeeklyPlanner.minutes(other)}
                    var drag by remember(t,day){mutableFloatStateOf(0f)}
                    val target=(m+(drag/15).roundToInt()*15).coerceIn(0,1439)
                    Surface(Modifier.offset(x=width*lane,y=(target-first*60).dp).width(width)
                        .height(maxOf(44,minOf(1440-m,WeeklyPlanner.minutes(t))).dp).padding(1.dp)
                        .pointerInput(t,day){if(t in tasks&&!t.isDone(day))detectDragGesturesAfterLongPress(
                            onDragCancel={drag=0f},onDragEnd={
                                val minute=(m+(drag/15).roundToInt()*15).coerceIn(0,1439)
                                if(minute!=m)proposed=t to day.atStartOfDay().plusMinutes(minute.toLong())
                                drag=0f
                            }){change,offset->change.consume();drag+=offset.y/density}}
                        .clickable(enabled=t in tasks){edit(t)},shape=MaterialTheme.shapes.small,
                        color=if(clash)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer){
                        Text("${DailyPlanner.label(target)} ${if(clash)"⚠ " else ""}${t.title}",Modifier.padding(5.dp),maxLines=3)
                    }
                }
            }
            if(today==day)HorizontalDivider(Modifier.offset(y=(now.hour*60+now.minute-first*60).dp),2.dp,MaterialTheme.colorScheme.primary)
        }
        if(blockConflict(timed))Text("Overlapping appointments are marked ⚠",color=MaterialTheme.colorScheme.error)
    }
    proposed?.let{(task,target)->
        AlertDialog({proposed=null},title={Text("Move to ${target.toLocalTime()}?")},text={Text(task.title)},
            confirmButton={MotionTextButton({move(task,day,target);proposed=null}){Text(tr("Move","移動"))}},
            dismissButton={MotionTextButton({proposed=null}){Text(tr("Cancel","キャンセル"))}})
    }
}
private fun blockConflict(items:List<Task>)=items.sortedBy{it.time}.zipWithNext().any{(a,b)->
    a.time!!.toSecondOfDay()+WeeklyPlanner.minutes(a)*60>b.time!!.toSecondOfDay()
}

@Composable internal fun Habits(tasks:List<Task>,day:LocalDate,close:()->Unit,update:(Task)->Unit,edit:(Task)->Unit){
    ToolPanel(tr("Habits & routines","習慣とルーティン"),close){
        val routines=tasks.filter{it.extra.routine.isNotBlank()}.groupBy{it.extra.routine}
        var activeRoutine by rememberSaveable {mutableStateOf("")}
        routines.forEach{(name,group)->
            val pending=group.filter{it.occurs(day)&&!it.isDone(day)}
            Text(name,style=MaterialTheme.typography.titleMedium)
            if(pending.isEmpty())Text("Nothing left today")
            if(pending.isNotEmpty() && activeRoutine!=name)MotionOutlinedButton({activeRoutine=name}){Text("Start routine · ${pending.size}")}
            if(activeRoutine==name && pending.isNotEmpty()){
                val t=pending.first()
                Text("Next · ${t.title}",style=MaterialTheme.typography.titleLarge)
                MotionButton({update(t.toggle(day))}){Text("Done & next")}
                MotionTextButton({activeRoutine=""}){Text("Show all")}
            }else pending.forEach{t->Row{Checkbox(false,{update(t.toggle(day))});MotionTextButton({edit(t)}){Text(t.title)}}}
        }
        val habits=tasks.filter{it.details.habit}
        if(habits.isEmpty())Text("Choose Habit in the task editor or add a routine name to any task.")
        habits.forEach{t->
            val week=day.minusDays(day.dayOfWeek.value-1L)
            val x=t.extra
            HorizontalDivider()
            MotionTextButton({edit(t)}){Text(t.title,style=MaterialTheme.typography.titleMedium)}
            val weekly=t.completed.count{it in week..day}
            val monthly=t.completed.count{it in day.withDayOfMonth(1)..day}
            Text("Week $weekly"+(if(x.weekly>0)"/${x.weekly}" else "")+" · Month $monthly"+if(x.monthly>0)"/${x.monthly}" else "")
            val range=(27L downTo 0).map{day.minusDays(it)}
            val possible=range.count{t.occurs(it)}
            val achieved=range.count{t.occurs(it)&&t.isDone(it)}
            val streak=t.streak(day)
            Text("28 days · "+(if(possible==0)"—" else "${100*achieved/possible}%") + if(t.dailyHabit())" · Streak ${streak.current} · Best ${streak.best}" else "")
            range.chunked(14).forEach{row->Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
                row.forEach{d->Box(Modifier.weight(1f).height(16.dp).background(when{
                    t.isDone(d)->MaterialTheme.colorScheme.primary
                    t.occurs(d)->MaterialTheme.colorScheme.surfaceVariant
                    else->Color.Transparent
                },MaterialTheme.shapes.extraSmall))}
            }}
            if(t.occurs(day)){
                val n=if(t.isDone(day))x.target else (x.progress[day.toString()]?:0).coerceAtMost(x.target)
                var amount by rememberSaveable(t.id,day){mutableStateOf("1")}
                Strip{
                    Text("$n / ${x.target} ${x.unit}")
                    MotionOutlinedButton({update(t.withCount(day,n-(amount.toIntOrNull()?:1)))}){Text("−")}
                    OutlinedTextField(amount,{amount=it.filter(Char::isDigit).take(5)},Modifier.width(82.dp),singleLine=true)
                    MotionButton({update(t.withCount(day,n+(amount.toIntOrNull()?:1)))}){Text("+")}
                }
            }
        }
    }
}

@Composable internal fun Organize(state:State,day:LocalDate,initial:String,close:()->Unit,save:(State)->Unit,edit:(Task)->Unit){
    var filter by rememberSaveable{mutableStateOf(initial)}
    var ids by remember{mutableStateOf(emptySet<String>())}
    var category by remember{mutableStateOf(false)}
    var date by remember{mutableStateOf(false)}
    val all=state.tasks.filter{it.isActionable()}
    val rows=all.filter{when(filter){
        "Archive"->it.extra.archived
        "Inbox"->!it.extra.archived&&it.unscheduled&&!libraryCompleted(it)
        "Waiting"->!it.extra.archived&&it.blocked(all)
        "Deadlines"->!it.extra.archived&&DailyPlanner.deadline(it)!=null&&!libraryCompleted(it)&&!it.skippedOneOff()
        else->!it.extra.archived
    }}.let{if(filter=="Deadlines")it.sortedBy(DailyPlanner::deadline)else it}
    fun apply(transform:(Task)->Task){
        save(state.copy(tasks=state.tasks.map{if(it.id in ids)transform(it)else it}));ids=emptySet()
    }
    ToolPanel(if(initial=="Trash")tr("Trash","ゴミ箱") else tr("Organize","整理"),close){
        Strip{listOf("Inbox","All","Waiting","Deadlines","Archive","Trash").forEach{label->
            MotionFilterChip(filter==label,{filter=label;ids=emptySet()},{Text(label)})
        }}
        when(filter){
            "Trash"->{
                Text("Deleted items are recoverable for 30 days. Synced items return as new copies.")
                state.trash.filter{it.removed>day.minusDays(30)}.asReversed().forEach{item->
                    Row {Text("${item.task.title}\n${item.removed}",Modifier.weight(1f));MotionTextButton({save(state.restoreItem(item))}){Text(tr("Restore","復元"))}}
                }
            }
            else->{
                if(ids.isNotEmpty())Strip{
                    Text("${ids.size} selected")
                    MotionOutlinedButton({date=true}){Text("Move one-offs")}
                    MotionOutlinedButton({category=true}){Text("Category")}
                    MotionOutlinedButton({apply{it.withExtra(it.extra.copy(archived=filter!="Archive"))}}){Text(if(filter=="Archive")"Restore" else "Archive")}
                    MotionTextButton({ids=emptySet()}){Text("Clear")}
                }
                if(rows.isEmpty())Text(tr("Nothing here","項目がありません"))
                if(filter=="All")Text("Hold a handle and drag up or down to reorder tasks of the same priority and time.")
                rows.forEachIndexed{index,t->
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        if(filter=="All")Text(" ☰ ",Modifier.pointerInput(rows,t.id){
                            var delta=0f
                            detectDragGesturesAfterLongPress(onDragStart={delta=0f},onDragEnd={
                                val target=(index+(delta/56.dp.toPx()).roundToInt()).coerceIn(rows.indices)
                                if(target!=index){
                                    val ordered=rows.toMutableList().apply{add(target,removeAt(index))}.iterator()
                                    save(state.copy(tasks=state.tasks.map{if(it.isActionable()&&!it.extra.archived)ordered.next()else it}))
                                }
                            }){event,offset->event.consume();delta+=offset.y}
                        }.padding(vertical=12.dp))
                        Checkbox(t.id in ids,{ids=if(it)ids+t.id else ids-t.id})
                        Column(Modifier.weight(1f).clickable{edit(t)}){
                            Text(t.title)
                            val due=DailyPlanner.deadline(t)
                            Text(if(due==null)t.summary() else "Due $due · ${ChronoUnit.DAYS.between(day,due)} days",
                                style=MaterialTheme.typography.bodySmall)
                        }
                        if(filter=="Archive")MotionTextButton({save(state.copy(tasks=state.tasks.map{if(it==t)t.withExtra(t.extra.copy(archived=false))else it}))}){Text(tr("Restore","復元"))}
                    }
                }
            }
        }
    }
    if(date)ScheduleDatePicker(day,{date=false}){target->
        apply{if(it.repeat==Repeat.NONE&&!libraryCompleted(it))it.copy(date=target,unscheduled=false)else it};date=false
    }
    if(category)ToolPanel("Category",{category=false}){
        val p=DeviceFeatures.prefs(LocalContext.current)
        state.taskOptions(p).filterNot{it.hidden}.forEach{option->
            MotionTextButton({apply{it.copy(area=option.area,details=it.details.copy(category=option.custom))};category=false}){Text(option.label())}
        }
    }
}

@Composable internal fun ReviewDay(tasks:List<Task>,records:List<ActivityEntry>,day:LocalDate,close:()->Unit,plan:()->Unit,edit:(Task)->Unit){
    val week=records.filter{it.day in day.minusDays(6)..day}
    val today=tasksOn(tasks,day)
    ToolPanel(tr("Daily review","一日の振り返り"),close){
        Text("${today.count{it.isDone(day)}} of ${today.size} done · ${today.filterNot{it.isDone(day)}.sumOf{it.minutes}} min left")
        MotionButton(plan){Text(tr("Prepare tomorrow","明日の準備"))}
        Text("Needs attention",style=MaterialTheme.typography.titleMedium)
        tasks.filter{!libraryCompleted(it)&&!it.skippedOneOff()&&(it.extra.moves>=3||DailyPlanner.deadline(it)?.let{d->d<=day.plusDays(2)}==true||
            it.overdueOn(day)!=null)}.forEach{task->
            MotionTextButton({edit(task)}){Text(task.title+" · "+(if(task.extra.moves>=3)"Try a smaller first step" else DailyPlanner.deadline(task)?.toString()?:"Overdue"))}
        }
        Text("Last 7 days · recorded time",style=MaterialTheme.typography.titleMedium)
        val byId=tasks.associateBy{it.id}
        Area.entries.forEach{area->
            val actual=week.filter{(it.area?:byId[it.taskId]?.area?:if(it.kind.work)Area.OTHER else Area.REST)==area}.sumOf{it.minutes}
            Text("${area.display()} · $actual min")
            LinearProgressIndicator(progress={actual.toFloat()/week.sumOf{it.minutes}.coerceAtLeast(1)},modifier=Modifier.fillMaxWidth())
        }
        Text("Estimate / recorded focus",style=MaterialTheme.typography.titleMedium)
        week.filter{it.kind.focus}.groupBy{it.taskId to it.day}.forEach{(key,entries)->
            byId[key.first]?.let{Text("${it.title} · ${it.minutes} / ${entries.sumOf{e->e.minutes}} min")}
        }
    }
}
