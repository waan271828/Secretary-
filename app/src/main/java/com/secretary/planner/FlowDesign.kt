package com.secretary.planner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime

internal data class FlowDestination(val tab:Int,val title:String,val icon:ImageVector)
internal fun flowDestinations()=listOf(
    FlowDestination(0,tr("Today","今日"),Icons.Default.Today),
    FlowDestination(1,tr("Calendar","予定"),Icons.Default.DateRange),
    FlowDestination(4,tr("Focus","集中"),Icons.Default.Timer),
    FlowDestination(5,"AI",Icons.Default.AutoAwesome),
    FlowDestination(8,tr("More","その他"),Icons.Default.GridView)
)
internal fun flowSelected(tab:Int)=if(tab in setOf(0,1,4,5))tab else 8

@Composable internal fun FlowOverview(day:LocalDate,tasks:List<Task>,onPlan:()->Unit,onCheckIn:()->Unit,check:Checkin?){
    val colors=MaterialTheme.colorScheme
    val done=tasks.count{it.isDone(day)}
    val fraction=if(tasks.isEmpty())0f else done.toFloat()/tasks.size
    val progress by animateFloatAsState(fraction,spring(stiffness=Spring.StiffnessLow),label="today progress")
    val work=tasks.filter{!it.isDone(day)&&it.area!=Area.REST}.sumOf{it.minutes}
    val rest=tasks.filter{!it.isDone(day)&&it.area==Area.REST}.sumOf{it.minutes}
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(26.dp),color=colors.surfaceContainerLow){
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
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
                    Icon(Icons.Default.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(tr("Plan day","計画を作成"),maxLines=1)
                }
                FilledTonalButton(onClick=onCheckIn,modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=10.dp,vertical=10.dp)){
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
                    Button(onClick=onFocus,modifier=Modifier.weight(1f)){Icon(if(focusRunning)Icons.Default.Timer else Icons.Default.PlayArrow,null,Modifier.size(19.dp));Spacer(Modifier.width(6.dp));Text(if(focusRunning)tr("Open timer","タイマー")else tr("Focus","集中"))}
                    OutlinedButton(onClick=onOpen){Text(tr("Details","詳細"))}
                }
            }
        }
    }
}
@Composable internal fun FlowSectionTitle(title:String,count:Int?=null,expanded:Boolean?=null,onToggle:(()->Unit)?=null){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
        if(count!=null)Text(count.toString(),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(onToggle!=null)IconButton(onClick=onToggle){
            Icon(if(expanded==true)Icons.Default.ExpandLess else Icons.Default.ExpandMore,if(expanded==true)tr("Collapse","折りたたむ")else tr("Expand","展開"))
        }
    }
}
@Composable internal fun FlowMore(goalCount:Int,listCount:Int,onGo:(Int)->Unit,onSettings:()->Unit,onCheckIn:()->Unit,onDevice:()->Unit){
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)){
        Text(tr("Your workspace","ワークスペース"),style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.SemiBold)
        FlowSectionTitle(tr("Planning","計画"))
        FlowLink(Icons.Default.Flag,tr("Goals","目標"),tr("Track long-term progress","長期目標の進捗"),{onGo(2)},goalCount.toString())
        FlowLink(Icons.Default.BarChart,tr("Statistics","統計"),tr("Activity, rest and focus time","活動・休憩・集中時間"),{onGo(3)})
        FlowLink(Icons.Default.Search,tr("Task library","タスク一覧"),tr("Find any task","すべてのタスクを検索"),{onGo(6)})
        FlowLink(Icons.Default.Bolt,tr("Daily check-in","今日の振り返り"),tr("Energy, sleep and motivation","活力・睡眠・意欲"),onCheckIn)
        FlowSectionTitle(tr("Collections","コレクション"))
        FlowLink(Icons.Default.List,tr("Reference lists","参考リスト"),tr("Books, media, ideas and more","本・メディア・アイデアなど"),{onGo(7)},listCount.toString())
        FlowSectionTitle(tr("Preferences","設定"))
        FlowLink(Icons.Default.Settings,tr("Settings","設定"),tr("Appearance, language and connections","外観・言語・接続"),onSettings)
        FlowLink(Icons.Default.Widgets,tr("Reminders & widgets","通知・ウィジェット"),tr("Home screen and notifications","ホーム画面と通知"),onDevice)
    }
}
@Composable private fun FlowLink(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit,count:String?=null){
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.surfaceContainerLow,shape=RoundedCornerShape(20.dp)){
        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(14.dp)){
                Box(Modifier.size(44.dp),contentAlignment=Alignment.Center){Icon(icon,null,tint=MaterialTheme.colorScheme.onSecondaryContainer)}
            }
            Column(Modifier.weight(1f)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(count!=null)Text(count,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal data class SecretaryPalette(val id:String,val light:Color,val dark:Color,val lightContainer:Color,val darkContainer:Color)
internal val secretaryPalettes=listOf(
    SecretaryPalette("blue",Color(0xFF315DAB),Color(0xFFAFC6FF),Color(0xFFDCE7FF),Color(0xFF244583)),
    SecretaryPalette("violet",Color(0xFF6956A4),Color(0xFFCFC0FF),Color(0xFFE9DEFF),Color(0xFF4E3D82)),
    SecretaryPalette("teal",Color(0xFF12695F),Color(0xFF86D6C6),Color(0xFFA8F2E2),Color(0xFF075047)),
    SecretaryPalette("rose",Color(0xFF9A4265),Color(0xFFFFB1CB),Color(0xFFFFD9E6),Color(0xFF76304C)),
    SecretaryPalette("graphite",Color(0xFF46576A),Color(0xFFB7C8DA),Color(0xFFD9E5F5),Color(0xFF324354))
)
internal fun secretaryScheme(dark:Boolean,id:String):ColorScheme{
    val p=secretaryPalettes.find{it.id==id}?:secretaryPalettes.first()
    return if(dark)darkColorScheme(primary=p.dark,onPrimary=Color(0xFF102033),primaryContainer=p.darkContainer,onPrimaryContainer=p.lightContainer,
        background=Color(0xFF111216),surface=Color(0xFF15171B),surfaceContainerLowest=Color(0xFF0C0D10),surfaceContainerLow=Color(0xFF1B1D22),surfaceContainer=Color(0xFF22242A),surfaceContainerHigh=Color(0xFF292C33),surfaceContainerHighest=Color(0xFF34373F),onSurface=Color(0xFFE8E9EF),onBackground=Color(0xFFE8E9EF))
    else lightColorScheme(primary=p.light,onPrimary=Color.White,primaryContainer=p.lightContainer,onPrimaryContainer=p.darkContainer,
        background=Color(0xFFF8F9FC),surface=Color(0xFFFAFBFE),surfaceContainerLowest=Color.White,surfaceContainerLow=Color(0xFFF0F2F7),surfaceContainer=Color(0xFFECEEF4),surfaceContainerHigh=Color(0xFFE6E9EF),surfaceContainerHighest=Color(0xFFDEE2EA),onSurface=Color(0xFF191C23),onBackground=Color(0xFF191C23))
}
