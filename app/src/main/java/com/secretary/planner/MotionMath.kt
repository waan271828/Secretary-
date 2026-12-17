package com.secretary.planner

import kotlin.math.abs
import kotlin.math.sign

internal enum class SwipeAction { None, Toggle, Tools }

// Input and output use units of one action threshold. A 1:1 start joins a
// rational curve with matching slope and an asymptote at 1.15 thresholds.
internal fun resistedDrag(distance: Float, done: Boolean): Float {
    val x = abs(distance)
    if (done && distance < 0f) return -.18f * x / (.18f + x)
    if (x <= .55f) return distance
    val extra = x - .55f
    return sign(distance) * (.55f + .6f * extra / (.6f + extra))
}

internal fun swipeAction(distance: Float, done: Boolean) = when {
    distance >= 1f -> SwipeAction.Toggle
    distance <= -1f && !done -> SwipeAction.Tools
    else -> SwipeAction.None
}

// Travel in slots so a change in window width never sends the pill off screen.
internal fun pillStretch(lead: Float, trail: Float) = (abs(lead - trail) * .55f).coerceAtMost(.36f)

internal fun remainingFraction(seconds: Long, duration: Long) =
    (seconds.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
