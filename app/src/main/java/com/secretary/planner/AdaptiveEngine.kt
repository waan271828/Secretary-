package com.secretary.planner
import java.time.LocalDate
import java.time.LocalTime

internal enum class LoadLevel { UNKNOWN, LIGHT, MODERATE, HIGH }
internal data class LoadEstimate(val level:LoadLevel,val budget:Int,val worked:Int,val remaining:Int,val sampleDays:Int,val reasons:List<String>)
internal data class AdaptivePlan(val priorities:List<String>,val moves:Map<String,LocalDate>,val protected:Set<String>,val snapshot:State)
internal data class FocusPattern(val sessions:Int,val extended:Int,val longest:Int,val days:Int,val area:Area?,val checkCount:Int,val concentration:Double?)

/** Recorded workload estimates, not medical or psychological measurements. */
internal object AdaptiveEngine {
    fun estimate(state:State,day:LocalDate,records:List<ActivityEntry>,legacyFocus:Int=0,activeMinutes:Int=0):LoadEstimate {
        val today=records.filter{it.day==day}
        val history=records.filter{it.day<day&&it.day>=day.minusDays(28)&&it.kind.work}.groupBy{it.day}.values.map{it.sumOf{e->e.minutes}}.sorted()
        val baseline=if(history.size>=5)history[history.size/2].coerceIn(150,480)else 300
        val check=state.checkins.find{it.date==day}
        val energy=check?.capacity()?:6
        val budget=DailyPlanner.workLimit(baseline,if(check!=null&&check.sleep<6)minOf(energy,4)else energy)
        val work=maxOf(legacyFocus,today.filter{it.kind.focus}.sumOf{it.minutes})+today.filter{it.kind==ActivityKind.MANUAL_WORK}.sumOf{it.minutes}+activeMinutes.coerceAtLeast(0)
        val timed=today.filter{it.endedAt>0&&!it.kind.manual}
        val lastRest=timed.filter{it.kind==ActivityKind.BREAK&&it.minutes>=15}.maxOfOrNull{it.endedAt}?:0L
        val sinceRest=timed.filter{it.kind.focus&&it.endedAt>lastRest}.sumOf{it.minutes}+activeMinutes.coerceAtLeast(0)
        val reasons=buildList{
            if(check!=null&&check.energy<=4)add("energy")
            if(check!=null&&check.sleep<6)add("sleep")
            if(check?.concentration?.let{it<=4}==true)add("concentration")
            if(check!=null && check.motivation<=3)add("motivation")
            if(check!=null && check.stress>=8)add("stress")
            if(work>=budget)add("budget")
            if(sinceRest>=120)add("session")
        }
        val level=when{
            work>=budget||energy<=3||check?.sleep?.let{it<5}==true||sinceRest>=150->LoadLevel.HIGH
            reasons.isNotEmpty()||work>=budget*3/4->LoadLevel.MODERATE
            check==null&&today.isEmpty()&&activeMinutes==0&&legacyFocus==0->LoadLevel.UNKNOWN
            else->LoadLevel.LIGHT
        }
        return LoadEstimate(level,budget,work,(budget-work).coerceAtLeast(0),history.size,reasons)
    }
    private fun open(t:Task,d:LocalDate)=t.isActionable()&&!t.reminder&&t.area!=Area.REST&&t.occurs(d)&&!t.isDone(d)
    private fun flexible(t:Task,d:LocalDate)=open(t,d)&&t.repeat==Repeat.NONE&&t.time==null&&t.completed.isEmpty()
    fun plan(state:State,day:LocalDate,now:LocalTime,load:LoadEstimate,preferred:List<String>,active:Set<String>,tracked:Map<String,Int> = emptyMap()):AdaptivePlan{
        val pending=state.tasks.filter{open(it,day)}
        val need=GoalProjects.needByTask(state,day)
        val ranked=pending.filter{it.suggestible()&&!it.blocked(state.tasks)}.sortedWith(compareBy<Task>{if(it.id in active)0 else 1}
            .thenBy{if(DailyPlanner.deadline(it)?.let{d->d<=day}==true)0 else 1}
            .thenBy{if(it.time?.let{t->t>=now&&t.toSecondOfDay()-now.toSecondOfDay()<=1800}==true)0 else 1}
            .thenBy{preferred.indexOf(it.id).let{n->if(n<0)Int.MAX_VALUE else n}}
            .thenBy{DailyPlanner.deadline(it)?:LocalDate.MAX}.thenBy{it.effortPenalty(state.checkins.find{c->c.date==day})}.thenByDescending{it.priority}.thenByDescending{need[it.id]?:0.0}.thenBy{it.id})
        val priorities=ranked.take(if(load.level==LoadLevel.HIGH)1 else if(preferred.size>=2)2 else 1).map{it.id}
        val protected=active+priorities+preferred+pending.filter{it.time!=null||it.repeat!=Repeat.NONE||DailyPlanner.deadline(it)?.let{d->d<=day}==true}.map{it.id}
        fun left(t:Task)=(WeeklyPlanner.minutes(t)-(tracked[t.id]?:0)).coerceAtLeast(0)
        var excess=(pending.sumOf(::left)-load.remaining).coerceAtLeast(0)
        val moves=linkedMapOf<String,LocalDate>()
        if(state.checkins.any{it.date==day}&&load.level in setOf(LoadLevel.MODERATE,LoadLevel.HIGH)&&excess>0){
            val future=(1L..6L).map{day.plusDays(it)}
            val occupied=future.associateWith{d->state.tasks.filter{open(it,d)}.sumOf{WeeklyPlanner.minutes(it)}}.toMutableMap()
            for(t in ranked.asReversed().filter{flexible(it,day)&&it.id !in protected&&left(it)>0}){
                val due=DailyPlanner.deadline(t)
                val size=WeeklyPlanner.minutes(t)
                val dest=future.firstOrNull{d->(due==null||d<=due)&&occupied.getValue(d)+size<=load.budget}
                if(dest!=null){moves[t.id]=dest;occupied[dest]=occupied.getValue(dest)+size;excess-=left(t);if(excess<=0)break}
            }
        }
        return AdaptivePlan(priorities,moves,protected,state)
    }
    fun apply(state:State,plan:AdaptivePlan,day:LocalDate,active:Set<String>):State?{
        if(state.tasks!=plan.snapshot.tasks||state.checkins!=plan.snapshot.checkins||state.goals!=plan.snapshot.goals)return null
        if(plan.moves.keys.any{it in active||it in plan.protected})return null
        if(plan.moves.any{(id,d)->state.tasks.none{it.id==id&&flexible(it,day)&&d>day&&(DailyPlanner.deadline(it)?.let{due->d<=due}?:true)}})return null
        return state.copy(tasks=state.tasks.map{t->plan.moves[t.id]?.let{t.copy(date=it)}?:t})
    }
    fun patterns(state:State,records:List<ActivityEntry>,day:LocalDate,length:Int):FocusPattern{
        val sessions=records.filter{it.day>=day.minusDays((length.coerceIn(1,90)-1).toLong())&&it.day<=day&&it.kind==ActivityKind.OPEN_FOCUS}
        val extended=sessions.filter{it.minutes>=90}
        val tasks=state.tasks.associateBy{it.id}
        val area=extended.mapNotNull{it.area?:tasks[it.taskId]?.area}.groupingBy{it}.eachCount().maxByOrNull{it.value}?.key
        val checks=state.checkins.filter{c->extended.any{it.day==c.date}}.mapNotNull{it.concentration}
        return FocusPattern(sessions.size,extended.size,sessions.maxOfOrNull{it.minutes}?:0,extended.map{it.day}.distinct().size,area,checks.size,checks.average().takeIf{checks.isNotEmpty()})
    }
}
