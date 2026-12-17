package com.secretary.planner

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
    @get:Rule val ui = createComposeRule()

    @Test fun swipeFollowsContactThenReturnsWithoutCommittingTwice() {
        var completed = 0
        var tools = 0
        // Use a fresh composition with no startup dialogs or asynchronous store.
        ui.setContent {
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                SwipeTask(Modifier.testTag("track"), false, { completed++ }, { tools++ }) { motion ->
                    Box(motion.size(180.dp, 72.dp).testTag("card"))
                }
            }
        }
        fun frame(ms: Long) {
            ui.mainClock.advanceTimeBy(ms)
            // Android dispatches traversal separately from the Compose animation clock.
            shadowOf(Looper.getMainLooper()).idle()
            ui.waitForIdle()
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
        frame(48)
        val held = left()
        assertTrue("rest=$rest, dragging=$held", held > rest)
        assertEquals(0, completed)
        track.performTouchInput { up() }
        frame(80)
        val returning = left()
        assertTrue("rest=$rest, dragging=$held, returning=$returning", returning > rest && returning < held)
        frame(600)
        assertEquals(rest, left(), .5f)
        assertEquals(1, completed)
        track.performTouchInput {
            down(Offset(width * .7f, center.y))
            moveTo(Offset(width * .2f, center.y))
            cancel()
        }
        frame(600)
        assertEquals(rest, left(), .5f)
        assertEquals(0, tools)
    }
}
