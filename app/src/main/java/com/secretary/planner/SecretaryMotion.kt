package com.secretary.planner

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

/** Shared motion tokens. Compose respects the system animator duration scale. */
internal val SecretaryEase=CubicBezierEasing(0.18f,0.0f,0.0f,1.0f)
internal fun <T> secretarySpring():SpringSpec<T> = spring(dampingRatio=0.9f,stiffness=420f)
internal fun <T> secretaryTween(duration:Int=240):TweenSpec<T> = tween(duration,easing=SecretaryEase)

@Composable internal fun Modifier.secretaryArrival(identity:Any?=Unit):Modifier {
    val progress=remember(identity){Animatable(0f)}
    LaunchedEffect(identity){progress.animateTo(1f,secretaryTween(255))}
    return graphicsLayer{
        val p=progress.value.coerceIn(0f,1f)
        alpha=.88f+.12f*p
        translationY=(1f-p)*10.dp.toPx()
        scaleX=0.99f+0.01f*p
        scaleY=scaleX
    }
}

@Composable internal fun Modifier.secretaryPress(source:MutableInteractionSource):Modifier{
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed)0.965f else 1f,
        animationSpec=if(pressed) spring(dampingRatio=1f,stiffness=1000f) else spring(dampingRatio=.83f,stiffness=540f),label="press response")
    return graphicsLayer{scaleX=scale;scaleY=scale}
}

@Composable internal fun SecretaryPlayIcon(playing:Boolean,modifier:Modifier=Modifier.size(30.dp),tint:Color=LocalContentColor.current,playLabel:String=tr("Start / resume","開始・再開")){
    AnimatedContent(targetState=playing,transitionSpec={
        (fadeIn(secretaryTween(180))+scaleIn(secretarySpring(),initialScale=0.82f))
            .togetherWith(fadeOut(secretaryTween(110))+scaleOut(secretaryTween(140),targetScale=0.82f))
            .using(SizeTransform(clip=false))
    },label="play pause motion"){running->
        Icon(if(running)Icons.Filled.Pause else Icons.Rounded.PlayArrow,
            if(running)tr("Pause","一時停止")else playLabel,modifier,tint=tint)
    }
}
