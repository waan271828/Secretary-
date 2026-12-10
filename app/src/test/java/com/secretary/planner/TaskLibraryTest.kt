package com.secretary.planner
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test
class TaskLibraryTest {
    private val date=LocalDate.of(2026,12,10)
    @Test fun searchMatchesBothLanguagesAndList(){
        val task=Task(id="a",title="早起き",english="Wake early",date=date,source=mapOf("Список" to "タスク"))
        assertEquals(listOf(task),libraryResults(listOf(task),"wake EARLY",null,LibraryFilter.ALL))
        assertEquals(listOf(task),libraryResults(listOf(task),"早起き","タスク",LibraryFilter.ALL))
        assertTrue(libraryResults(listOf(task),"wake","宿題",LibraryFilter.ALL).isEmpty())
    }
    @Test fun recurringSeriesRemainsActive(){
        val one=Task(id="a",title="A",date=date,completed=setOf(date))
        val recurring=one.copy(id="b",repeat=Repeat.DAILY)
        assertEquals(listOf(recurring),libraryResults(listOf(one,recurring),"",null,LibraryFilter.ACTIVE))
        assertEquals(listOf(one),libraryResults(listOf(one,recurring),"",null,LibraryFilter.COMPLETED))
    }
    @Test fun changedTimeIsVisible(){
        val local=Task(id="a",title="Wake",date=date,time=LocalTime.of(8,0))
        val remote=local.copy(time=LocalTime.of(9,0))
        val fields=changedFields(local,remote,false)
        assertEquals(1,fields.size)
        assertEquals("08:00",fields.single().local)
        assertEquals("09:00",fields.single().sheet)
    }
}
