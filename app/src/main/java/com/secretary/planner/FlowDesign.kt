package com.secretary.planner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.*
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

@Composable internal fun FlowOverview(day:LocalDate,tasks:List<Task>,onPlan:()->Unit,onCheckIn:()->Unit,check:Checkin?,weekly:Boolean=false){
    val colors=MaterialTheme.colorScheme
    val done=tasks.count{it.isDone(day)}
    val fraction=if(tasks.isEmpty())0f else done.toFloat()/tasks.size
    val progress by animateFloatAsState(fraction,secretarySpring(),label="today progress")
    val work=tasks.filter{!it.reminder&&!it.isDone(day)&&it.area!=Area.REST}.sumOf{it.minutes}
    val rest=tasks.filter{!it.reminder&&!it.isDone(day)&&it.area==Area.REST}.sumOf{it.minutes}
    Surface(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(26.dp)),shape=RoundedCornerShape(26.dp),color=Color.Transparent){
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(tr("Daily progress","今日の進捗"),style=MaterialTheme.typography.labelLarge,color=colors.onSurfaceVariant)
                    Row(verticalAlignment=Alignment.Bottom){
                        Text(done.toString(),style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.SemiBold,color=colors.primary)
                        Text(" / "+tasks.size,style=MaterialTheme.typography.headlineSmall,color=colors.onSurfaceVariant,modifier=Modifier.padding(bottom=3.dp))
                    }
                    Text(tr("Tasks completed","完了したタスク"),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
                Box(Modifier.size(70.dp),contentAlignment=Alignment.Center){
                    CircularProgressIndicator(progress={progress},modifier=Modifier.fillMaxSize(),strokeWidth=7.dp,trackColor=colors.surfaceVariant)
                    Text((fraction*100).toInt().toString()+"%",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                }
            }
            HorizontalDivider(color=colors.outlineVariant.copy(alpha=.65f))
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                FlowMiniMetric(tr("Work left","残りの作業"),minutesLabel(work),Icons.Default.Schedule,Modifier.weight(1f))
                FlowMiniMetric(tr("Rest left","残りの休憩"),minutesLabel(rest),Icons.Default.SelfImprovement,Modifier.weight(1f))
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button(onClick=onPlan,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=10.dp,vertical=10.dp)){
                    Icon(Icons.Outlined.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(if(weekly)tr("Plan week","週間計画")else tr("Plan day","計画を作成"),maxLines=1)
                }
                GlassTonalButton(onClick=onCheckIn,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=10.dp,vertical=10.dp)){
                    Icon(Icons.Default.Bolt,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(check?.let{tr("Energy ","活力 ")+it.energy+"/10"}?:tr("Check-in","振り返り"),maxLines=1)
                }
            }
        }
    }
}
@Composable private fun FlowMiniMetric(label:String,value:String,icon:ImageVector,modifier:Modifier){
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
        Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(21.dp))
        Column{
            Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
            Text(value,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=1)
        }
    }
}

@Composable internal fun FlowNext(task:Task?,day:LocalDate,focusRunning:Boolean,onOpen:()->Unit,onFocus:()->Unit){
    val colors=MaterialTheme.colorScheme
    val now=LocalTime.now()
    val label=if(task==null)tr("All caught up","すべて完了")else if(task.time!=null&&day==LocalDate.now()&&task.time<=now)tr("Up next · scheduled earlier","次のタスク・予定時刻を経過")else tr("Up next","次のタスク")
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=colors.primaryContainer,contentColor=colors.onPrimaryContainer){
        Column(Modifier.padding(17.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Default.Bolt,null,Modifier.size(19.dp));Spacer(Modifier.width(6.dp))
                Text(label,style=MaterialTheme.typography.labelLarge)
            }
            if(task==null)Text(tr("Your scheduled tasks are complete. Take a break or review your goals.","予定タスクは完了しました。休憩するか目標を確認しましょう。"),style=MaterialTheme.typography.bodyMedium)
            else{
                Text(task.displayTitle(),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold,maxLines=3,overflow=TextOverflow.Ellipsis)
                Text(listOfNotNull(task.time?.toString(),if(task.minutes>0)minutesLabel(task.minutes)else null,task.area.display()).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button(onClick=onFocus,modifier=Modifier.weight(1f)){Icon(if(focusRunning)Icons.Outlined.Timer else Icons.Default.PlayArrow,null,Modifier.size(19.dp));Spacer(Modifier.width(6.dp));Text(if(focusRunning)tr("Open timer","タイマー")else tr("Focus","集中"))}
                    OutlinedButton(onClick=onOpen){Text(tr("Details","詳細"))}
                }
            }
        }
    }
}
@Composable internal fun FlowSectionTitle(title:String,count:Int?=null,expanded:Boolean?=null,onToggle:(()->Unit)?=null){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
        if(count!=null)Text(count.toString(),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(onToggle!=null)IconButton(onClick=onToggle){
            val angle by animateFloatAsState(if(expanded==true)180f else 0f,secretarySpring(),label="section arrow")
            Icon(Icons.Default.ExpandMore,if(expanded==true)tr("Collapse","折りたたむ")else tr("Expand","展開"),modifier=Modifier.graphicsLayer{rotationZ=angle})
        }
    }
}
@Composable internal fun FlowMore(goalCount:Int,listCount:Int,onGo:(Int)->Unit,onSettings:()->Unit,onCheckIn:()->Unit,onDevice:()->Unit){
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text(tr("Your workspace","ワークスペース"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Medium)
        FlowSectionTitle(tr("Planning","計画"))
        FlowLink(Icons.Outlined.Flag,tr("Goals","目標"),tr("Track long-term progress","長期目標の進捗"),{onGo(2)},goalCount.toString())
        FlowLink(Icons.Outlined.BarChart,tr("Statistics","統計"),tr("Activity, rest and focus time","活動・休憩・集中時間"),{onGo(3)})
        FlowLink(Icons.Outlined.Search,tr("Task library","タスク一覧"),tr("Find any task","すべてのタスクを検索"),{onGo(6)})
        FlowLink(Icons.Outlined.Bolt,tr("Daily check-in","今日の振り返り"),tr("Energy, sleep and motivation","活力・睡眠・意欲"),onCheckIn)
        FlowSectionTitle(tr("Collections","コレクション"))
        FlowLink(Icons.Outlined.List,tr("Reference lists","参考リスト"),tr("Books, media, ideas and more","本・メディア・アイデアなど"),{onGo(7)},listCount.toString())
        FlowSectionTitle(tr("Preferences","設定"))
        FlowLink(Icons.Outlined.Settings,tr("Settings","設定"),tr("Appearance, language and connections","外観・言語・接続"),onSettings)
        FlowLink(Icons.Outlined.Widgets,tr("Reminders & widgets","通知・ウィジェット"),tr("Home screen and notifications","ホーム画面と通知"),onDevice)
    }
}
@Composable private fun FlowLink(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit,count:String?=null){
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(20.dp)),color=Color.Transparent,shape=RoundedCornerShape(20.dp)){
        Row(Modifier.padding(horizontal=18.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(icon,null,Modifier.size(22.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(count!=null)Text(count,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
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
  Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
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
