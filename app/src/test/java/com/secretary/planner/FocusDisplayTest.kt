package com.secretary.planner

import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

class FocusChoicesTest {
    @Test fun transitionsFollowTheFinishedPhaseEvenWhenChosenManually(){
        assertFalse(Phase.LONG.canAutoAdvance(0))
        assertTrue(Phase.SHORT.canAutoAdvance(60000))
        assertTrue(Phase.FOCUS.canAutoAdvance(0))
        assertFalse(Phase.FOCUS.canAutoAdvance(60001))
        assertFalse(Phase.SHORT.canAutoAdvance(-1))
    }

    @Test fun expiredSeriesAreHiddenButActiveRecurringTasksRemain(){
        val day=LocalDate.of(2026,12,14)
        val weekly=Task(title="Read",date=day.minusDays(8),repeat=Repeat.WEEKLY)
        val expired=weekly.copy(id="expired",until=day.minusDays(1))
        assertEquals(listOf(weekly),focusChoices(listOf(weekly,expired),day).map{it.task})
    }

    @Test fun countdownAndStopwatchHaveStableFormats(){
        assertEquals("00:00",focusDigits(-1,false))
        assertEquals("180:00",focusDigits(10800,false))
        assertEquals("01:01:02",focusDigits(3662,true))
        assertEquals("103:00:00",focusDigits(103*3600L,true))
    }

    @Test fun todayThenMissedOccurrencesThenInboxThenLater(){
        val day=LocalDate.of(2026,12,14)
        val weekly=Task(title="Review",date=day.minusDays(15),repeat=Repeat.WEEKLY)
        val morning=Task(title="Read",date=day,time=LocalTime.of(8,0))
        val daily=Task(title="Anki",date=day.minusDays(3),repeat=Repeat.DAILY)
        val inbox=Task(title="Inbox",date=day,unscheduled=true)
        val later=Task(title="Seminar",date=day.plusDays(1))
        val items=focusChoices(listOf(later,inbox,weekly,daily,morning,
            morning.copy(id="done",completed=setOf(day)),morning.copy(id="reminder",reminder=true),
            morning.copy(id="archived").withExtra(Extras(archived=true))),day)
        assertEquals(listOf(morning,daily,weekly,inbox,later),items.map{it.task})
        assertEquals(day.minusDays(1),items[2].date)
        assertEquals(FocusGroup.OVERDUE,items[2].group)
        assertEquals(FocusGroup.UNDATED,items[3].group)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CaptureTestApp::class,qualifiers="w360dp-h720dp")
class FocusDisplayTest {
    @get:Rule val ui=createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun fullscreenFitsThreeDigitsAndUsesSystemOrientation(){
        val activity=ui.activity
        var open by mutableStateOf(true)
        ui.runOnUiThread {
            val timer=FocusTimer(activity)
            timer.configure(180,5,15,4)
            activity.setContent{
                if(open)FocusDisplay(activity.window,timer){open=false}
            }
        }
        ui.onNodeWithContentDescription("Rotate display").assertDoesNotExist()
        ui.onNodeWithText("180:00").assertIsDisplayed()
        ui.onNodeWithContentDescription("Close").performClick()
        ui.onNodeWithText("180:00").assertDoesNotExist()
    }

    @Test fun fullScreenStopwatchUsesItsTaskAndLeavesCountdownIdle() {
        val activity=ui.activity
        val timer=FocusTimer(activity)
        val session=OpenFocus(activity)
        ui.runOnUiThread {
            activity.setContent {
                FocusDisplay(activity.window,timer,session,"seminar","Read notes") {}
            }
        }
        ui.onNodeWithText("00:00:00").assertIsDisplayed()
        ui.onNodeWithText("Read notes").assertIsDisplayed()
        ui.onNodeWithContentDescription("Play").performClick()
        ui.onNodeWithContentDescription("Pause").performClick()
        ui.runOnIdle {
            assertEquals("seminar",session.taskId)
            assertFalse(session.running)
            assertFalse(timer.running)
            assertEquals(timer.duration,timer.remaining)
            session.finish(timer)
        }
    }

    @Test fun pickerSearchRetainsOrderAndSelectsTask(){
        val day=LocalDate.now()
        val tasks=listOf(Task(title="Review later",date=day.plusDays(2)),
            Task(title="Inbox",date=day,unscheduled=true),
            Task(title="Review today",date=day),Task(title="Review missed",date=day.minusDays(1)))
        var result=""
        val activity=ui.activity
        ui.runOnUiThread{activity.setContent{FocusTaskPicker(tasks,"",{},{result=it})}}
        // A Dialog has a separate Android window. Its semantics can precede layout.
        ui.waitUntil(5000){ui.onNodeWithText("Today · 1").isDisplayed()}
        ui.onNodeWithText("Today · 1").assertIsDisplayed()
        ui.onNodeWithText("Review today").assertIsDisplayed()
        ui.onNodeWithText("Overdue · 1").assertIsDisplayed()
        ui.onNodeWithText("No date · 1").assertIsDisplayed()
        ui.onNode(hasSetTextAction()).performTextInput("Review")
        ui.onNodeWithText("Inbox").assertDoesNotExist()
        ui.onNode(hasSetTextAction()).performTextReplacement("No such task")
        ui.onNodeWithText("Clear search").performClick()
        ui.onNodeWithText("Inbox").assertIsDisplayed()
        ui.onNode(hasSetTextAction()).performTextInput("Review")
        ui.onNodeWithText("Review today").performClick()
        ui.runOnIdle{assertEquals(tasks[2].id,result)}
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CaptureTestApp::class,qualifiers="w360dp-h720dp")
class FocusNavigationTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun fullscreenReplacesTheFocusPage(){
        ui.waitUntil(15000){ui.onAllNodesWithText("Focus").fetchSemanticsNodes().isNotEmpty()}
        ui.onNodeWithText("Focus").performClick()
        ui.onNodeWithContentDescription("Full screen").performClick()
        ui.onNodeWithContentDescription("Rotate display").assertDoesNotExist()
        ui.onNodeWithContentDescription("Focus options").assertDoesNotExist()
        ui.runOnUiThread{ui.activity.onBackPressedDispatcher.onBackPressed()}
        ui.onNodeWithContentDescription("Full screen").assertIsDisplayed()
    }
}
