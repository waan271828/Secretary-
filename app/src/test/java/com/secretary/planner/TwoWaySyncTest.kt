package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class TwoWaySyncTest {
 @Test fun firstHabitCompletionLeavesTheSeriesOpenAndSurvivesPull() {
   val header = "ID,Задача,Статус,Плановая дата,Повтор,Интервал,Дни недели (1–7),Правило JSON"
   val row = "habit,Read,Открыто,2026-12-11,daily,1,,"
   val remote = SheetImport.decode("$header\n$row").tasks.single()
   val completed = remote.toggle(remote.date)
   val write = TwoWaySync.decide(remote.id,remote.source,completed,remote,false).write!!
   assertNull(write.patch["Статус"])
   val rule = org.json.JSONObject().put("secretaryHistory", TwoWaySync.payload(write).getJSONObject("history"))
   val quoted = "\"" + rule.toString().replace("\"", "\"\"") + "\""
   val fetched = SheetImport.decode("$header\n$row$quoted").tasks.single()
   assertTrue(fetched.isDone(remote.date))
   assertTrue(fetched.occurs(remote.date.plusDays(1)))
   assertFalse(fetched.isDone(remote.date.plusDays(1)))
 }
 @Test fun movedHomeworkKeepsItsListAndStartsWithANewSheetIdentity() {
   val task = Task(title="Read", date=LocalDate.of(2026,12,11), repeat=Repeat.DAILY, interval=2,
       source=mapOf("ID" to "series", "Список" to "宿題", "ID списка (источник)" to "homework"))
   val (series, moved) = reschedule(task,task.date,task.date.plusDays(1))
   assertTrue(task.date in series.skipped)
   assertNotEquals(task.id, moved.id)
   assertNull(moved.source["ID"])
   val write = TwoWaySync.decide(moved.id,emptyMap(),moved,null,false).write!!
   assertEquals("宿題", write.patch["Список"])
   assertEquals("homework", write.patch["ID списка (источник)"])
 }
 @Test fun queuedCreateAndDelete(){
   val task=Task(id="test",title="Test",date=LocalDate.of(2026,12,10))
   val queued=TwoWaySync.track(State(),State(tasks=listOf(task)))
   assertTrue("test" in queued.pendingSync)
   assertNotNull(TwoWaySync.decide("test",emptyMap(),task,null,false).write)
   assertTrue(TwoWaySync.decide("test",emptyMap(),null,null,false).clear)
 }
 @Test fun existingRemoteIsNotOverwrittenByNewTask(){
   val task=Task(id="test",title="Local",date=LocalDate.of(2026,12,10))
   assertTrue(TwoWaySync.decide("test",emptyMap(),task,task.copy(title="Remote"),false).conflict)
 }
 @Test fun concurrentEditRemainsQueued(){
   val sent=Task(id="test",title="Old",date=LocalDate.of(2026,12,10))
   val newer=sent.copy(title="New")
   val remote=sent.copy(id="sheet:test",source=mapOf("ID" to "test"))
   val state=State(tasks=listOf(newer),pendingSync=mapOf("test" to emptyMap()))
   val ack=TwoWaySync.acknowledge(state,"test",sent,remote,false)
   assertEquals("New",ack.tasks.single().title)
   assertEquals(remote.source,ack.pendingSync["test"])
 }
}
