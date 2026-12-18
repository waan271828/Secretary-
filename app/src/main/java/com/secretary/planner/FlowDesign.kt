package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import java.time.LocalDate
import java.time.LocalTime

internal data class FlowDestination(val tab:Int,val title:String,val icon:ImageVector)
internal fun flowDestinations()=listOf(
    FlowDestination(0,tr("Today","今日"),SecretaryIcons.Home),
    FlowDestination(1,tr("Calendar","予定"),SecretaryIcons.DateRange),
    FlowDestination(4,tr("Focus","集中"),SecretaryIcons.Timer),
    FlowDestination(5,"AI",SecretaryIcons.AutoAwesome),
    FlowDestination(8,tr("More","その他"),SecretaryIcons.MoreHoriz)
)
internal fun flowSelected(tab:Int)=if(tab in setOf(0,1,4,5))tab else 8

@Composable internal fun FlowSectionTitle(title:String,count:Int?=null,expanded:Boolean?=null,onToggle:(()->Unit)?=null){
    val action = if(onToggle!=null) Modifier.heightIn(min=48.dp).clickable(onClick=onToggle) else Modifier
    Row(Modifier.fillMaxWidth().then(action),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
        if(count!=null)Text(count.toString(),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(onToggle!=null)Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
            Icon(SecretaryIcons.ExpandMore,if(expanded==true)tr("Collapse","折りたたむ")else tr("Expand","展開"),modifier=Modifier.disclosure(expanded==true))
        }
    }
}
@Composable
private fun WorkspaceGroup(title:String, content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(title,Modifier.padding(start=14.dp),style=MaterialTheme.typography.labelLarge,
            color=MaterialTheme.colorScheme.onSurfaceVariant)
        MenuGroup(content)
    }
}

@Composable
internal fun FlowMore(
    onGo:(Int)->Unit, onTool:(String)->Unit, onSettings:()->Unit,
    onCheckIn:()->Unit, onDevice:()->Unit, onSleep:()->Unit,
    connected:Boolean, busy:Boolean, allowSync:Boolean, status:String,
    connection:()->Unit, sync:()->Unit
) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(start=4.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(tr("Workspace","ワークスペース"), Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
            MotionIconButton(onClick=onSettings){ Icon(SecretaryIcons.Settings,tr("Settings","設定")) }
        }
        WorkspaceGroup(tr("Tasks & lists","タスクとリスト")) {
            CompactMenuRow(SecretaryIcons.Search,tr("Task library","タスク一覧"),"",{onGo(6)})
            MenuDivider()
            CompactMenuRow(SecretaryIcons.Flag,tr("Goals & projects","目標・プロジェクト"),"",{onGo(2)})
            MenuDivider()
            CompactMenuRow(SecretaryIcons.Folder,tr("Reference lists","参考リスト"),"",{onGo(7)})
            MenuDivider()
            CompactMenuRow(SecretaryIcons.ListAlt,tr("Edit multiple tasks","タスクを一括編集"),"",{onTool("organize")})
            MenuDivider()
            CompactMenuRow(SecretaryIcons.Delete,tr("Trash","ゴミ箱"),"",{onTool("trash")})
        }
        WorkspaceGroup(tr("Daily rhythm","毎日のリズム")) {
            CompactMenuRow(SecretaryIcons.Alarm,sleepTitle(),"",onSleep)
            MenuDivider()
            CompactMenuRow(SecretaryIcons.WbSunny,tr("Daily routine","毎日のルーティン"),tr("Check-in and daily planning","振り返りと一日の計画"),onCheckIn)
            MenuDivider()
            CompactMenuRow(SecretaryIcons.Repeat,tr("Habits & routines","習慣とルーティン"),"",{onTool("habits")})
        }
        WorkspaceGroup(tr("Progress","進捗")) {
            CompactMenuRow(SecretaryIcons.History,tr("Daily review","一日の振り返り"),"",{onTool("review")})
            MenuDivider()
            CompactMenuRow(SecretaryIcons.BarChart,tr("Statistics","統計"),"",{onGo(3)})
        }
        WorkspaceGroup(tr("Preferences","設定")) {
            CompactMenuRow(SecretaryIcons.Settings,tr("Settings","設定"),"",onSettings)
            MenuDivider()
            CompactMenuRow(SecretaryIcons.NotificationsNone,tr("Notifications & widgets","通知・ウィジェット"),"",onDevice)
            MenuDivider()
            CompactMenuRow(SecretaryIcons.Link,tr("Google Sheets connection","Google Sheets接続"),status,connection)
            if(connected) {
                MenuDivider()
                CompactMenuRow(SecretaryIcons.Sync,tr("Sync tasks","タスクを同期"),"",sync,enabled=allowSync && !busy)
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
@OptIn(ExperimentalTextApi::class)
private val SecretaryFont=FontFamily(
    // MiSans has its own variable weight scale. Keep UI hierarchy soft.
    listOf(FontWeight.Light to 250, FontWeight.Normal to 330, FontWeight.Medium to 380,
        FontWeight.SemiBold to 450, FontWeight.Bold to 520, FontWeight.ExtraBold to 630
    ).map { (weight, axis) ->
        Font(R.font.misans_variable,weight=weight,variationSettings=FontVariation.Settings(FontVariation.weight(axis)))
    }
)
internal val SecretaryTypography = Typography().let { base ->
    base.copy(
        displayLarge=base.displayLarge.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        displayMedium=base.displayMedium.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        displaySmall=base.displaySmall.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        headlineLarge=base.headlineLarge.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium),
        headlineMedium=base.headlineMedium.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium),
        headlineSmall=base.headlineSmall.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium),
        titleLarge=base.titleLarge.copy(fontFamily=SecretaryFont,letterSpacing=0.sp,fontWeight=FontWeight.SemiBold),
        titleMedium=base.titleMedium.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        titleSmall=base.titleSmall.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        bodyLarge=base.bodyLarge.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        bodyMedium=base.bodyMedium.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        bodySmall=base.bodySmall.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        labelLarge=base.labelLarge.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        labelMedium=base.labelMedium.copy(fontFamily=SecretaryFont,letterSpacing=0.sp),
        labelSmall=base.labelSmall.copy(fontFamily=SecretaryFont,letterSpacing=0.sp)
    )
}

/** Shared full-screen editor. Header actions never depend on scrolling or a bottom bar.
 * A conservative height cap protects dialogs whose Android window reports oversized bounds.
 * Secondary dismissal is equivalent to the back arrow at every current call site.
 */
@Suppress("UNUSED_PARAMETER")
@Composable internal fun SecretaryPanel(onDismissRequest:()->Unit,title:@Composable ()->Unit,text:@Composable ()->Unit,confirmButton:@Composable ()->Unit,dismissButton:(@Composable ()->Unit)?=null,scrollContent:Boolean=true,actionsAtTop:Boolean=true){
 val viewport=LocalConfiguration.current.screenHeightDp.dp.coerceAtLeast(120.dp)
 Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
  // A dialog owns its own system bars. Paint to its edges, then inset only
  // the controls. Otherwise the dimmed activity shows through at the top.
  val view=LocalView.current
  val panel=(view.parent as? DialogWindowProvider)?.window
  val light=MaterialTheme.colorScheme.background.luminance()>.5f
  val background=MaterialTheme.colorScheme.background
  DisposableEffect(panel,light,background){
   val decor=panel?.decorView
   val updateIcons=Runnable {
    if(panel!=null && decor!=null){
     val bars=WindowCompat.getInsetsController(panel,decor)
     bars.isAppearanceLightStatusBars=light
     bars.isAppearanceLightNavigationBars=light
    }
   }
   val focus=android.view.ViewTreeObserver.OnWindowFocusChangeListener { active ->
    if(active) decor?.post(updateIcons)
   }
   if(panel!=null && decor!=null){
    panel.setDimAmount(0f)
    panel.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background.toArgb()))
    panel.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,android.view.ViewGroup.LayoutParams.MATCH_PARENT)
    @Suppress("DEPRECATION")
    panel.statusBarColor=android.graphics.Color.TRANSPARENT
    @Suppress("DEPRECATION")
    panel.navigationBarColor=android.graphics.Color.TRANSPARENT
    if(android.os.Build.VERSION.SDK_INT>=29) {
     panel.isStatusBarContrastEnforced=false
     panel.isNavigationBarContrastEnforced=false
    }
    // The Android dialog theme applies its icon flags on attach, after the
    // first composition. Reapply on focus and on day/night mode changes.
    decor.viewTreeObserver.addOnWindowFocusChangeListener(focus)
    updateIcons.run()
    decor.post(updateIcons)
   }
   onDispose {
    decor?.removeCallbacks(updateIcons)
    decor?.viewTreeObserver?.takeIf{it.isAlive}?.removeOnWindowFocusChangeListener(focus)
   }
  }
  Surface(Modifier.fillMaxSize().colorWash().secretaryArrival(),color=Color.Transparent){
   Column(Modifier.fillMaxWidth().safeDrawingPadding().heightIn(max=viewport).fillMaxHeight().padding(horizontal=16.dp)){
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
     MotionIconButton(onClick=onDismissRequest){Icon(SecretaryIcons.ArrowBack,tr("Back","戻る"))}
     Box(Modifier.weight(1f)){ProvideTextStyle(MaterialTheme.typography.titleLarge){title()}}
     confirmButton()
    }
    Box(Modifier.weight(1f).fillMaxWidth().then(if(scrollContent)Modifier.verticalScroll(rememberScrollState()).padding(bottom=20.dp) else Modifier)){text()}
   }
  }
 }
}
