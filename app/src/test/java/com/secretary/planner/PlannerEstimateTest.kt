package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.*
class PlannerEstimateTest{
 @Test fun knownShortTaskDoesNotBecomeThirtyMinutes(){
   val day=LocalDate.of(2026,12,10)
   val fixed=Task(title="Short",date=day,time=LocalTime.of(9,0),minutes=5)
   val flexible=Task(title="Next",date=day,minutes=20)
   val plan=DailyPlanner.create(State(tasks=listOf(fixed,flexible)),day,540,720,60,8)
   assertEquals(5,plan.fixedWork)
   assertEquals(545,plan.slots.first().start)
 }
 @Test fun unknownDurationIsExplicitlyEstimated(){
   val day=LocalDate.of(2026,12,10)
   val fixed=Task(title="Unknown",date=day,time=LocalTime.of(9,0),minutes=0)
   val plan=DailyPlanner.create(State(tasks=listOf(fixed)),day,540,720,60,2)
   assertEquals(30,plan.fixedWork)
   assertEquals(1,plan.estimatedCount)
   assertTrue(plan.slots.isEmpty())
 }
}