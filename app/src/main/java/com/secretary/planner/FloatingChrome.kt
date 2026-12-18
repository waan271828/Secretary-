package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp

/** Keep Scaffold's measured dock height stable. The composer reserves the larger
 * of the dock and the keyboard via consumeWindowInsets + imePadding. */
@Composable
internal fun Modifier.retreatWithKeyboard(): Modifier {
    val keyboard = WindowInsets.ime
    val bars = WindowInsets.navigationBars
    return layout { measurable, constraints ->
        val dock = measurable.measure(constraints)
        val density = this
        layout(dock.width, dock.height) {
            val offset = (keyboard.getBottom(density) - bars.getBottom(density)).coerceAtLeast(0)
            if (offset < dock.height) dock.placeRelativeWithLayer(0, offset) {
                alpha = 1f - offset.toFloat() / dock.height.coerceAtLeast(1)
            }
        }
    }
}

internal val LocalDockPadding = staticCompositionLocalOf<PaddingValues> { PaddingValues() }

/** Fold the welcome shortcuts pixel-for-pixel as the composer rises. Keep
 * their natural height for measurement so text doesn't reflow mid-gesture. */
@Composable
internal fun Modifier.foldWithKeyboard(keyboard: WindowInsets = WindowInsets.ime): Modifier {
    val padding = LocalDockPadding.current
    return layout { measurable, constraints ->
        val shortcuts = measurable.measure(constraints)
        val travel = (keyboard.getBottom(this) - padding.calculateBottomPadding().roundToPx()).coerceAtLeast(0)
        val remaining = (shortcuts.height - travel).coerceAtLeast(0)
        val densityThreshold = 112.dp.toPx()
        layout(shortcuts.width, remaining) {
            if (remaining > 0 && travel < densityThreshold) shortcuts.placeRelativeWithLayer(0, 0) {
                clip = true
                alpha = (1f - travel / densityThreshold).coerceIn(0f, 1f)
            }
        }
    }
}

/** Mask only the scrolling layer. The live background is visible around the
 * corners of both floating controls, even while a tall row passes behind. */
internal fun Modifier.featherViewport(top: Boolean = false): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val edge = minOf(28.dp.toPx(), size.height * .25f)
        val fade = Brush.verticalGradient(listOf(Color.Black, Color.Transparent),
            startY = size.height - edge, endY = size.height)
        val start = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = edge)
        onDrawWithContent {
            drawContent()
            if (top) drawRect(start, blendMode = BlendMode.DstIn)
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    }
