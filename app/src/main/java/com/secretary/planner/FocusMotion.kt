package com.secretary.planner

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.runtime.State as MotionState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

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

// Layout immediately adopts its new constraints. Counter-rotate the contents
// from the previous orientation, taking the same short path from turn 3 to 0.
@Composable
internal fun Modifier.focusTurn(turns: Int): Modifier {
    val rotation = remember { Animatable(0f) }
    var previous by remember { mutableIntStateOf(turns) }
    LaunchedEffect(turns) {
        if (previous != turns) {
            previous = turns
            rotation.snapTo((rotation.value - 90f).coerceAtLeast(-180f))
            rotation.animateTo(0f, travel())
        }
    }
    return graphicsLayer {
        rotationZ = rotation.value
        val moving = (-rotation.value / 90f).coerceIn(0f, 1f)
        scaleX = 1f - .23f * moving
        scaleY = scaleX
        alpha = 1f - .65f * moving
    }
}
