package com.secretary.planner

import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay

@Composable internal fun FocusDisplay(
    window:Window,timer:FocusTimer,session:OpenFocus?=null,stopwatchId:String?=null,
    taskTitle:String?=null,close:()->Unit
){
    BackHandler(onBack=close)
    DisposableEffect(window){
        val decor=window.decorView
        val controller=WindowCompat.getInsetsController(window,decor)
        val previousBehavior=controller.systemBarsBehavior
        val previousBackground=decor.background
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose{
            controller.systemBarsBehavior=previousBehavior
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.setBackgroundDrawable(previousBackground)
        }
    }
    val running=session?.running ?: timer.running
    DisposableEffect(window,running){
        val flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val wasSet=window.attributes.flags and flag!=0
        if(running && !wasSet)window.addFlags(flag)
        onDispose{if(running && !wasSet)window.clearFlags(flag)}
    }
    val clockColors = if(MaterialTheme.colorScheme.background.luminance()<.35f) MaterialTheme.colorScheme
        else if(dynamicPalette && android.os.Build.VERSION.SDK_INT>=31)
            dynamicDarkColorScheme(androidx.compose.ui.platform.LocalContext.current)
        else secretaryScheme(true,accentChoice)
    val open=session!=null
    val seconds=session?.elapsed ?: timer.remaining
    val accent by animateColorAsState(if(open || timer.phase==Phase.FOCUS) clockColors.primary
        else clockColors.tertiary, tone(), label="Phase accent")
    val secondary=if(open || timer.phase==Phase.FOCUS)clockColors.tertiary else clockColors.primary
    val digits=remember(accent,secondary) {
        Brush.linearGradient(listOf(lerp(accent,Color.White,.76f),accent,secondary))
    }
    val assist=androidx.compose.ui.platform.LocalContext.current
        .getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
    var dim by remember { mutableStateOf(false) }
    var touch by remember { mutableIntStateOf(0) }
    LaunchedEffect(running,touch,timer.phase){
        dim=false
        if (running && assist?.isTouchExplorationEnabled!=true) {
            delay(6000)
            dim=true
        }
    }
    val brightness by animateFloatAsState(if(dim).67f else 1f,tween(if(dim)1200 else 180),label="Ambient dim")
    val offset by animateFloatAsState(if(running)((seconds/60)%7).toFloat()-3 else 0f,
        tween(1100),label="OLED drift")
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)
        .clickable(interactionSource=remember{MutableInteractionSource()},indication=null,
            onClickLabel=tr("Show controls","操作を表示")){touch++}
        .displayCutoutPadding().padding(horizontal=18.dp,vertical=8.dp),
        contentAlignment=Alignment.Center){
        val wide=maxWidth>maxHeight
        val compact=maxHeight<420.dp
        val width=if(wide)minOf(maxWidth*.81f,740.dp) else minOf(maxWidth,600.dp)
        val typeSize=minOf(if(wide)214f else 176f,maxHeight.value*(if(wide).39f else .26f)).toInt().coerceAtLeast(32)
        val controlHeight=if(compact)52.dp else 78.dp
        // No forced orientation. Keep the center of the digits fixed when the
        // controls dim, and follow the real window bounds after system rotation.
        Box(Modifier.fillMaxSize().drawWithCache {
            val fog=Brush.radialGradient(listOf(accent.copy(.105f),Color.Transparent),
                radius=size.minDimension*.59f,center=center)
            onDrawBehind { drawRect(fog,alpha=brightness) }
        })
        Column(Modifier.width(width).verticalScroll(rememberScrollState())
            .graphicsLayer {
                translationX=offset*1.3.dp.toPx()
                translationY=-offset*1.5.dp.toPx()
                alpha=brightness
            },horizontalAlignment=Alignment.CenterHorizontally){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Icon(when {
                    open -> SecretaryIcons.Timer
                    timer.phase==Phase.FOCUS -> SecretaryIcons.CenterFocusStrong
                    else -> SecretaryIcons.Coffee
                },null,Modifier.size(19.dp),tint=accent)
                Text(if(open)tr("Stopwatch","ストップウォッチ") else timer.phase.display(),
                    style=MaterialTheme.typography.titleMedium,color=accent)
            }
            Spacer(Modifier.height(if(compact)4.dp else 16.dp))
            ClockLabel(focusDigits(seconds,open),typeSize,digits)
            FocusHorizon(timer,open,running,accent,secondary,
                Modifier.fillMaxWidth(if(wide).65f else .86f).height(if(compact)26.dp else 48.dp),ambient=true)
            if(!taskTitle.isNullOrBlank() && (!compact || maxHeight>300.dp)) {
                Text(taskTitle,Modifier.fillMaxWidth(.9f),maxLines=if(compact)1 else 2,
                    overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center,
                    style=MaterialTheme.typography.bodyLarge,color=Color(0xffb7bbc6))
            }
            Spacer(Modifier.height(if(compact)8.dp else 36.dp))
            Box(Modifier.heightIn(min=controlHeight),contentAlignment=Alignment.Center){
                FocusPlay(running,session?.active ?: (timer.remaining!=timer.duration),{
                    touch++
                    if(session==null)timer.startPause()
                    else if(session.active)session.toggle()
                    else if(!stopwatchId.isNullOrBlank() && !timer.running && timer.remaining==timer.duration)
                        session.start(stopwatchId,java.time.LocalDate.now())
                },Modifier.widthIn(min=146.dp).graphicsLayer { alpha=if(dim).52f else 1f },darkTint=accent)
            }
        }
        MotionIconButton(close,modifier=Modifier.align(Alignment.TopEnd)
            .graphicsLayer { alpha=if(dim).42f else 1f }){
            Icon(SecretaryIcons.Close,tr("Close","閉じる"),tint=Color(0xffc2c6cf))
        }
    }
}
