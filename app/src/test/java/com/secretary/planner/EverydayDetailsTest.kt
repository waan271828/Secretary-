package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.junit.Assert.*
import org.junit.Test

class EverydayDetailsTest {
    private val today=LocalDate.of(2026,12,12)
    private val habit=Task(title="Shower",english="Legacy",date=today.minusDays(10),
        repeat=Repeat.DAILY,details=TaskDetails(true,"Get a towel",1,"Home"))

    @Test fun streakCountsYesterdayUntilMidnightAndBreaksAfterMiss() {
        val t=habit.copy(completed=listOf(7L,6L,5L,2L,1L).map{today.minusDays(it)}.toSet())
        assertEquals(Streak(2,3),t.streak(today))
        assertEquals(Streak(3,3),t.toggle(today).streak(today))
        assertEquals(Streak(0,3),t.streak(today.plusDays(1)))
        assertEquals(Streak(2,3),t.toggle(today).toggle(today).streak(today))
    }

    @Test fun backupAndSyncRetainLocalFields() {
        val state=State(tasks=listOf(habit),checkins=listOf(Checkin(today,7,5,7.0,"",4,8)))
        assertEquals(state,Store.decode(Store.encode(state)))
        assertEquals("Shower",habit.displayTitle())
        val ack=TwoWaySync.acknowledge(state,habit.id,habit,habit.copy(details=TaskDetails()),false)
        assertEquals(habit.details,ack.tasks.single().details)
    }

    @Test fun noOccasionsOrNotesAndLowCapacityFavorsEasyWork() {
        val easy=Task(title="Call the store",date=today,details=TaskDetails(difficulty=1))
        val hard=Task(title="Calculus",date=today,priority=3,details=TaskDetails(difficulty=3))
        val excluded=listOf("Alex’s birthday","День рождения друга","誕生日","张三生日","Anniversaire","Cumpleaños","Aniversário").map{Task(title=it,date=today)}+
            listOf(habit.copy(source=mapOf("Список" to "買い物")),easy.copy(id="done").toggle(today),
                hard.copy(id="excluded",details=TaskDetails(exclude=true)))
        val check=Checkin(today,9,2,5.0,"",2,9)
        assertEquals(3,check.capacity())
        val picks=suggestedTasks(excluded+hard+easy,today,LocalTime.NOON,emptyList(),check)
        assertEquals(listOf(easy,hard),picks.map{it.task})
    }

    @Test fun settingsAndAssistance() {
        assertEquals(listOf(10,35),durationChoices("10, 35,10"))
        assertNull(durationChoices("10,0"))
        assertEquals(listOf("Home","Gym"),categories("Home\nGym\nHome"))
        assertEquals(10,offlineAdvice("Shower",false,true).minutes)
        val example=habit.copy(minutes=17,completed=setOf(today))
        val note=example.copy(source=mapOf("Список" to "買い物"),minutes=99)
        assertEquals(17,personalAdvice("Shower",true,listOf(note,example)).minutes)
        assertEquals(2,parseAdvice("""{"minutes":12,"difficulty":2,"description":"Pack a towel"}""").difficulty)
        assertTrue(runCatching {parseAdvice("""{"minutes":-5,"difficulty":4,"description":""}""")}.isFailure)
    }

    @Test fun localesHaveNavigationAndValidDates() {
        for (code in languageNames.keys - "en") {
            assertNotEquals("Today",localized(code,"Today","今日"))
            for(pattern in listOf("EEEE, MMMM d","MMM yyyy","MMM d","MMM d, yyyy")) {
                today.format(DateTimeFormatter.ofPattern(localized(code,pattern,"M月d日")))
            }
        }
    }
}
