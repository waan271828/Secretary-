@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.secretary.planner

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.*

internal fun focusDigits(seconds:Long, stopwatch:Boolean):String {
    val s=seconds.coerceAtLeast(0L)
    return if(stopwatch) String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,(s/60)%60,s%60)
        else String.format(Locale.ROOT,"%02d:%02d",s/60,s%60)
}

@Composable internal fun ClockLabel(value:String, maxSize:Int, ink:Brush) {
    val measurer=rememberTextMeasurer()
    val style=MaterialTheme.typography.displayLarge.copy(fontFeatureSettings="tnum",fontSize=maxSize.sp,
        lineHeight=(maxSize*1.13f).sp,letterSpacing=(-maxSize*.028f).sp,fontWeight=FontWeight.Medium,
        textAlign=TextAlign.Center)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Reserve the widest number at this digit count; never refit per tick.
        val sample=remember(value.length,style,measurer) {
            (0..9).maxOf { n ->
                val line=value.map { if(it.isDigit()) ('0'+n) else it }.joinToString("")
                measurer.measure(line,style,softWrap=false).size.width
            }
        }
        val scale=(constraints.maxWidth.toFloat()*.97f/sample.coerceAtLeast(1)).coerceIn(.05f,1f)
        val size=maxSize*scale
        Text(value,modifier=Modifier.fillMaxWidth(),style=style.copy(brush=ink,fontSize=size.sp,
            lineHeight=(size*1.14f).sp,letterSpacing=(-size*.028f).sp),maxLines=1,softWrap=false)
    }
}

/** The light point tracks elapsed time. An open session has no artificial
 * endpoint. Read both clocks in draw so ticks do not remeasure text. */
@Composable internal fun FocusHorizon(timer:FocusTimer, stopwatch:Boolean, running:Boolean,
    tint:Color, companion:Color, modifier:Modifier=Modifier, ambient:Boolean=false) {
    val fraction=if(stopwatch) null else focusProgress(timer)
    val motion=ValueAnimator.areAnimatorsEnabled()
    val phase=if(running && motion) rememberInfiniteTransition(label="Current").animateFloat(
        0f, 2f*PI.toFloat(), infiniteRepeatable(tween(if(ambient) 13000 else 6800,easing=LinearEasing)),label="Tide")
        else null
    val amplitude by animateFloatAsState(if(running) 1f else .40f,travel(),label="Energy")
    val flare=MaterialTheme.colorScheme.spectrum()?.highlight ?: Color.Cyan
    val ink=remember(tint,companion,flare){Brush.horizontalGradient(listOf(companion,tint,lerp(tint,flare,.5f)))}
    val path=remember{Path()}
    Canvas(modifier){
        val pad=6.dp.toPx()
        val span=(size.width-2*pad).coerceAtLeast(1f)
        val t=phase?.value ?: 0f
        val p=if(stopwatch) .5f + .39f*sin(t) else (1f-(fraction?.value ?: 1f)).coerceIn(0f,1f)
        val scale=size.height*.32f*amplitude
        fun level(x:Float):Float {
            val a=x*PI.toFloat()
            return center.y+sin(a)*scale*(.66f*sin(3f*a-t)+.34f*sin(5f*a+t))
        }
        path.reset()
        for(i in 0..88) {
            val x=i/88f
            if(i==0)path.moveTo(pad,level(x)) else path.lineTo(pad+span*x,level(x))
        }
        val point=Offset(pad+span*p,level(p))
        val line=Stroke(2.4.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round)
        drawPath(path,ink,alpha=.10f,style=Stroke(9.dp.toPx(),cap=StrokeCap.Round))
        drawPath(path,ink,alpha=if(stopwatch) .86f else .34f,style=line)
        if(!stopwatch)clipRect(right=point.x){drawPath(path,ink,style=line)}
        val glow=lerp(companion,tint,p)
        drawCircle(glow.copy(.13f),10.dp.toPx(),point)
        drawCircle(glow,4.6.dp.toPx(),point)
        drawCircle(Color.White.copy(.85f),1.8.dp.toPx(),point)
    }
}

@Composable internal fun FocusPlay(running:Boolean, paused:Boolean, onPlay:()->Unit,
    modifier:Modifier=Modifier, enabled:Boolean=true, darkTint:Color?=null) {
    val feedback=rememberFeedback()
    val colors=if(darkTint==null)actionColors() else
        ButtonDefaults.buttonColors(containerColor=darkTint.copy(.16f),contentColor=darkTint)
    val label=when {
        running -> tr("Pause","一時停止")
        paused -> tr("Resume","再開")
        else -> tr("Start","開始")
    }
    MotionButton(onClick={feedback.play(if(running)Cue.Stop else Cue.Start);onPlay()},
        modifier=modifier.heightIn(min=54.dp),enabled=enabled,colors=colors,
        contentPadding=PaddingValues(horizontal=14.dp,vertical=10.dp)) {
        SecretaryPlayIcon(running,Modifier.size(22.dp),playLabel=if(paused) label else tr("Play","開始"))
        Spacer(Modifier.width(8.dp))
        Text(label,style=MaterialTheme.typography.titleMedium,maxLines=1)
    }
}
