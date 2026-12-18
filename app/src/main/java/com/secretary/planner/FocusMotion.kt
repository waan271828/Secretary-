package com.secretary.planner

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.runtime.State as MotionState

/** Animate only the painted progress. Session time and completion stay with FocusTimer.
 * Each tick heads for the next second boundary. Correct for a late tick after resume. */
@Composable
internal fun focusProgress(timer: FocusTimer): MotionState<Float> {
    val seconds = timer.remaining
    val running = timer.running
    val duration = timer.duration
    val end = timer.end
    val now = remainingFraction(seconds, duration)
    val progress = remember { Animatable(now, visibilityThreshold = .00001f) }
    LaunchedEffect(seconds, running, duration, end) {
        when {
            !running -> progress.animateTo(now, tween(260, easing = FastOutSlowInEasing))
            seconds <= 0 -> progress.snapTo(0f)
            else -> {
                val boundary = end - (seconds - 1) * 1000L
                val millis = (boundary - System.currentTimeMillis()).coerceIn(1L, 1000L).toInt()
                progress.animateTo(remainingFraction(seconds - 1, duration), tween(millis, easing = LinearEasing))
            }
        }
    }
    return progress.asState()
}
