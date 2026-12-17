package com.secretary.planner

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.min

// Travel settles without bouncing text. Only small, directly manipulated controls rebound.
private val enterEase = CubicBezierEasing(.16f, .78f, .22f, 1f)
private val exitEase = CubicBezierEasing(.4f, 0f, .8f, .6f)
internal fun <T> travel() = spring<T>(dampingRatio = .94f, stiffness = 545f)
internal fun <T> response() = spring<T>(dampingRatio = .72f, stiffness = 760f)
internal fun <T> tone() = tween<T>(175, easing = FastOutSlowInEasing)

internal fun LazyItemScope.rowMotion() = Modifier.animateItem(
    fadeInSpec = tween(165, easing = enterEase), placementSpec = travel(),
    fadeOutSpec = tween(115, easing = exitEase)
)

internal fun AnimatedContentTransitionScope<*>.pageTransition(direction: Int, distance: Int): ContentTransform {
    val dx = direction * distance
    return (slideInHorizontally(travel()) { dx } + fadeIn(tween(175, 38, LinearOutSlowInEasing)))
        .togetherWith(slideOutHorizontally(tween(170, easing = FastOutLinearInEasing)) { -dx / 2 } +
            fadeOut(tween(105, easing = exitEase)))
        .using(SizeTransform(clip = true) { _, _ -> snap() })
}

@Composable
internal fun layoutSign() = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1

/** A single live destination retains ownership of focus, back handling and saved state. */
@Composable
internal fun Modifier.secretaryArrival(identity: Any? = Unit, direction: Int = 0): Modifier {
    val progress = remember(identity) { Animatable(0f) }
    val horizontal = direction * layoutSign()
    LaunchedEffect(progress) { progress.animateTo(1f, travel()) }
    return graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        val rest = 1f - p
        alpha = .46f + .54f * (1f - rest * rest)
        translationX = horizontal * rest * 26.dp.toPx()
        translationY = if (horizontal == 0) rest * 18.dp.toPx() else 0f
        scaleX = 1f - rest * .012f
        scaleY = scaleX
    }
}

/** Follow the Material interaction stream, including taps released within a single frame. */
@Composable
internal fun Modifier.secretaryPress(source: MutableInteractionSource): Modifier {
    val depth = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        var motion: Job? = null
        val contacts = mutableSetOf<PressInteraction.Press>()
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> contacts.add(event)
                is PressInteraction.Release -> contacts.remove(event.press)
                is PressInteraction.Cancel -> contacts.remove(event.press)
                else -> return@collect
            }
            val down = contacts.isNotEmpty()
            motion?.cancel()
            motion = launch {
                when {
                    down -> depth.animateTo(1f, spring(1f, 2250f))
                    event is PressInteraction.Cancel -> depth.animateTo(0f, spring(1f, 1300f))
                    // Give even very short taps a small impulse without delaying the click.
                    else -> depth.animateTo(0f, spring(.64f, 910f),
                        initialVelocity = 35f * (1f - depth.value).coerceIn(0f, 1f))
                }
            }
        }
    }
    return graphicsLayer {
        val compression = min(.072f, 4.dp.toPx() / size.width.coerceAtLeast(1f))
        scaleX = 1f - depth.value * compression
        scaleY = 1f - depth.value * min(.072f, compression * 1.35f)
    }
}

@Composable
internal fun MotionProgress(value: Float, modifier: Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val amount by animateFloatAsState(value.coerceIn(0f, 1f), travel(), visibilityThreshold = .0005f,
        label = "Report value")
    LinearProgressIndicator(progress = { amount.coerceIn(0f, 1f) }, modifier = modifier, color = color)
}

/** One glyph and one accessible action throughout, even when reversed mid-morph.
 * Two adjoining pieces of a triangle separate and straighten into pause bars. */
@Composable
internal fun SecretaryPlayIcon(
    playing: Boolean, modifier: Modifier = Modifier.size(30.dp),
    tint: Color = LocalContentColor.current, playLabel: String = tr("Start / resume","開始・再開")
) {
    val label = if (playing) tr("Pause","一時停止") else playLabel
    val amount by animateFloatAsState(if (playing) 1f else 0f, travel(), label = "Play to pause")
    val path = remember { Path() }
    Canvas(modifier.semantics { contentDescription = label }) {
        val t = amount.coerceIn(0f, 1f)
        val unit = size.minDimension / 24f
        fun edge(start: Float, end: Float) = (start + (end - start) * t) * unit
        fun bar(x1: Float, x2: Float, y1: Float, y2: Float) {
            path.reset()
            path.moveTo(x1, y1)
            path.lineTo(x2, y2)
            path.lineTo(x2, size.height - y2)
            path.lineTo(x1, size.height - y1)
            path.close()
            drawPath(path, tint)
            drawPath(path, tint, style = Stroke(1.45f * unit, join = StrokeJoin.Round))
        }
        bar(edge(7f, 6.5f), edge(13f, 10f), edge(4.5f, 5f), edge(8.25f, 5f))
        bar(edge(13f, 14f), edge(19f, 17.5f), edge(8.25f, 5f), edge(12f, 5f))
    }
}
