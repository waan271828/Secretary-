package com.secretary.planner

import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CategoryEffortTest {
    private val home=TaskCategory("@Home","Household")
    private val school=TaskCategory("STUDY","University")
    private val day=LocalDate.of(2026,12,12)
    private val task=Task(title="Reading",date=day,area=Area.STUDY,completed=setOf(day),details=TaskDetails(description="Chapter 3"))
    private val state=State(tasks=listOf(task),taskCategories=listOf(home,school))

    @Test fun renamedCategoriesSurviveBackupAndKeepHistory() {
        val restored=Store.decode(Store.encode(state))
        assertEquals(state,restored)
        assertEquals("University",task.categoryLabel(restored.taskCategories!!))
        val moved=restored.removeCategory(restored.taskCategories!!,school.key,home)
        val t=moved.tasks.single()
        assertEquals("Household",t.categoryLabel(moved.taskCategories!!))
        assertEquals(task.completed,t.completed)
        assertEquals(task.id,t.id)
        assertEquals("Chapter 3",t.details.description)
        assertEquals("Home",t.details.category)
        assertEquals(moved,Store.decode(Store.encode(moved)))
    }

    @Test fun preventOrphansAndLastCategoryDeletion() {
        assertTrue(runCatching {state.removeCategory(listOf(home,school),school.key,null)}.isFailure)
        assertTrue(runCatching {state.removeCategory(listOf(school),school.key,null)}.isFailure)
        assertTrue(runCatching {state.removeCategory(listOf(home,school),school.key,school)}.isFailure)
    }

    @Test fun effortOnlySentWhenSelected() {
        val input=JSONArray()
        assertFalse(responseBody("a",input,null,null).has("reasoning"))
        assertFalse(responseBody("a",input,null,"invalid").has("reasoning"))
        val body=responseBody("a",input,"plan","high")
        assertEquals("high",body.getJSONObject("reasoning").getString("effort"))
        assertEquals("plan",body.getString("instructions"))
        assertFalse(body.getBoolean("store"))
        assertNotEquals(effortKey("a","m"),effortKey("b","m"))
        assertNotEquals(effortKey("a","m"),effortKey("a","n"))
    }

    @Test fun respectAdvertisedModelCapabilities() {
        val model=JSONObject("""{"supported_reasoning_levels":[{"effort":"xhigh"},{"effort":"low"}]}""")
        assertEquals(listOf("low","xhigh"),modelEfforts(model))
        assertEquals(emptyList<String>(),modelEfforts(JSONObject().put("efforts",JSONArray())))
        assertEquals(listOf("low","medium","high"),modelEfforts(JSONObject()))
    }
}
