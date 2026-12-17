package com.secretary.planner

import android.graphics.drawable.ColorDrawable
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.Locale

// Rotate only the timer canvas so it also works with system rotation locked.
private fun Modifier.sideways(turns:Int)=if(turns==0)this else layout{measurable,bounds->
    val rotated=turns%2!=0
    val size=if(rotated)Constraints.fixed(bounds.maxHeight,bounds.maxWidth) else bounds
    val child=measurable.measure(size)
    layout(bounds.maxWidth,bounds.maxHeight){
        child.placeWithLayer((bounds.maxWidth-child.width)/2,(bounds.maxHeight-child.height)/2){
            rotationZ=90f*turns
        }
    }
}

@Composable internal fun FocusDisplay(window:Window,timer:FocusTimer,turns:Int,rotate:()->Unit,close:()->Unit){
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
    val running=timer.running
    DisposableEffect(window,running){
        val flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        val wasSet=window.attributes.flags and flag!=0
        if(running && !wasSet)window.addFlags(flag)
        onDispose{if(running && !wasSet)window.clearFlags(flag)}
    }
    FocusClock(timer,turns,rotate,close)
}

@Composable private fun FocusClock(timer:FocusTimer,turns:Int,rotate:()->Unit,close:()->Unit){
    val feedback=rememberFeedback()
    val clock=String.format(Locale.ROOT,"%02d:%02d",timer.remaining/60,timer.remaining%60)
    val palette = MaterialTheme.colorScheme
    val clockColors = if(palette.background.luminance()<.35f) palette else if(dynamicPalette && android.os.Build.VERSION.SDK_INT>=31)
        dynamicDarkColorScheme(androidx.compose.ui.platform.LocalContext.current) else secretaryScheme(true,accentChoice)
    val accent by animateColorAsState(if(timer.phase==Phase.FOCUS)clockColors.primary else clockColors.tertiary, tone(), label="Phase accent")
    val controlInk=Color(0xFFB6B7C0)
    val remaining by focusProgress(timer)
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black).displayCutoutPadding().sideways(turns).focusTurn(turns).padding(14.dp),
        contentAlignment=Alignment.Center
    ){
        val digits=minOf(maxWidth.value/(6*0.62f),maxHeight.value*0.43f,156f).coerceAtLeast(24f)
        val fontSize=with(LocalDensity.current){digits.dp.toSp()}
        val trackWidth=(maxWidth*0.45f).coerceAtMost(220.dp)
        // Move the small, stationary elements slightly during a long session.
        val offset by animateFloatAsState(if(timer.running)((timer.remaining/60)%5).toFloat()-2f else 0f, travel(), label="Clock drift")
        Column(
            Modifier.graphicsLayer { translationX=(offset*2).dp.toPx(); translationY=(-offset).dp.toPx() }.verticalScroll(rememberScrollState()),
            horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(10.dp)
        ){
            Text(timer.phase.display(),color=accent,style=SecretaryTypography.titleMedium,
                letterSpacing=1.2.sp,fontWeight=FontWeight.SemiBold)
            Text(clock,color=Color(0xFFE5E5EA),
                style=SecretaryTypography.displayLarge.copy(fontSize=fontSize,lineHeight=fontSize*1.07f,
                    fontWeight=FontWeight.Medium,letterSpacing=0.sp),
                maxLines=1,softWrap=false)
            Box(Modifier.width(trackWidth).height(2.dp)
                .clip(CircleShape).background(Color(0xFF24242C))){
                Box(Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin=TransformOrigin(0f,.5f)
                    scaleX=(1f-remaining).coerceIn(0f,1f)
                }.background(accent))
            }
            Row(Modifier.padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
                verticalAlignment=Alignment.CenterVertically){
                MotionIconButton(rotate){Icon(Icons.Outlined.ScreenRotation,tr("Rotate display","表示を回転"),tint=controlInk)}
                MotionFilledIconButton(
                    onClick={feedback.play(if(timer.running) Cue.Stop else Cue.Start);timer.startPause()},
                    colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0xFF202235),contentColor=accent)
                ){
                    SecretaryPlayIcon(timer.running,Modifier.size(24.dp),playLabel=tr("Start","開始"))
                }
                MotionIconButton(close){Icon(Icons.Outlined.Close,tr("Close","閉じる"),tint=controlInk)}
            }
        }
    }
}
