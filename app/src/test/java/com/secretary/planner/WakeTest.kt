package com.secretary.planner

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class WakeTest {
    private val zone=ZoneId.of("Europe/Berlin")
    private fun at(s:String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun repeatUsesCalendarDaysAcrossDst() {
        val saturday=at("2026-03-28T09:00")
        assertEquals(at("2026-03-29T03:30"),nextWake(150,64,saturday,zone))
        assertEquals(at("2026-03-30T07:00"),nextWake(420,31,saturday,zone))
        val fall=at("2026-10-25T02:30")
        assertEquals(at("2026-10-26T02:30"),nextWake(150,127,fall,zone))
        assertEquals(at("2026-11-01T02:30"),nextWake(150,64,fall,zone))
    }
    @Test fun exactMinuteIsNotScheduledTwice() {
        val start=at("2026-12-18T07:00")
        assertEquals(start,nextWake(420,0,start-1,zone))
        assertEquals(start+86400000,nextWake(420,0,start,zone))
    }
    @Test fun onceAndRepeatCanRingTogether() {
        val at=at("2026-10-09T07:00")
        val pending=WakeState(listOf(WakeRule(420,0,at),WakeRule(420,127,at)))
        assertEquals(pending,pending.due(at,at-1))
        assertEquals(pending,pending.due(at-1,at))
        val live=pending.due(at,at,zone)
        assertEquals(at,live.ringing)
        assertEquals(0L,live.rules[0].next)
        assertEquals(at+86400000,live.next)
        assertEquals(live,live.due(at,at,zone))
    }
    @Test fun snoozeDoesNotCountAsWakeAndOldCommandsCannotStopNextAlarm() {
        val ring=at("2026-12-18T07:00")
        val pending=WakeState(listOf(WakeRule(420,0,ring)))
        val waiting=pending.due(ring,ring).action(ring,SNOOZE,ring+5000)
        assertEquals(0L,waiting.wake)
        assertEquals(ring+305000,waiting.next)
        val again=waiting.due(waiting.next,waiting.next)
        assertEquals(again,again.action(ring,AWAKE,ring+310000))
        val done=again.action(waiting.next,AWAKE,ring+310000)
        assertEquals(ring+310000,done.wake)
        assertEquals(0L,done.ringing)
        assertEquals(0L,done.next)
    }
    @Test fun testAlarmAndItsSnoozeNeverWriteToTheJournal() {
        val time=at("2026-12-18T08:00")
        val test=WakeState(rules=listOf(WakeRule(480,0,time,nap=true)),testAt=time,wake=10)
        val live=test.due(time,time)
        assertTrue(live.rules.isEmpty())
        assertEquals(10L,live.action(time,AWAKE,time+1).wake)
        val snooze=live.action(time,SNOOZE,time+2)
        val again=snooze.due(snooze.next,snooze.next)
        assertEquals(10L,again.action(snooze.next,AWAKE,snooze.next+1).wake)
    }
    @Test fun testsCannotDisplaceASnoozeOrEraseAnEarlierMiss() {
        val now=at("2026-12-18T08:00")
        val waiting=WakeState(snooze=now+300000)
        assertFalse(waiting.canTest(now))
        assertFalse(waiting.copy(testAt=waiting.snooze).canTest(now))
        assertFalse(WakeState(listOf(WakeRule(480,0,now+30000))).canTest(now))
        assertTrue(WakeState().canTest(now))
        val test=WakeState(listOf(WakeRule(480,0,now,nap=true)),testAt=now,missed=12)
        val live=test.due(now,now)
        assertEquals(12L,live.action(now,TIMEOUT,now+RING_MS).missed)
        assertEquals(12L,live.action(now,AWAKE,now+1).missed)
        assertEquals(0L,test.due(now,now+RING_MS).testAt)
    }
    @Test fun realWakeWinsWhenAndroidDeliversBothAlarmsTogether() {
        val t=at("2026-12-18T08:00")
        val state=WakeState(listOf(WakeRule(480,0,t,nap=true),WakeRule(481,0,t+60000)),testAt=t)
        val live=state.due(t,t+61000,zone)
        assertEquals(0L,live.testAt)
        assertEquals(t+62000,live.action(t,AWAKE,t+62000).wake)
    }
    @Test fun bootAfterAnOlderMissStillDeliversARecentAlarm() {
        val at=at("2026-12-18T07:00")
        val next=at+3600000
        val now=next+30000
        val state=WakeState(listOf(WakeRule(420,0,at),WakeRule(480,0,next)))
        val restored=state.due(at,now,zone)
        assertEquals(at,restored.missed)
        assertEquals(next,restored.next)
        assertEquals(next,restored.due(next,now,zone).ringing)
    }
    @Test fun missedAlarmsNeverInventWakeTimes() {
        val t=at("2026-12-18T08:00")
        val pending=WakeState(listOf(WakeRule(480,0,t)))
        val late=pending.due(t,t+RING_MS)
        assertEquals(t,late.missed)
        assertEquals(0L,late.ringing)
        assertEquals(0L,late.wake)
        assertEquals(late,pending.due(t,t).action(t,TIMEOUT,t+RING_MS))
    }
    @Test fun sleepFollowsElapsedTimeAndWakeDay() {
        val end=at("2026-03-29T07:00")
        val log=SleepLog(since=at("2026-03-28T23:00")).awakened(end)
        assertEquals(7*3600000L,log.total(LocalDate.parse("2026-03-29"),false,zone))
        assertEquals(0L,log.total(LocalDate.parse("2026-03-28"),null,zone))
        assertEquals(log,log.awakened(end))
        assertEquals(0L,log.since)
        assertEquals(0,SleepLog().awakened(end).entries.size)
    }
    @Test fun napsAndCorrectionsPreserveTotalsWithoutOverlap() {
        val day=LocalDate.parse("2026-12-18")
        val end=at("2026-12-18T14:30")
        val night=RestEntry(at("2026-12-17T23:15"),at("2026-12-18T07:15"),false)
        val nap=RestEntry(end-1800000,end,true)
        val log=SleepLog().record(night,end)!!.record(nap,end)!!
        assertEquals(night.end,log.remove(nap).wake)
        assertEquals(0L,log.remove(nap).remove(night).wake)
        assertEquals(1800000L,log.total(day,true,zone))
        assertEquals(30600000L,log.total(day,null,zone))
        assertNull(log.record(night,end))
        assertNull(log.record(nap.copy(end=end+1000),end,nap))
        assertNull(log.record(nap.copy(start=end),end,nap))
        assertNull(log.record(nap.copy(start=end-86400001L),end,nap))
        assertEquals(29700000L,log.record(nap.copy(start=end-900000),end,nap)!!.total(day,null,zone))
    }
    @Test fun alarmChimeIsBoundedAndReturnsToSilence() {
        val pcm=alarmSamples()
        assertEquals(120000,pcm.size)
        assertEquals(0,pcm.first().toInt())
        assertTrue(kotlin.math.abs(pcm.last().toInt())<=1)
        assertTrue(pcm.max().toInt() in 12000..32766)
    }
}
