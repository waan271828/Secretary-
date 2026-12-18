package com.secretary.planner

import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    @Test fun dragTracksTheFingerThenProgressivelyResists() {
        assertEquals(.55f, resistedDrag(.55f, false), .00001f)
        var last = 0f
        var slope = 1.01f
        for (i in 1..1000) {
            val x = i / 100f
            val y = resistedDrag(x, false)
            assertEquals(-y, resistedDrag(-x, false), .00001f)
            assertTrue(y >= last && y <= 1.15f)
            assertTrue((y - last) * 100 <= slope + .0001f)
            slope = (y - last) * 100
            last = y
        }
        assertTrue(resistedDrag(-100f, true) >= -.18f)
    }

    @Test fun swipeCanDisarmAndCannotOpenToolsForCompletedItems() {
        for (done in listOf(false, true)) {
            assertEquals(SwipeAction.Toggle, swipeAction(1f, done))
            assertEquals(SwipeAction.None, swipeAction(.99f, done))
            assertEquals(SwipeAction.None, swipeAction(-.99f, done))
            assertEquals(SwipeAction.None, swipeAction(0f, done))
        }
        assertEquals(SwipeAction.Tools, swipeAction(-1f, false))
        assertEquals(SwipeAction.None, swipeAction(-2f, true))
    }

    @Test fun pillReturnsToRestAndStaysBoundedAcrossFourTabs() {
        assertEquals(0f, pillStretch(2f, 2f), 0f)
        assertEquals(pillStretch(1f, 1.2f), pillStretch(1.2f, 1f), 0f)
        assertEquals(.36f, pillStretch(4f, 0f), 0f)
    }

    @Test fun clockBoundsIncludeTheLastTickOfALongSession() {
        assertEquals(1f, remainingFraction(61, 60), 0f)
        assertEquals(.5f, remainingFraction(30, 60), 0f)
        assertTrue(remainingFraction(1, 10800) > 0f)
        assertEquals(0f, remainingFraction(0, 0), 0f)
        assertEquals(0f, remainingFraction(-1, 60), 0f)
    }
}
