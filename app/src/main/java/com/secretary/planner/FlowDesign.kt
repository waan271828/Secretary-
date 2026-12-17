package com.secretary.planner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import java.time.LocalDate
import java.time.LocalTime

internal data class FlowDestination(val tab:Int,val title:String,val icon:ImageVector)
internal fun flowDestinations()=listOf(
    FlowDestination(0,tr("Today","今日"),Icons.Outlined.Home),
    FlowDestination(1,tr("Calendar","予定"),Icons.Outlined.DateRange),
    FlowDestination(4,tr("Focus","集中"),Icons.Outlined.Timer),
    FlowDestination(5,"AI",Icons.Outlined.AutoAwesome),
    FlowDestination(8,tr("More","その他"),Icons.Outlined.MoreHoriz)
)
internal fun flowSelected(tab:Int)=if(tab in setOf(0,1,4,5))tab else 8

@Composable internal fun FlowSectionTitle(title:String,count:Int?=null,expanded:Boolean?=null,onToggle:(()->Unit)?=null){
    val action = if(onToggle!=null) Modifier.heightIn(min=48.dp).clickable(onClick=onToggle) else Modifier
    Row(Modifier.fillMaxWidth().then(action),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
        if(count!=null)Text(count.toString(),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(onToggle!=null)Box(Modifier.size(48.dp),contentAlignment=Alignment.Center){
            val angle by animateFloatAsState(if(expanded==true)180f else 0f,secretarySpring(),label="section arrow")
            Icon(Icons.Default.ExpandMore,if(expanded==true)tr("Collapse","折りたたむ")else tr("Expand","展開"),modifier=Modifier.graphicsLayer{rotationZ=angle})
        }
    }
}
@Composable internal fun FlowMore(goalCount:Int,listCount:Int,onGo:(Int)->Unit,onSettings:()->Unit,onCheckIn:()->Unit,onDevice:()->Unit){
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(16.dp)){
        Text(tr("Workspace","ワークスペース"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold)
        Row(Modifier.height(IntrinsicSize.Max),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            WorkspaceTile(Icons.Outlined.Flag,tr("Goals & projects","目標・プロジェクト"),goalCount.toString()+" "+tr("items","件"),{onGo(2)},Modifier.weight(1f).fillMaxHeight())
            WorkspaceTile(Icons.Outlined.BarChart,tr("Statistics","統計"),tr("Your activity","活動記録"),{onGo(3)},Modifier.weight(1f).fillMaxHeight())
        }
        Text(tr("Organize","整理"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        MenuGroup{
            CompactMenuRow(Icons.Outlined.Search,tr("Task library","タスク一覧"),tr("Search all tasks","タスクを検索"),{onGo(6)})
            MenuDivider()
            CompactMenuRow(Icons.Outlined.List,tr("Reference lists","参考リスト"),listCount.toString()+" "+tr("lists","件"),{onGo(7)})
            MenuDivider()
            CompactMenuRow(Icons.Outlined.Bolt,tr("Daily routine","毎日のルーティン"),tr("Check-in and daily planning","振り返りと一日の計画"),onCheckIn)
        }
        Text(tr("Preferences","設定"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        MenuGroup{
            CompactMenuRow(Icons.Outlined.Settings,tr("Settings","設定"),tr("Personalize Secretary","Secretaryをカスタマイズ"),onSettings)
            MenuDivider()
            CompactMenuRow(Icons.Outlined.Widgets,tr("Notifications & widgets","通知・ウィジェット"),tr("Alarms and home screen","アラーム・ホーム画面"),onDevice)
        }
    }
}
internal data class SecretaryPalette(val id:String,val light:Color,val dark:Color,val lightContainer:Color,val darkContainer:Color)
internal val secretaryPalettes=listOf(
    SecretaryPalette("blue",Color(0xFF004DEB),Color(0xFF00BFFF),Color(0xFFE6F0FF),Color(0xFF101A2A)),
    SecretaryPalette("violet",Color(0xFF7831D5),Color(0xFFBE91FF),Color(0xFFF3EAFF),Color(0xFF20162D)),
    SecretaryPalette("teal",Color(0xFF007E78),Color(0xFF38E4CA),Color(0xFFE4F9F5),Color(0xFF102522)),
    SecretaryPalette("rose",Color(0xFFC43B35),Color(0xFFFFA34D),Color(0xFFFFEFE8),Color(0xFF2A1A18)),
    SecretaryPalette("graphite",Color(0xFF454545),Color(0xFFE0E0E0),Color(0xFFF0F0F0),Color(0xFF202020))
)
internal fun paletteName(id:String)=when(id){"blue"->"Ocean";"rose"->"Sunset";"violet"->"Aurora";"teal"->"Lagoon";else->"Silver"}
internal fun secretaryScheme(dark:Boolean,id:String):ColorScheme{
    val p=secretaryPalettes.find{it.id==id}?:secretaryPalettes.first()
    val base=if(dark) darkColorScheme(primary=p.dark,onPrimary=Color.Black,primaryContainer=p.darkContainer,onPrimaryContainer=p.lightContainer,
        secondary=p.dark,onSecondary=Color.Black,secondaryContainer=p.darkContainer,onSecondaryContainer=Color.White,
        tertiary=p.dark,background=Color.Black,surface=Color.Black,surfaceContainerLowest=Color.Black,surfaceContainerLow=p.darkContainer,surfaceContainer=p.darkContainer,surfaceContainerHigh=Color(0xFF252525),surfaceContainerHighest=Color(0xFF333333),onSurface=Color.White,onBackground=Color.White,onSurfaceVariant=Color(0xFFCCCCCC),surfaceVariant=Color(0xFF383838))
    else lightColorScheme(primary=p.light,onPrimary=Color.White,primaryContainer=p.lightContainer,onPrimaryContainer=Color.Black,
        secondary=p.light,onSecondary=Color.White,secondaryContainer=p.lightContainer,onSecondaryContainer=Color.Black,
        tertiary=p.light,background=Color.White,surface=Color.White,surfaceContainerLowest=Color.White,surfaceContainerLow=p.lightContainer,surfaceContainer=p.lightContainer,surfaceContainerHigh=Color(0xFFEDEDED),surfaceContainerHighest=Color(0xFFE4E4E4),onSurface=Color.Black,onBackground=Color.Black,onSurfaceVariant=Color(0xFF444444),surfaceVariant=Color(0xFFD9D9D9))
    return base
}

internal fun secretaryGlassScheme(base:ColorScheme,dark:Boolean):ColorScheme{
    val ocean=!dynamicPalette&&accentChoice=="blue"
    return if(dark){
        val back=if(ocean)Color(0xFF101522)else androidx.compose.ui.graphics.lerp(base.background,base.primary,.045f)
        val low=if(ocean)Color(0xFF1C2437)else androidx.compose.ui.graphics.lerp(back,base.onSurface,.075f)
        val high=if(ocean)Color(0xFF222D43)else androidx.compose.ui.graphics.lerp(back,base.onSurface,.12f)
        base.copy(background=back,surface=back,surfaceContainerLowest=back,surfaceContainerLow=low,surfaceContainer=low,surfaceContainerHigh=high,surfaceContainerHighest=high,primary=if(ocean)Color(0xFF8DBBFF)else base.primary,tertiary=if(ocean)Color(0xFF9685FF)else base.tertiary,outlineVariant=androidx.compose.ui.graphics.lerp(high,base.onSurface,.14f))
    }else{
        val back=androidx.compose.ui.graphics.lerp(base.background,base.primary,.025f)
        base.copy(background=back,surface=back,surfaceContainerLowest=back,surfaceContainerLow=androidx.compose.ui.graphics.lerp(base.surfaceContainerLow,Color.White,.30f),surfaceContainerHigh=androidx.compose.ui.graphics.lerp(base.surfaceContainerHigh,base.primary,.035f))
    }
}

@OptIn(ExperimentalTextApi::class)
private val SecretaryFont=FontFamily(
    listOf(FontWeight.Light,FontWeight.Normal,FontWeight.Medium,FontWeight.SemiBold,FontWeight.Bold,FontWeight.ExtraBold).map{weight->
        Font(R.font.manrope_variable,weight=weight,variationSettings=FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)
internal val SecretaryTypography = Typography().let { base ->
    base.copy(
        displayLarge=base.displayLarge.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        displayMedium=base.displayMedium.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        displaySmall=base.displaySmall.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.Medium,fontFeatureSettings="tnum"),
        headlineLarge=base.headlineLarge.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.SemiBold),
        headlineMedium=base.headlineMedium.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.SemiBold),
        headlineSmall=base.headlineSmall.copy(fontFamily=SecretaryFont,letterSpacing=(-0.4).sp,fontWeight=FontWeight.SemiBold),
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
 val viewport=(LocalConfiguration.current.screenHeightDp.dp-32.dp).coerceAtLeast(120.dp)
 Dialog(onDismissRequest=onDismissRequest,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=true)){
  Surface(Modifier.fillMaxSize().secretaryArrival(),color=MaterialTheme.colorScheme.background){
   Column(Modifier.fillMaxWidth().heightIn(max=viewport).fillMaxHeight().safeDrawingPadding().imePadding().padding(horizontal=16.dp)){
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
     IconButton(onClick=onDismissRequest){Icon(Icons.Outlined.ArrowBack,tr("Back","戻る"))}
     Box(Modifier.weight(1f)){ProvideTextStyle(MaterialTheme.typography.titleLarge){title()}}
     confirmButton()
    }
    Box(Modifier.weight(1f).fillMaxWidth().then(if(scrollContent)Modifier.verticalScroll(rememberScrollState()).padding(bottom=20.dp) else Modifier)){text()}
   }
  }
 }
}
