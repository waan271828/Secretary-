package com.secretary.planner

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset

@Composable
internal fun SwipeTask(
    modifier: Modifier, done: Boolean, toggle: () -> Unit, tools: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val currentToggle by rememberUpdatedState(toggle)
    val currentTools by rememberUpdatedState(tools)
    val haptic by rememberUpdatedState(rememberFeedback())
    val scope = rememberCoroutineScope()
    val settle = remember { Animatable(0f) }
    var returnJob by remember { mutableStateOf<Job?>(null) }
    var contact by remember { mutableStateOf<Float?>(null) }
    var action by remember { mutableStateOf(SwipeAction.None) }
    val offset = { contact ?: settle.value }
    val gesture = Modifier.pointerInput(done) {
        val threshold = 84.dp.toPx()
        var distance = 0f
        var origin = 0f
        fun release(commit: Boolean) {
            val result = action
            val from = offset()
            action = SwipeAction.None
            returnJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                settle.snapTo(from)
                contact = null
                settle.animateTo(0f, spring(.79f, 640f, visibilityThreshold = .001f))
            }
            if (commit) when (result) {
                SwipeAction.Toggle -> currentToggle()
                SwipeAction.Tools -> currentTools()
                else -> Unit
            }
        }
        detectHorizontalDragGestures(
            onDragStart = {
                returnJob?.cancel()
                origin = offset()
                contact = origin
                distance = 0f
            },
            onDragCancel = { release(false) },
            onDragEnd = { release(true) }
        ) { change, delta ->
            change.consume()
            distance += delta / threshold
            // Re-grab a moving row at its current location without inheriting its action.
            contact = resistedDrag(distance, done) + origin * (1f - abs(distance) * 2f).coerceAtLeast(0f)
            val next = swipeAction(distance, done)
            if (next != action) haptic.play(if (next == SwipeAction.None) Cue.Disarm else Cue.Arm)
            action = next
        }
    }
    Box(modifier.fillMaxWidth().then(gesture)) {
        val armed by animateFloatAsState(if (action != SwipeAction.None) 1f else 0f,
            response(), label = "Swipe threshold")
        val colors = MaterialTheme.colorScheme
        // Physical left/right match the original gestures in every locale.
        fun reveal(sign: Int) = Modifier.graphicsLayer {
            val amount = (offset() * sign).coerceIn(0f, 1f)
            alpha = ((amount - .2f) * 2.1f).coerceIn(0f, 1f)
            scaleX = .62f + .22f * amount + .32f * armed
            scaleY = scaleX
            translationX = sign * (amount * 42.dp.toPx() - size.width / 2)
        }
        Icon(if (done) Icons.AutoMirrored.Outlined.Undo else Icons.Outlined.CheckCircle, null,
            Modifier.align(AbsoluteAlignment.CenterLeft).then(reveal(1)).size(26.dp), tint = colors.primary)
        if (!done) Icon(Icons.Outlined.Schedule, null,
            Modifier.align(AbsoluteAlignment.CenterRight).then(reveal(-1)).size(26.dp), tint = colors.primary)
        // Position in the placement phase. Drawing, hit testing and accessibility
        // bounds now follow the same offset, without remeasuring the row.
        content(Modifier.absoluteOffset { IntOffset((offset() * 84.dp.toPx()).roundToInt(), 0) })
    }
}

@Composable
internal fun CompletionButton(done: Boolean, reminder: Boolean, label: String, toggle: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val ink = colors.primary
    val empty = colors.onSurfaceVariant
    val progress by animateFloatAsState(if (done) 1f else 0f, tween(245, easing = LinearOutSlowInEasing),
        label = "Task completion")
    IconToggleButton(checked = done, onCheckedChange = { toggle() }, interactionSource = source,
        modifier = Modifier.secretaryPress(source).semantics { contentDescription = label }) {
        if (reminder) Icon(Icons.Outlined.NotificationsNone, null,
            Modifier.graphicsLayer { alpha = (1f - progress * 3f).coerceIn(0f, 1f) }, tint = empty)
        Canvas(Modifier.size(24.dp)) {
            val p = progress.coerceIn(0f, 1f)
            val pulse = sin(p * Math.PI).toFloat()
            val unit = size.minDimension / 24f
            val radius = unit * (9f + 1.15f * pulse)
            val blend = (p * 2f).coerceAtMost(1f)
            val color = lerp(empty, ink, blend)
            if (pulse > 0f) drawCircle(ink, unit * (10f + p * 9f), alpha = pulse * .17f)
            drawCircle(color, radius, alpha = if (reminder) blend else 1f, style = Stroke(2f * unit))
            drawCircle(ink, radius, alpha = blend)
            val mark = ((p - .22f) / .78f).coerceIn(0f, 1f)
            fun segment(a: Offset, b: Offset, fraction: Float) {
                if (fraction > 0f) drawLine(colors.onPrimary, a, a + (b - a) * fraction.coerceAtMost(1f),
                    2.2f * unit, StrokeCap.Round)
            }
            val joint = Offset(10.5f, 15.5f) * unit
            segment(Offset(7f, 12f) * unit, joint, mark / .35f)
            segment(joint, Offset(17.5f, 8.5f) * unit, (mark - .35f) / .65f)
        }
    }
}
