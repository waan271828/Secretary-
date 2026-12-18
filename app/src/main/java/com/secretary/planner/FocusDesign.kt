package com.secretary.planner
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale

@Composable internal fun TonalAction(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=ButtonDefaults.ContentPadding,content:@Composable RowScope.()->Unit){
    val c=MaterialTheme.colorScheme
    val interaction=remember{MutableInteractionSource()}
    val shape=RoundedCornerShape(50)
    FilledTonalButton(onClick=onClick,enabled=enabled,modifier=modifier.secretaryPress(interaction).tonalSurface(shape,base=if(enabled)c.secondaryContainer else c.surfaceContainerLow),shape=shape,interactionSource=interaction,
        colors=ButtonDefaults.filledTonalButtonColors(containerColor=Color.Transparent,contentColor=c.onSurface,disabledContainerColor=Color.Transparent,disabledContentColor=c.onSurface.copy(alpha=.38f)),contentPadding=contentPadding,content=content)
}
@Composable private fun TonalIcon(onClick:()->Unit,content:@Composable ()->Unit){
    val interaction=remember{MutableInteractionSource()}
    IconButton(onClick=onClick,interactionSource=interaction,modifier=Modifier.size(48.dp).secretaryPress(interaction).tonalSurface(RoundedCornerShape(50)),content=content)
}
@Composable internal fun TodayHeader(day:LocalDate,onSleep:()->Unit,onSearch:()->Unit,onAdd:()->Unit,onSettings:()->Unit){
    Row(Modifier.fillMaxWidth().padding(start=18.dp,end=8.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val heading=tr("Today","今日")
                val style=MaterialTheme.typography.headlineMedium.copy(fontWeight=FontWeight.Medium)
                val width=androidx.compose.ui.text.rememberTextMeasurer().measure(heading,style).size.width
                val scale=(constraints.maxWidth.toFloat()/width.coerceAtLeast(1)).coerceIn(.72f,1f)
                Text(heading,style=style,fontSize=style.fontSize*scale)
            }
            val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
            val shortDate = day.format(java.time.format.DateTimeFormatter.ofPattern(
                if(appLanguage in listOf("ja","zh-Hans","zh-Hant")) "M月d日" else "d MMM", Locale.forLanguageTag(appLanguage)))
            Text(if(compact) shortDate else agendaDate(day),style=MaterialTheme.typography.bodySmall,
                color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        key(appLanguage) {
            MotionIconButton(onClick=onSleep){Icon(SecretaryIcons.Alarm,sleepTitle())}
            MotionIconButton(onClick=onSearch){Icon(SecretaryIcons.Search,tr("Search tasks","タスクを検索"))}
            MotionIconButton(onClick=onSettings){Icon(SecretaryIcons.Settings,tr("Settings","設定"))}
            AddButton(tr("Add task","タスクを追加"),onClick=onAdd)
        }
    }
}
@Composable internal fun FocusSurface(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().lightPool().padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}
internal fun focusStreak(today:LocalDate,minutes:(LocalDate)->Int):Int{
    var date=if(minutes(today)>0)today else today.minusDays(1)
    var count=0
    while(count<3660&&minutes(date)>0){count++;date=date.minusDays(1)}
    return count
}
@Composable private fun FocusMetrics(timer:FocusTimer,onStats:(()->Unit)?){
    val day=LocalDate.now()
    val mins=timer.minutes(day)
    val streak=remember(day,timer.revision){focusStreak(day,timer::minutes)}
    val c=MaterialTheme.colorScheme
    HorizontalDivider(color=c.onSurface.copy(alpha=.09f))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Icon(SecretaryIcons.Timer,null,Modifier.size(24.dp),tint=c.primary)
            Column{Text(tr("Today's focus","今日の集中"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant);Text(if(mins>=60)String.format(Locale.ROOT,"%.1f h",mins/60.0)else minutesLabel(mins),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)}
        }
        Box(Modifier.width(1.dp).height(32.dp).background(c.onSurface.copy(alpha=.12f)))
        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Icon(SecretaryIcons.LocalFireDepartment,null,Modifier.size(24.dp),tint=if(streak>0)Color(0xFFFFB569)else c.onSurfaceVariant)
            Column(Modifier.weight(1f)){Text(tr("Streak","連続日数"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant);Text("$streak "+tr(if(streak==1)"day" else "days","日"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)}
            if(onStats!=null)MotionIconButton(onClick=onStats,modifier=Modifier.size(36.dp)){Icon(SecretaryIcons.ChevronRight,tr("Statistics","統計"))}
        }
    }
}
@Composable internal fun TimerDashboard(timer:FocusTimer,title:String?,chooseTask:()->Unit,onStats:()->Unit) {
    val c=MaterialTheme.colorScheme
    val feedback=rememberFeedback()
    val idle=!timer.running && timer.remaining==timer.duration
    var phaseMenu by remember { mutableStateOf(false) }
    val accent=if(timer.phase==Phase.FOCUS)c.primary else c.tertiary
    FocusSurface {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Box {
                MotionTextButton({phaseMenu=true},enabled=idle,contentPadding=PaddingValues(horizontal=6.dp)){
                    Icon(if(timer.phase==Phase.FOCUS)SecretaryIcons.CenterFocusStrong else SecretaryIcons.Coffee,
                        null,Modifier.size(18.dp),tint=accent)
                    Spacer(Modifier.width(6.dp))
                    Text(timer.phase.display(),color=c.onSurface,style=MaterialTheme.typography.titleSmall)
                    if(idle) Icon(SecretaryIcons.ExpandMore,null,Modifier.size(18.dp))
                }
                DropdownMenu(phaseMenu,{phaseMenu=false}){
                    Phase.entries.forEach{phase->
                        val minutes=when(phase){Phase.FOCUS->timer.focus;Phase.SHORT->timer.short;Phase.LONG->timer.long}
                        DropdownMenuItem(text={Text(phase.display()+"  ·  "+minutesLabel(minutes))},
                            leadingIcon={if(timer.phase==phase)Icon(SecretaryIcons.Check,null)},
                            onClick={if(idle)timer.select(phase);phaseMenu=false})
                    }
                }
            }
            Text(tr("Sessions: ","セッション：")+timer.count,Modifier.weight(1f),
                style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant,
                textAlign=androidx.compose.ui.text.style.TextAlign.End,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            ClockLabel(focusDigits(timer.remaining,false),84,SolidColor(c.onSurface))
            FocusHorizon(timer,false,timer.running,accent,c.tertiary,Modifier.fillMaxWidth(.90f).height(38.dp))
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),
            verticalAlignment=Alignment.CenterVertically){
            TonalIcon({feedback.play(Cue.Undo);timer.reset()}){Icon(SecretaryIcons.Replay,tr("Reset","リセット"))}
            FocusPlay(timer.running,!idle,{timer.startPause()},Modifier.weight(1f))
            TonalIcon({feedback.play(Cue.Select);timer.skip()}){Icon(SecretaryIcons.SkipNext,tr("Skip phase","フェーズをスキップ"))}
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(enabled=idle,onClick=chooseTask)
            .heightIn(min=48.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Icon(SecretaryIcons.ListAlt,null,Modifier.size(19.dp),tint=accent)
            Text(title?.takeIf{it.isNotBlank()} ?: tr("Choose task (optional)","タスクを選択（任意）"),
                Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
            if(idle)Icon(SecretaryIcons.ChevronRight,null,Modifier.size(18.dp),tint=c.onSurfaceVariant)
        }
        if(!idle) MotionTextButton({timer.finishEarly()},modifier=Modifier.align(Alignment.CenterHorizontally)){
            Text(tr("Finish & log","終了して記録"))
        }
        FocusMetrics(timer,onStats)
    }
}

@Composable internal fun OpenFocusDashboard(session:OpenFocus,timer:FocusTimer,task:Task?,day:LocalDate,
    activeTitle:String?,onStats:()->Unit,chooseLabel:String,hasChoices:Boolean,choose:()->Unit) {
    val c=MaterialTheme.colorScheme
    val feedback=rememberFeedback()
    FocusSurface {
        Text(activeTitle?:task?.displayTitle()?:tr("Open focus","自由集中"),
            Modifier.fillMaxWidth(),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis,
            textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            ClockLabel(focusDigits(session.elapsed,true),68,SolidColor(c.onSurface))
            FocusHorizon(timer,true,session.running,c.primary,c.tertiary,Modifier.fillMaxWidth(.90f).height(38.dp))
        }
        if(session.active || task!=null) {
            FocusPlay(session.running,session.active,
                {if(session.active)session.toggle()else task?.let{session.start(it.id,day)}},
                Modifier.fillMaxWidth(),enabled=session.active||(!timer.running&&timer.remaining==timer.duration))
        }
        if(session.active)TonalAction({session.finish(timer);feedback.play(Cue.Confirm)},Modifier.fillMaxWidth()){
            Text(tr("Finish & record focus time","終了して集中時間を記録"))
        } else if(task!=null) MotionTextButton(choose,Modifier.align(Alignment.CenterHorizontally)){
            Text(chooseLabel)
        } else if(hasChoices) MotionButton(choose,Modifier.fillMaxWidth().heightIn(min=54.dp)){
            Text(chooseLabel)
        }
        FocusMetrics(timer,onStats)
    }
}
