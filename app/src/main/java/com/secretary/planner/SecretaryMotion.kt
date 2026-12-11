package com.secretary.planner

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

/** Shared motion tokens. Compose respects the system animator duration scale. */
internal val SecretaryEase=CubicBezierEasing(0.2f,0f,0f,1f)
internal fun <T> secretarySpring():SpringSpec<T> = spring(dampingRatio=0.82f,stiffness=Spring.StiffnessMediumLow)
internal fun <T> secretaryTween(duration:Int=260):TweenSpec<T> = tween(duration,easing=SecretaryEase)

@Composable internal fun Modifier.secretaryArrival(identity:Any?=Unit):Modifier {
    val progress=remember(identity){Animatable(0f)}
    LaunchedEffect(identity){progress.animateTo(1f,secretaryTween(180))}
    return graphicsLayer{
        val p=progress.value.coerceIn(0f,1f)
        alpha=.8f+.2f*p
        translationY=(1f-p)*5.dp.toPx()
        scaleX=0.985f+0.015f*p
        scaleY=scaleX
    }
}

@Composable internal fun Modifier.secretaryPress(source:MutableInteractionSource):Modifier{
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed)0.93f else 1f,secretarySpring(),label="press response")
    return graphicsLayer{scaleX=scale;scaleY=scale}
}

@Composable internal fun SecretaryPlayIcon(playing:Boolean){
    AnimatedContent(targetState=playing,transitionSpec={
        (fadeIn(secretaryTween(130))+scaleIn(secretarySpring(),initialScale=0.72f))
            .togetherWith(fadeOut(secretaryTween(90))+scaleOut(secretaryTween(110),targetScale=0.72f))
            .using(SizeTransform(clip=false))
    },label="play pause motion"){running->
        Icon(if(running)Icons.Filled.Pause else Icons.Rounded.PlayArrow,
            if(running)tr("Pause","一時停止")else tr("Start / resume","開始・再開"),Modifier.size(30.dp))
    }
}
