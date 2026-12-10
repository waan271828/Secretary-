package com.secretary.planner
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
class SharedMemoryTest{
    @Test fun onlySelectedSharedMemoryIsSent(){
        val rows=decodeSharedMemory(JSONArray().put(JSONObject().put("category","priorities").put("topic","Test").put("value","PRIVATE")))
        val day=LocalDate.of(2026,12,10)
        assertFalse(AiPlanner.context(State(),emptySet(),day,sharedMemory=rows).data.toString().contains("PRIVATE"))
        assertTrue(AiPlanner.context(State(),setOf(AiScope.SHARED_MEMORY),day,sharedMemory=rows).data.toString().contains("PRIVATE"))
    }
    @Test fun rejectsOversizedRecords(){
        assertTrue(runCatching{decodeSharedMemory(JSONArray().put(JSONObject().put("category","a").put("topic","b").put("value","x".repeat(4001))))}.isFailure)
    }
}
