package com.secretary.planner

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], application=CaptureTestApp::class, qualifiers="w360dp-h720dp")
class MotionFrameTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun swipeFollowsContactThenReturnsWithoutCommittingTwice() {
        var completed = 0
        var tools = 0
        val activity = ui.activity
        ui.runOnUiThread {
            activity.setContent {
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                    SwipeTask(Modifier.testTag("track"), false, { completed++ }, { tools++ }) { motion ->
                        Box(motion.size(180.dp, 72.dp).testTag("card"))
                    }
                }
            }
        }
        val track = ui.onNodeWithTag("track")
        fun left() = ui.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot.left
        val rest = left()
        ui.mainClock.autoAdvance = false
        track.performTouchInput {
            down(Offset(width * .2f, center.y))
            moveTo(Offset(width * .35f, center.y))
            moveTo(Offset(width * .5f, center.y))
            moveTo(Offset(width * .65f, center.y))
        }
        ui.mainClock.advanceTimeBy(48)
        val held = left()
        assertTrue("rest=$rest, dragging=$held", held > rest)
        assertEquals(0, completed)
        track.performTouchInput { up() }
        ui.mainClock.advanceTimeBy(80)
        val returning = left()
        assertTrue("rest=$rest, dragging=$held, returning=$returning", returning > rest && returning < held)
        ui.mainClock.advanceTimeBy(600)
        assertEquals(rest, left(), .5f)
        assertEquals(1, completed)
        track.performTouchInput {
            down(Offset(width * .7f, center.y))
            moveTo(Offset(width * .2f, center.y))
            cancel()
        }
        ui.mainClock.advanceTimeBy(600)
        assertEquals(rest, left(), .5f)
        assertEquals(0, tools)
    }
}
