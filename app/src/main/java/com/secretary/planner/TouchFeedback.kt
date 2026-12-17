package com.secretary.planner

import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants as H
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal enum class Cue { Select, Step, Arm, Disarm, Hold, Start, Stop, Confirm, Undo, Reject }
internal enum class FeedbackMode { Off, Essential, Full }
private const val key = "touchFeedback"

private fun SharedPreferences.feedbackMode() =
    FeedbackMode.entries.firstOrNull { it.name == getString(key, null) } ?: FeedbackMode.Full

// Let Android choose the actuator waveform and honor device settings. Avoid raw vibration,
// background notifications and time-based vibration sequences on older hardware.
internal fun feedbackCode(cue: Cue, mode: FeedbackMode): Int? {
    if (mode == FeedbackMode.Off) return null
    if (mode == FeedbackMode.Essential && cue in setOf(Cue.Select, Cue.Step, Cue.Disarm)) return null
    return when (cue) {
        Cue.Select -> if (Build.VERSION.SDK_INT >= 34) H.SEGMENT_TICK else H.CLOCK_TICK
        Cue.Step -> if (Build.VERSION.SDK_INT >= 34) H.SEGMENT_FREQUENT_TICK else H.CLOCK_TICK
        Cue.Arm -> if (Build.VERSION.SDK_INT >= 34) H.GESTURE_THRESHOLD_ACTIVATE else H.CLOCK_TICK
        Cue.Disarm -> if (Build.VERSION.SDK_INT >= 34) H.GESTURE_THRESHOLD_DEACTIVATE else null
        Cue.Start -> if (Build.VERSION.SDK_INT >= 34) H.TOGGLE_ON else H.VIRTUAL_KEY
        Cue.Stop -> if (Build.VERSION.SDK_INT >= 34) H.TOGGLE_OFF else H.CLOCK_TICK
        Cue.Hold -> H.LONG_PRESS
        Cue.Confirm -> if (Build.VERSION.SDK_INT >= 30) H.CONFIRM else H.VIRTUAL_KEY
        Cue.Undo -> if (Build.VERSION.SDK_INT >= 30) H.GESTURE_END else H.CLOCK_TICK
        Cue.Reject -> if (Build.VERSION.SDK_INT >= 30) H.REJECT else H.LONG_PRESS
    }
}

internal class TouchFeedback(private val view: View) {
    private val prefs = DeviceFeatures.prefs(view.context)
    private var lastLight = -100L

    fun play(cue: Cue) {
        val code = feedbackCode(cue, prefs.feedbackMode()) ?: return
        if (!view.isAttachedToWindow || !view.isHapticFeedbackEnabled) return
        // Keep rapid dragging across discrete steps from becoming a continuous buzz.
        if (cue == Cue.Step || cue == Cue.Arm || cue == Cue.Disarm) {
            val now = SystemClock.uptimeMillis()
            if (now - lastLight < 45L) return
            lastLight = now
        }
        view.performHapticFeedback(code)
    }
}

@Composable
internal fun rememberFeedback(): TouchFeedback {
    val view = LocalView.current
    return remember(view) { TouchFeedback(view) }
}

@Composable
internal fun TouchSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,
                         modifier: Modifier = Modifier, enabled: Boolean = true) {
    val feedback = rememberFeedback()
    Switch(checked, { next ->
        if (checked != next) feedback.play(if (next) Cue.Start else Cue.Stop)
        onCheckedChange(next)
    }, modifier = modifier, enabled = enabled)
}

@Composable
internal fun TouchSlider(value: Float, onValueChange: (Float) -> Unit,
                         valueRange: ClosedFloatingPointRange<Float>, steps: Int,
                         onValueChangeFinished: (() -> Unit)? = null) {
    val feedback = rememberFeedback()
    fun stop(v: Float) = ((v - valueRange.start) * (steps + 1) /
        (valueRange.endInclusive - valueRange.start)).roundToInt()
    var previous by remember(valueRange, steps) { mutableIntStateOf(stop(value)) }
    SideEffect { previous = stop(value) }
    Slider(value, { next ->
        val index = stop(next)
        if (index != previous) {
            previous = index
            feedback.play(Cue.Step)
        }
        onValueChange(next)
    }, valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedbackPreferences(prefs: SharedPreferences) {
    var mode by remember(prefs) { mutableStateOf(prefs.feedbackMode()) }
    val feedback = rememberFeedback()
    Text(tr("Touch feedback","触覚フィードバック"), style=MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        FeedbackMode.entries.forEach { option ->
            FilterChip(selected=mode == option, onClick={
                prefs.edit().putString(key, option.name).apply()
                mode = option
                feedback.play(Cue.Confirm)
            }, label={ Text(when (option) {
                FeedbackMode.Off -> tr("Off","オフ")
                FeedbackMode.Essential -> tr("Essential","重要な操作")
                FeedbackMode.Full -> tr("Full","すべて")
            }) }, shape=androidx.compose.foundation.shape.CircleShape)
        }
    }
    Text(tr("Full adds ticks for tabs, filters and sliders. Follows Android touch settings.",
        "「すべて」ではタブ、フィルター、スライダーも振動します。Android の触覚設定に従います。"),
        style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
}
