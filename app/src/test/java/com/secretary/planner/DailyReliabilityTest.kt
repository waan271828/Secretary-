package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class DailyReliabilityTest {
    private val day = LocalDate.of(2026, 1, 20)
    private val task = Task(title="Read", date=day)

    @Test fun refreshPreservesDelayedAlarmsWithoutRepeatingDeliveredSlots() {
        val now = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val tomorrow = now + 43_200_000
        val state = State(tasks=listOf(10, 11, 12, 13).map {
            task.copy(id="task:$it", time=LocalTime.of(it, 0))
        })
        val slots = DeviceFeatures.due(state, now, ZoneOffset.UTC)
        fun alarm(vararg delivered:Int) = DeviceFeatures.nextAlarm(
            slots, now, delivered.map { slots[it].key }.toSet(), tomorrow
        )
        assertEquals(now+100, alarm())
        assertEquals(now+100, alarm(1))
        assertEquals(now+3_600_000, alarm(1,2))
        assertEquals(tomorrow, alarm(1,2,3))
    }

    @Test fun monthlyLimitsCountActualOccurrencesIncludingSkippedDates() {
        val series = task.copy(repeat=Repeat.MONTHLY, monthDay=10, interval=2, maxOccurrences=2,
            skipped=setOf(LocalDate.of(2026,3,10)))
        assertFalse(series.occurs(LocalDate.of(2026,3,10)))
        assertTrue(series.occurs(LocalDate.of(2026,5,10)))
        assertFalse(series.occurs(LocalDate.of(2026,7,10)))
        val fifthMonday = task.copy(repeat=Repeat.MONTHLY, monthWeek=5, monthWeekday=1, maxOccurrences=1)
        assertTrue(fifthMonday.occurs(LocalDate.of(2026,3,30)))
        assertFalse(fifthMonday.occurs(LocalDate.of(2026,6,29)))
    }

    @Test fun searchCombinesDescriptionRenamedCategoryAndDate() {
        val reading = task.copy(details=TaskDetails(description="Chapter seven", category="Old"))
        val options = listOf(TaskCategory("@Old", "Literature"))
        fun search(query:String) = libraryResults(listOf(task,reading),query,null,LibraryFilter.ACTIVE,options)
        assertEquals(listOf(reading),search("literature SEVEN 2026-01"))
        assertTrue(search("seven 2027").isEmpty())
    }

    @Test fun skipIsLimitedToOneOpenOccurrenceAndSurvivesBackup() {
        val series = task.copy(repeat=Repeat.DAILY, completed=setOf(day.minusDays(1)))
        assertTrue(task.skipOccurrence(day)!!.isSkipped(day))
        assertNull(series.toggle(day).skipOccurrence(day))
        val skipped = series.skipOccurrence(day)!!
        val restored = Store.decode(Store.encode(State(tasks=listOf(skipped)))).tasks.single()
        assertNull(restored.skipOccurrence(day))
        assertFalse(restored.occurs(day))
        assertTrue(restored.occurs(day.plusDays(1)))
        assertEquals(series.completed,restored.completed)
        assertEquals(setOf(day),restored.skipped)
    }

    @Test fun syncMetadataDoesNotInvalidateAnOpenDraft() {
        val ack = task.copy(source=mapOf("ID" to task.id))
        assertTrue(ack.sameRevision(task))
        assertFalse(ack.toggle(day).sameRevision(task))
        assertFalse(ack.copy(title="Other").sameRevision(task))
        assertFalse(ack.copy(source=mapOf("Список" to "宿題")).sameRevision(task))
        assertFalse(ack.copy(source=mapOf("Дедлайн" to "2026-01-21")).sameRevision(task))
    }

    @Test fun auditRecordsChangedDaysWithoutCopyingTheWholeSeries() {
        val previous = task.copy(repeat=Repeat.DAILY, completed=(0L..999L).map(day::plusDays).toSet())
        val next = previous.toggle(day.plusDays(1000))
        val entry = TaskAudit.diff(listOf(previous), listOf(next), "Manual").single()
        assertTrue(entry.after!!.contains(day.plusDays(1000).toString()))
        assertTrue(entry.after!!.length < 300)
        assertEquals(1001, next.completed.size)
    }

    @Test fun aiCannotScheduleRemindersOrExcludedTasks() {
        for (item in listOf(task.copy(reminder=true), task.copy(details=TaskDetails(exclude=true)))) {
            val context = AiPlanner.context(State(tasks=listOf(item)),setOf(AiScope.TODAY),day)
            val proposal = AiPlanner.parse("""{"answer":"OK","actions":[{"type":"update","id":"${item.id}","time":"12:30"}]}""",context,day)
            assertTrue(proposal.changes.isEmpty())
            assertNotNull(proposal.warning)
        }
    }
}
