package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AiTitlesTest {
    private val day=LocalDate.of(2026,12,13)
    private val series=Task(id="a",title="毎日",repeat=Repeat.DAILY,date=day.minusDays(8),
        time=LocalTime.NOON,completed=setOf(day,day.minusDays(1)),skipped=setOf(day.minusDays(2)),
        details=TaskDetails(habit=true,description="private"))
    private val reminder=Task(id="b",title="誕生日",date=day,reminder=true,time=LocalTime.of(8,15))

    @Test fun seriesAndReminderRenamePreserveEverythingElse(){
        val state=State(tasks=listOf(series,reminder))
        val ctx=AiPlanner.context(state,setOf(AiScope.TODAY),day)
        val snapshot=ctx.data.getJSONArray("today_tasks")
        assertEquals(2,snapshot.length())
        repeat(2){assertTrue(snapshot.getJSONObject(it).getBoolean("can_rename"))}
        val p=AiPlanner.parse("""{"answer":"OK","actions":[{"type":"update","id":"a","title":"Daily"},{"type":"update","id":"b","title":"Birthday"}]}""",ctx,day)
        val after=AiPlanner.apply(state,p,setOf(0,1))!!
        assertEquals(listOf(series.copy(title="Daily"),reminder.copy(title="Birthday")),after.tasks)
        assertEquals(state,AiPlanner.undo(after,p.changes))
        assertNull(AiPlanner.apply(state,p,setOf(0,1),setOf("b")))
        for(id in listOf("a","b")){
            val bad=AiPlanner.parse("""{"answer":"OK","actions":[{"type":"update","id":"$id","title":"new","date":null}]}""",ctx,day)
            assertTrue(bad.changes.isEmpty())
        }
    }

    @Test fun translationCoversEveryBatchAndOnlySendsTitles()=runBlocking {
        assertTrue(AiTitles.requested("translate all my tasks to English"))
        assertTrue(AiTitles.requested(AiTitles.shortcut))
        assertFalse(AiTitles.requested("translate my tasks for today"))
        val many=List(97){series.copy(id="private-id-$it",title="勉強 $it")}
        val state=State(tasks=many+listOf(reminder.copy(date=day.plusYears(1)),
            reminder.copy(id="done",completed=setOf(day)),series.copy(id="focused"),
            series.copy(id="excluded",details=TaskDetails(exclude=true)),
            series.copy(id="archived").withExtra(Extras(archived=true))))
        val candidates=AiTitles.candidates(state,day,setOf("focused"))
        assertEquals(98,candidates.size)
        var requests=0
        val proposal=AiTitles.translate(candidates){input,_->
            requests++
            val data=JSONObject(input.getJSONObject(0).getString("content"))
            assertFalse(data.toString().contains("private"))
            val result=JSONObject()
            for(k in data.keys())result.put(k,data.getString(k).replace("勉強","Study").replace("誕生日","Birthday"))
            result.toString()
        }
        assertEquals(3,requests)
        assertEquals(98,proposal.changes.size)
        val updated=AiPlanner.apply(state,proposal,proposal.changes.indices.toSet())!!
        assertEquals("Birthday",updated.tasks[97].title)
        assertEquals(state,AiPlanner.undo(updated,proposal.changes))
        val incomplete=AiTitles.translate(candidates){input,_->
            val data=JSONObject(input.getJSONObject(0).getString("content"))
            if(data.length()==40)data.toString().replace("勉強","Study") else "{}"
        }
        assertTrue(incomplete.changes.isEmpty())
        assertNotNull(incomplete.warning)
    }
}
