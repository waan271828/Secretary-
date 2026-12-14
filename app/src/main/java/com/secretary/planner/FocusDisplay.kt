package com.secretary.planner

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.Locale

// Rotate only the timer canvas. This also works with system rotation locked.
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

@Composable internal fun FocusDisplay(timer:FocusTimer,close:()->Unit){
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        val view=LocalView.current
        val window=(view.parent as DialogWindowProvider).window
        DisposableEffect(window,view){
            val controller=WindowCompat.getInsetsController(window,view)
            controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose{controller.show(WindowInsetsCompat.Type.systemBars())}
        }
        DisposableEffect(window,timer.running){
            val flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            if(timer.running)window.addFlags(flag)
            onDispose{window.clearFlags(flag)}
        }
        FocusClock(timer.phase.display(),timer.remaining,timer.running,{timer.startPause()},close)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun FocusClock(phase:String,seconds:Long,running:Boolean,toggle:()->Unit,close:()->Unit){
    var turns by rememberSaveable{mutableIntStateOf(0)}
    val clock=String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60)
    val ink=Color(0xFFC8C8C8)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).displayCutoutPadding()
        .sideways(turns).padding(12.dp),contentAlignment=Alignment.Center){
        val width=maxWidth.value
        val height=maxHeight.value
        val digitSize=minOf(width/(clock.length*0.64f),height*0.46f,192f).coerceAtLeast(24f)
        val fontSize=with(LocalDensity.current){digitSize.dp.toSp()}
        // Shift the stationary labels slightly each minute on OLED panels.
        val offset=if(running)((seconds/60)%5).toInt()-2 else 0
        Column(Modifier.offset((offset*2).dp,(-offset).dp).verticalScroll(rememberScrollState()),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(phase,color=ink,style=MaterialTheme.typography.titleLarge)
            Text(clock,color=Color(0xFFE0E0E0),fontFamily=FontFamily.Monospace,fontSize=fontSize,
                lineHeight=fontSize*1.15f,letterSpacing=0.sp,maxLines=1,softWrap=false)
            FlowRow(horizontalArrangement=Arrangement.Center,verticalArrangement=Arrangement.Center){
                TextButton(toggle){Text(if(running)tr("Pause","一時停止") else tr("Start","開始"),color=ink)}
                IconButton({turns=(turns+1)%4}){
                    Icon(Icons.Outlined.ScreenRotation,tr("Rotate display","表示を回転"),tint=ink)
                }
                TextButton(close){Text(tr("Close","閉じる"),color=ink)}
            }
        }
    }
}
