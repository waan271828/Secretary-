package com.secretary.planner

import java.time.LocalDate
import kotlin.math.sqrt

internal data class AnalyticsDay(val date:LocalDate,val scheduled:Int,val completed:Int,val estimatedWork:Int,val estimatedCompleted:Int,val estimatedRest:Int,val focus:Int,val manualWork:Int,val recordedRest:Int,val entries:List<ActivityEntry>,val check:Checkin?,val dayFocus:Boolean){
    val work get()=focus+manualWork
    val hasWorkObservation get()=focus>0||entries.any{it.kind.work}
    val legacyFocus get()=(focus-entries.filter{it.kind.focus}.sumOf{it.minutes}).coerceAtLeast(0)
}
internal data class AnalyticsReport(val days:List<AnalyticsDay>){
    val completedTasks get()=days.sumOf{it.completed}
    val work get()=days.sumOf{it.work}
    val recovery get()=days.sumOf{it.recordedRest}
    val estimated get()=days.sumOf{it.estimatedWork}
    val completedEstimate get()=days.sumOf{it.estimatedCompleted}
    val estimatedRest get()=days.sumOf{it.estimatedRest}
    val records get()=days.flatMap{it.entries}.sortedByDescending{it.endedAt}
    val longestFocus get()=records.filter{it.kind.focus}.maxOfOrNull{it.minutes}
    val observedDays get()=days.count{it.hasWorkObservation}
    val checks get()=days.mapNotNull{it.check}
    val legacyFocus get()=days.sumOf{it.legacyFocus}
    fun pairs(metric:(Checkin)->Double?):List<Pair<Double,Double>> = days.mapNotNull{d->
        if(!d.hasWorkObservation)null else d.check?.let(metric)?.let{it to d.work.toDouble()}
    }
    fun averageWork(focused:Boolean):Pair<Int,Double?>{
        val sample=days.filter{it.dayFocus==focused&&it.hasWorkObservation}
        return sample.size to sample.map{it.work}.average().takeIf{sample.isNotEmpty()}
    }
}
internal object Analytics {
    fun build(state:State,end:LocalDate,length:Int,entries:List<ActivityEntry>,focus:(LocalDate)->Int,dayFocus:(LocalDate)->Boolean):AnalyticsReport{
        val records=entries.groupBy{it.day}
        val checks=state.checkins.associateBy{it.date}
        val work=state.tasks.filter{it.isActionable()&&!it.reminder}
        return AnalyticsReport((length.coerceIn(1,90)-1 downTo 0).map{offset->
            val date=end.minusDays(offset.toLong())
            val scheduled=work.filter{it.occurs(date)}
            val productive=scheduled.filter{it.area!=Area.REST}
            val log=records[date].orEmpty()
            AnalyticsDay(date,productive.size,work.count{it.area!=Area.REST && it.isDone(date) && !it.isSkipped(date)},productive.sumOf{it.minutes},
                completedMinutes(work.filter{it.area!=Area.REST},date,date),scheduled.filter{it.area==Area.REST}.sumOf{it.minutes},
                focus(date),log.filter{it.kind==ActivityKind.MANUAL_WORK}.sumOf{it.minutes},
                log.filter{!it.kind.work}.sumOf{it.minutes},log,checks[date],dayFocus(date))
        })
    }
    fun correlation(pairs:List<Pair<Double,Double>>):Double?{
        if(pairs.size<7)return null
        val mx=pairs.map{it.first}.average();val my=pairs.map{it.second}.average()
        val xx=pairs.sumOf{(it.first-mx)*(it.first-mx)}
        val yy=pairs.sumOf{(it.second-my)*(it.second-my)}
        if(xx<=0.0||yy<=0.0)return null
        return (pairs.sumOf{(it.first-mx)*(it.second-my)}/sqrt(xx*yy)).coerceIn(-1.0,1.0)
    }
}
