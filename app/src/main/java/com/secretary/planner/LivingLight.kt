package com.secretary.planner

import android.animation.ValueAnimator
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

// Read the clock only during drawing. Each shader is cached until size or colors
// change. Translate the canvas under the shader without remeasuring any text.
@Composable
private fun lightPhase(enabled:Boolean=ValueAnimator.areAnimatorsEnabled()): androidx.compose.runtime.State<Float> {
    if(!enabled) return remember { mutableFloatStateOf(.16f) }
    return rememberInfiniteTransition(label="Light").animateFloat(0f, 6.2831855f,
        infiniteRepeatable(tween(10200,easing=LinearEasing)),label="Drift")
}

@Composable
internal fun Modifier.colorWash(featured:Boolean=false, animated:Boolean=ValueAnimator.areAnimatorsEnabled()):Modifier {
    val c=MaterialTheme.colorScheme
    val dark=c.background.luminance()<.35f
    val phase=lightPhase(animated)
    return drawWithCache {
        val w=size.width.coerceAtLeast(1f)
        val h=size.height.coerceAtLeast(1f)
        val radius=if(featured)w*.88f else minOf(w*1.24f,h*.78f,750.dp.toPx()).coerceAtLeast(1f)
        val a=if(dark)lerp(c.primary,c.inversePrimary,.68f) else lerp(c.primary,Color.White,.22f)
        val b=if(dark)lerp(c.tertiary,c.inversePrimary,.40f) else c.tertiary
        val strength=if(featured) (if(dark).48f else .29f) else if(dark).60f else .36f
        fun cloud(color:Color,alpha:Float)=Brush.radialGradient(
            0f to color.copy(alpha),.48f to color.copy(alpha*.57f),1f to color.copy(0f),
            center=Offset.Zero,radius=radius)
        val primary=cloud(a,strength)
        val soft=cloud(b,strength*.60f)
        val haze=cloud(lerp(a,b,.55f), strength*.42f)
        val beam=cloud(lerp(a,Color(0xff71dfff),.52f),strength*.95f)
        onDrawBehind {
            val t=phase.value
            drawRect(if(featured)c.surfaceContainerLow else c.background)
            clipRect {
                fun glow(brush:Brush,x:Float,y:Float,sx:Float,sy:Float) {
                    translate(x,y){scale(sx,sy,Offset.Zero){drawCircle(brush,radius,Offset.Zero)}}
                }
                if(featured) {
                    glow(primary,w*(.68f+.38f*sin(t)),h*(.8f+.24f*cos(t)),.85f,.59f)
                    glow(soft,w*(.25f+.35f*cos(t)),h*(.91f+.19f*sin(t)),.77f,.59f)
                    glow(beam,w*(.50f+.45f*sin(2*t)),h*1.02f,.63f,.18f)
                } else {
                    // Keep light moving in the exposed gutters and upper third,
                    // even when the lower half is covered by a menu or keyboard.
                    glow(haze,w*(.5f+.57f*cos(t)),h*(.29f+.14f*sin(t)),.87f,.69f)
                    glow(soft,w*(.56f+.53f*cos(t)),h*(.76f+.19f*sin(t)),.91f,.74f)
                    glow(primary,w*(.43f+.53f*sin(t)),h*(.90f+.12f*cos(t)),.94f,.73f)
                    glow(beam,w*(.5f+.5f*cos(2*t)),h*(.97f+.08f*sin(2*t)),.70f,.46f)
                }
            }
        }
    }
}

@Composable
internal fun Modifier.lightPool():Modifier {
    val c=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(32.dp)
    return clip(shape).colorWash(true).border(1.dp,Brush.verticalGradient(
        listOf(c.onBackground.copy(.05f),Color.Transparent,c.primary.copy(.26f))),shape)
}

@Composable
internal fun Modifier.litInput(active:Boolean):Modifier {
    val c=MaterialTheme.colorScheme
    val dark=c.background.luminance()<.35f
    val phase=lightPhase()
    val focus by animateFloatAsState(if(active)1f else 0f,spring(.82f,440f),label="Field lift")
    val shape=RoundedCornerShape(32.dp)
    return padding(horizontal=4.dp,vertical=5.dp).graphicsLayer {
        translationY=-focus*4.dp.toPx()
        scaleX=.98f+.02f*focus
        scaleY=.985f+.015f*focus
    }.shadow(7.dp,shape,ambientColor=c.primary.copy(.28f),spotColor=c.primary.copy(.28f))
        .clip(shape).background(if(dark)Color(0xF51B1B1D)else Color.White.copy(.95f))
        .drawWithCache {
            val w=size.width.coerceAtLeast(1f)
            val h=size.height.coerceAtLeast(1f)
            val glow=Brush.radialGradient(listOf(lerp(c.primary,Color.Cyan,.26f),c.primary.copy(.6f),
                c.tertiary.copy(.15f),Color.Transparent),Offset.Zero,w*.72f)
            val rim=Brush.verticalGradient(listOf(Color.White.copy(.10f),Color.Transparent,
                c.primary.copy(.84f),Color.White.copy(.92f)))
            onDrawBehind {
                translate(w*(.50f+.31f*sin(phase.value*2)),h*1.04f) {
                    scale(1f,h/w*(.48f+.47f*focus),Offset.Zero) {
                        drawCircle(glow,w*.72f,Offset.Zero,alpha=(.17f+.73f*focus)*(if(dark)1f else .57f))
                    }
                }
                drawRoundRect(rim,cornerRadius=CornerRadius(32.dp.toPx()),alpha=.26f+.72f*focus,
                    style=Stroke((1+focus*2).dp.toPx()))
            }
        }.animateContentSize(travel())
}

@Composable
internal fun Modifier.floatingField():Modifier {
    var active by remember { mutableStateOf(false) }
    val fraction by animateFloatAsState(if(active)1f else 0f,spring(.80f,510f),label="Field focus")
    return onFocusChanged { active=it.hasFocus }.graphicsLayer {
        scaleX=.984f+fraction*.016f
        translationY=-fraction*3.dp.toPx()
    }.animateContentSize(travel())
}

@Composable
internal fun Prism(sizeDp:Int=42) {
    val c=MaterialTheme.colorScheme
    val t=lightPhase()
    Canvas(Modifier.size(sizeDp.dp)) {
        val brush=Brush.sweepGradient(listOf(c.primary,lerp(c.primary,Color.Cyan,.55f),c.tertiary,
            lerp(c.tertiary,Color(0xffffb55c),.54f),c.primary))
        val r=size.minDimension*.40f
        rotate(t.value*57.296f) {
            val path=Path()
            for (i in 0..80) {
                val a=i*.07854f
                val radius=r*(1f+.16f*cos(a*4f+t.value))
                val x=center.x+radius*cos(a)
                val y=center.y+radius*sin(a)
                if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
            }
            path.close()
            drawPath(path,brush,style=Stroke(r*.42f))
            drawCircle(brush,r*.28f)
        }
    }
}

/** Slice a live row along a diagonal. The two clips carry the actual content,
 * then small facets scatter with initial velocity, drag and downward acceleration. */
@Composable
internal fun Modifier.iceCut(trigger:Boolean, animated:Boolean=ValueAnimator.areAnimatorsEnabled()):Modifier {
    if(!trigger || !animated)return this
    val p=remember { Animatable(0f) }
    LaunchedEffect(Unit){ p.animateTo(1f,tween(385,easing=LinearEasing)) }
    val c=MaterialTheme.colorScheme
    return graphicsLayer { alpha=1f-((p.value-.55f)/.45f).coerceIn(0f,1f) }.drawWithCache {
        val w=size.width
        val h=size.height
        val start=h*.82f
        val rise=h*.66f
        val top=Path().apply{moveTo(0f,0f);lineTo(w,0f);lineTo(w,start-rise);lineTo(0f,start);close()}
        val bottom=Path().apply{moveTo(0f,start);lineTo(w,start-rise);lineTo(w,h);lineTo(0f,h);close()}
        val blade=Brush.linearGradient(listOf(c.primary,Color.White,c.tertiary))
        val facet=Path().apply { moveTo(-4.dp.toPx(),0f);lineTo(4.dp.toPx(),-2.dp.toPx());lineTo(0f,3.dp.toPx());close() }
        onDrawWithContent {
            val time=p.value
            val split=((time-.18f)/.82f).coerceIn(0f,1f)
            val d=split*(2f-split)
            val px=1.dp.toPx()
            for(side in -1..1 step 2) {
                withTransform({
                    translate(side*d*15*px,side*d*9*px+split*split*6*px)
                    rotate(-side*2.3f*d,center)
                    clipPath(if(side<0)top else bottom)
                }) { this@onDrawWithContent.drawContent() }
            }
            val end=(time/.24f).coerceAtMost(1f)
            val tail=((time-.20f)/.37f).coerceIn(0f,1f)
            val a=Offset(w*tail,start-rise*tail)
            val b=Offset(w*end,start-rise*end)
            if(tail<end) {
                drawLine(blade,a,b,14.dp.toPx(),StrokeCap.Round,alpha=.23f)
                drawLine(blade,a,b,3.dp.toPx(),StrokeCap.Round)
                drawLine(Color.White,a,b,1.dp.toPx(),StrokeCap.Round)
            }
            for(i in 1..19){
                val f=i/20f
                val age=((time-.23f*f)/.76f).coerceIn(0f,1f)
                if(age<=0 || age>=1)continue
                val k=age*(2-age)
                val x=f*w+sin(i*17f)*k*24.dp.toPx()
                val y=start-rise*f+(if(i%2==0)1 else -1)*k*(12+i*7%22).dp.toPx()+age*age*22.dp.toPx()
                translate(x,y){rotate(i*58f+age*210f,Offset.Zero){
                    drawPath(facet,when(i%3){0->c.primary;1->c.tertiary;else->Color.White},alpha=1-age)
                }}
            }
        }
    }
}
