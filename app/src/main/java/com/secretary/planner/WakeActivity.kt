package com.secretary.planner

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale

class WakeActivity: ComponentActivity() {
    private var ring by mutableLongStateOf(0)
    private var testing by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT>=27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = WakeBook.prefs(this)
        appLanguage = prefs.getString("language","en") ?: "en"
        accept(intent)
        if (isFinishing) return
        setContent {
            val dark = when(prefs.getString("theme","system")) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val colors = if (Build.VERSION.SDK_INT>=31 && prefs.getBoolean("dynamic",true))
                expressiveScheme(if(dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this),dark)
            else secretaryScheme(dark,prefs.getString("accent","blue") ?: "blue")
            SideEffect {
                val bars=WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars=!dark
                bars.isAppearanceLightNavigationBars=!dark
            }
            MaterialTheme(colorScheme=colors, typography=SecretaryTypography) {
                BackHandler { moveTaskToBack(true) }
                LaunchedEffect(ring) {
                    while (WakeBook.read(this@WakeActivity).ringing == ring && ring > 0) delay(500)
                    if (!isFinishing) finishAndRemoveTask()
                }
                RingScreen(failed,testing,{resolve(SNOOZE)},{resolve(AWAKE)})
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        accept(intent)
    }
    private fun accept(intent: Intent) {
        val current=WakeBook.read(this)
        ring=current.ringing
        testing=current.testAt==ring
        if (ring == 0L) finishAndRemoveTask()
        else if (intent.action==AWAKE && intent.data?.lastPathSegment?.toLongOrNull()==ring) resolve(AWAKE)
    }
    private fun resolve(action: String) {
        if (!WakeBook.finish(this,ring,action)) {
            failed=true
            return
        }
        if (action==AWAKE && !testing) {
            // Never show planner content over the lock screen. Android handles unlock.
            if (getSystemService(android.os.UserManager::class.java).isUserUnlocked)
                startActivity(WakeBook.route(this,"morning"))
        }
        finishAndRemoveTask()
    }
}

@Composable
internal fun Dawn(radius: Int = 104) {
    val colors=MaterialTheme.colorScheme
    val loop=rememberInfiniteTransition(label="Dawn")
    val breath by loop.animateFloat(0f,1f,infiniteRepeatable(tween(2600,easing=FastOutSlowInEasing),
        RepeatMode.Reverse),label="Sunrise")
    Canvas(Modifier.size(radius.dp)) {
        val r=size.minDimension*.255f
        val sun=center.copy(y=center.y+(1f-breath)*r*.18f)
        drawCircle(Brush.radialGradient(listOf(colors.primary.copy(.35f),Color.Transparent),sun,r*1.96f),r*1.96f,sun)
        drawCircle(Brush.linearGradient(listOf(colors.tertiary, colors.primary),sun-Offset(r,r),sun+Offset(r,r)),r,sun)
        drawCircle(colors.primary.copy(.2f),r*(1.38f+.18f*breath),sun,style=Stroke(1.dp.toPx()))
        for(i in 0..4){
            val y=sun.y+r*(.36f+i*.16f)
            val width=r*(1.47f-i*.135f)
            drawLine(colors.background.copy(.86f),Offset(sun.x-width,y),Offset(sun.x+width,y),
                (1+i*.42f).dp.toPx(),StrokeCap.Round)
        }
    }
}

@Composable
internal fun RingScreen(failed:Boolean,testing:Boolean,snooze:()->Unit,awake:()->Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while(true) {delay(1000);now=System.currentTimeMillis()} }
    val colors=MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        Box(Modifier.fillMaxSize().colorWash().safeDrawingPadding()) {
            Column(Modifier.fillMaxWidth().align(Alignment.Center).verticalScroll(rememberScrollState())
                .padding(horizontal=24.dp,vertical=18.dp).secretaryArrival(),horizontalAlignment=Alignment.CenterHorizontally){
                Text("Secretary",style=MaterialTheme.typography.titleMedium,color=colors.onSurfaceVariant)
                Spacer(Modifier.height(28.dp))
                Dawn(116)
                Text(if(testing)tr("Test alarm","アラームテスト")else tr("Time to wake up","起きる時間です"),style=MaterialTheme.typography.headlineSmall,
                    textAlign=TextAlign.Center)
                Text(now.clockLabel(),fontSize=70.sp,lineHeight=90.sp,fontWeight=FontWeight.Light,
                    maxLines=1,style=MaterialTheme.typography.displayLarge.copy(fontFeatureSettings="tnum"))
                Text(agendaDate(now.local().toLocalDate()),color=colors.onSurfaceVariant)
                Spacer(Modifier.height(48.dp))
                if(failed) Text(tr("Snooze unavailable. Check alarm access.","アラームの権限を確認してください。"),color=colors.error)
                Button(onClick=awake,modifier=Modifier.fillMaxWidth().heightIn(min=64.dp)) {
                    Icon(Icons.Outlined.WbSunny,null)
                    Spacer(Modifier.width(12.dp))
                    Text(if(testing)tr("Dismiss","閉じる")else tr("I'm awake","起きました"),style=MaterialTheme.typography.titleMedium)
                }
                if(!testing)Text(tr("Open your morning check-in","朝の振り返りを開く"),style=MaterialTheme.typography.bodySmall,
                    modifier=Modifier.padding(vertical=10.dp))
                FilledTonalButton(onClick=snooze,modifier=Modifier.fillMaxWidth().heightIn(min=56.dp)){
                    Icon(Icons.Outlined.Snooze,null)
                    Spacer(Modifier.width(10.dp))
                    Text(tr("Snooze 5 min","5分スヌーズ"))
                }
            }
        }
    }
}
