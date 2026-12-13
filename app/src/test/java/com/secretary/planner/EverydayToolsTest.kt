package com.secretary.planner

import java.time.*
import org.junit.Test
import org.junit.Assert.*

class EverydayToolsTest {
    private val day=LocalDate.of(2026,12,13)
    private val now=day.atTime(23,30)
    private val task=Task(title="Study",date=day)

    @Test fun naturalInputResolvesRelativeAndCalendarDates(){
        val parsed=capture("Study Japanese tomorrow at 18:00 for 45 minutes #language",now)!!
        assertEquals("Study Japanese",parsed.title)
        assertEquals(day.plusDays(1),parsed.date)
        assertEquals(LocalTime.of(18,0),parsed.time)
        assertEquals("language",parsed.extra.tags)
        assertEquals(45,parsed.minutes)
        val later=capture("Call doctor in 2 hours",now)!!
        assertEquals(day.plusDays(1),later.date)
        assertEquals(LocalTime.of(1,30),later.time)
        assertEquals("Call doctor",later.title)
        assertEquals(Repeat.DAILY,capture("日本語の勉強 毎日 18:00",now)!!.repeat)
        assertEquals(20,capture("Anki every day 9:00 20m",now)!!.minutes)
        assertEquals(3,capture("Calculus homework Friday high priority",now)!!.priority)
        val russian=capture("Учёба завтра в 18:00 45 минут",now)!!
        assertEquals("Учёба",russian.title)
        assertEquals(45,russian.minutes)
        assertEquals(LocalTime.MIDNIGHT,capture("Backup at 12 AM",now)!!.time)
        assertEquals(LocalTime.of(18,15),capture("Class tomorrow 6:15pm",now)!!.time)
        assertNull(capture("Review 13pm",now))
        assertNull(capture("Review 25:78",now))
        assertNull(capture("2026-02-29 invalid",now))
        assertNull(capture("   ",now))
    }

    @Test fun recurrenceEditsDetachOnlyOneOccurrence(){
        val series=task.copy(repeat=Repeat.DAILY,time=LocalTime.NOON,completed=setOf(day))
        val tomorrow=day.plusDays(1)
        val (kept,instance)=series.postpone(tomorrow,tomorrow.atTime(14,15))
        assertFalse(kept.occurs(tomorrow))
        assertTrue(kept.occurs(day.plusDays(2)))
        assertEquals(setOf(day),kept.completed)
        assertTrue(instance.completed.isEmpty())
        assertNotEquals(instance.id,series.id)
        assertEquals(Repeat.NONE,instance.repeat)
        assertEquals(LocalTime.of(14,15),instance.time)
        assertEquals(listOf(series),series.postpone(day,now))
    }

    @Test fun historyAndLinksSurviveTrashBackupAndRestore(){
        val data=Extras(deadline="2026-12-17",pinned=true,tags="math",checklist="[x] read\n[ ] practice",
            routine="Evening",waiting="Sam",links="https://example.org",target=10,weekly=5,monthly=20)
        val t=task.withExtra(data)
        val deleted=State(tasks=listOf(t)).removeTask(t)
        val loaded=Store.decode(Store.encode(deleted))
        assertEquals(deleted,loaded)
        val restored=loaded.restoreItem(loaded.trash.single())
        assertEquals(t,restored.tasks.single())
        assertTrue(restored.trash.isEmpty())
        assertEquals(LocalDate.of(2026,12,17),DailyPlanner.deadline(t))
    }

    @Test fun restoredSheetTaskDoesNotReuseDeletedIdentity(){
        val t=task.copy(id="sheet:1",source=mapOf("ID" to "1"))
        val follow=task.copy(id="next").withExtra(Extras(dependency=t.id))
        val s=State(tasks=listOf(t,follow)).removeTask(t)
        val restored=s.restoreItem(s.trash.single())
        val new=restored.tasks.last()
        assertNotEquals(t.id,new.id)
        assertNull(new.source["ID"])
        assertEquals(new.id,restored.tasks.first().extra.dependency)
        assertTrue("sheet:1" in restored.deletedSheetIds)
    }

    @Test fun countsAndVacationsStayLocalToHabitDay(){
        val h=task.copy(repeat=Repeat.DAILY,details=TaskDetails(habit=true,extra=Extras(target=20)))
        val partial=h.withCount(day,10)
        assertFalse(partial.isDone(day))
        val done=partial.withCount(day,20)
        assertTrue(done.isDone(day))
        assertFalse(done.withCount(day,19).isDone(day))
        assertFalse(done.isDone(day.plusDays(1)))
        assertEquals(done,Store.decode(Store.encode(State(tasks=listOf(done)))).tasks.single())
    }

    @Test fun blockedAndArchivedTasksStayOutOfPlanning(){
        val blocked=task.copy(id="b").withExtra(Extras(dependency=task.id))
        val archived=task.copy(id="a").withExtra(Extras(archived=true))
        val waiting=task.copy(id="c").withExtra(Extras(waiting="Someone"))
        val tasks=listOf(task,blocked,archived,waiting)
        assertEquals(listOf(task),suggestedTasks(tasks,day,LocalTime.NOON,emptyList()).map{it.task})
        assertEquals(listOf(task),DailyPlanner.create(State(tasks=tasks),day,0,720,300,8).slots.mapNotNull{it.task})
        assertFalse(blocked.blocked(listOf(task.toggle(day))))
        assertFalse(archived.occurs(day))
    }

    @Test fun freeTimeIncludesTravelBuffersAndWorkingHours(){
        val event=task.copy(time=LocalTime.of(10,0),minutes=60).withExtra(Extras(buffer=15))
        assertEquals(day.atTime(11,15),findSlots(listOf(event),day.atTime(9,0),60,9,17).first())
        assertEquals(day.plusDays(1).atTime(9,0),findSlots(listOf(event),now,60,9,17).first())
        assertTrue(findSlots(emptyList(),now,600,9,17).isEmpty())
        assertTrue(DeviceFeatures.quiet(1,22,7))
        assertFalse(DeviceFeatures.quiet(7,22,7))
        assertFalse(DeviceFeatures.quiet(22,0,0))
    }
}
