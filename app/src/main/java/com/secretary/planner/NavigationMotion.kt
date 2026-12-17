package com.secretary.planner

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun DestinationPill(selected: Int, cell: Dp, width: Dp, color: Color) {
    val sign = layoutSign()
    val lead by animateFloatAsState(selected.toFloat(), spring(.94f, 825f), .001f, label = "Pill lead")
    val trail by animateFloatAsState(selected.toFloat(), spring(.92f, 460f), .001f, label = "Pill trail")
    Box(Modifier.graphicsLayer {
        val stretch = pillStretch(lead, trail)
        translationX = sign * ((lead + trail + 1f) * cell.toPx() - width.toPx()) / 2f
        translationY = 3.dp.toPx()
        scaleX = 1f + stretch
        scaleY = 1f - stretch * .32f
    }.size(width, 34.dp).background(color, CircleShape))
}

@Composable
internal fun DestinationIcon(icon: ImageVector, selected: Boolean, color: Color) {
    val emphasis by animateFloatAsState(if (selected) 1f else 0f, response(), label = "Tab emphasis")
    Icon(icon, null, Modifier.size(23.dp).graphicsLayer {
        scaleX = .94f + .12f * emphasis
        scaleY = scaleX
        translationY = -emphasis * 1.dp.toPx()
    }, tint = color)
}

@Composable
internal fun Modifier.disclosure(expanded: Boolean): Modifier {
    val angle by animateFloatAsState(if (expanded) 180f else 0f, response(), label = "Disclosure")
    return graphicsLayer { rotationZ = angle }
}
