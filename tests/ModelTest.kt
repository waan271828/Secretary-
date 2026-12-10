package com.secretary.planner
import java.time.LocalDate
fun main() {
    val d = LocalDate.of(2026,12,10)
    val base = Task(title="日本語",date=d,minutes=60,area=Area.JAPANESE,repeat=Repeat.DAILY)
    check(!base.occurs(d.minusDays(1)) && base.occurs(d.plusDays(10)))
    val done=base.toggle(d)
    check(done.isDone(d) && !done.isDone(d.plusDays(1)))
    check(!done.toggle(d).isDone(d))
    check(completedMinutes(listOf(done),d,d,Area.JAPANESE)==60)
    check(completedMinutes(listOf(done),d,d,Area.REST)==0)
    val moved=reschedule(done,d.plusDays(1),d.plusDays(3))
    check(!moved[0].occurs(d.plusDays(1)) && moved[0].isDone(d))
    check(moved[1].occurs(d.plusDays(3)) && moved[1].repeat==Repeat.NONE && moved[1].completed.isEmpty())
    check(base.copy(repeat=Repeat.WEEKLY).occurs(d.plusDays(7)) && !base.copy(repeat=Repeat.WEEKLY).occurs(d.plusDays(1)))
    val monthly=base.copy(date=LocalDate.of(2027,1,31),repeat=Repeat.MONTHLY)
    check(monthly.occurs(LocalDate.of(2027,2,28)) && monthly.occurs(LocalDate.of(2027,3,31)) && !monthly.occurs(LocalDate.of(2027,3,28)))
    check(tasksOn(listOf(done,base.copy(id="other",priority=3)),d).first().id=="other")
    check(suggestions(State(tasks=listOf(base),checkins=listOf(Checkin(d,3,5,5.0,""))),d).any{it.contains("Низкий")})
    val single=base.copy(repeat=Repeat.NONE)
    check(reschedule(single,d,d.plusDays(2)).single().date==d.plusDays(2))
    check(runCatching{reschedule(done,d,d.plusDays(2))}.isFailure)
    println("PASS: recurrence, completion, rescheduling, ordering, statistics, recommendations")
}
