package com.secretary.planner

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ObsidianMarkdownTest {
    private val day=LocalDate.of(2026,12,17)
    @Test fun importsUncheckedUniqueItemsOutsideCode(){
        val md="- [ ] Study\n- [x] Already done\n  * [ ] Write notes\n- [ ] write notes\n```md\n- [ ] Sample\n```\n1. [ ] Read\n"
        assertEquals(listOf("Write notes","Read"),ObsidianMarkdown.taskTitles(md,listOf(Task(title="Study",date=day))))
    }
    @Test fun exportUsesCheckboxesAndDoesNotRevealCheckinNotes(){
        val state=State(tasks=listOf(Task(title="One",date=day,completed=setOf(day)),Task(title="Two",date=day,time=java.time.LocalTime.NOON)),checkins=listOf(Checkin(day,5,5,8.0,"private notes")))
        val md=ObsidianMarkdown.export(state,day,25,emptyList())
        assertTrue(md.contains("- [x] One"))
        assertTrue(md.contains("- [ ] Two"))
        assertTrue(md.contains("Completed tasks: 1"))
        assertFalse(md.contains("private notes"))
        assertTrue(ObsidianMarkdown.taskTitles(md,state.tasks).isEmpty())
    }
}
