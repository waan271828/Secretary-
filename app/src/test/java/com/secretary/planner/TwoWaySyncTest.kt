package com.secretary.planner
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class TwoWaySyncTest {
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
