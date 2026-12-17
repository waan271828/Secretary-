package com.secretary.planner
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale

/** Layered tonal glass, without expensive backdrop blur. */
@Composable internal fun Modifier.secretaryGlass(shape:Shape=RoundedCornerShape(22.dp),highlighted:Boolean=false,subtle:Boolean=false,base:Color=MaterialTheme.colorScheme.surfaceContainerLow):Modifier{
    val c=MaterialTheme.colorScheme
    val dark=c.background.luminance()<.35f
    val fill=(if(highlighted)c.primary.copy(alpha=if(dark).24f else .16f)else Color.Transparent).compositeOver(base)
    val top=lerp(fill,Color.White,if(dark){if(subtle).025f else .075f}else .42f)
    val bottom=lerp(fill,c.background,if(subtle).10f else .23f)
    val edge=Brush.linearGradient(listOf(c.onSurface.copy(alpha=if(dark).17f else .12f),c.primary.copy(alpha=if(highlighted).65f else .15f),c.onSurface.copy(alpha=.035f)))
    return this.clip(shape).background(Brush.verticalGradient(listOf(top,fill,bottom)),shape).border(if(highlighted)1.2.dp else .8.dp,edge,shape)
}
@Composable internal fun GlassTonalButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=ButtonDefaults.ContentPadding,content:@Composable RowScope.()->Unit){
    val c=MaterialTheme.colorScheme
    val interaction=remember{MutableInteractionSource()}
    val shape=RoundedCornerShape(20.dp)
    FilledTonalButton(onClick=onClick,enabled=enabled,modifier=modifier.secretaryPress(interaction).secretaryGlass(shape,base=if(enabled)c.surfaceContainerHigh else c.surfaceContainerLow),shape=shape,interactionSource=interaction,
        colors=ButtonDefaults.filledTonalButtonColors(containerColor=Color.Transparent,contentColor=c.onSurface,disabledContainerColor=Color.Transparent,disabledContentColor=c.onSurface.copy(alpha=.38f)),contentPadding=contentPadding,content=content)
}
@Composable private fun GlassIcon(onClick:()->Unit,content:@Composable ()->Unit){
    val interaction=remember{MutableInteractionSource()}
    IconButton(onClick=onClick,interactionSource=interaction,modifier=Modifier.size(48.dp).secretaryPress(interaction).secretaryGlass(RoundedCornerShape(17.dp),subtle=true),content=content)
}
@Composable internal fun GlassHeader(day:LocalDate,onSearch:()->Unit,onAdd:()->Unit,onSettings:()->Unit){
    Row(Modifier.fillMaxWidth().padding(start=18.dp,end=8.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val heading=tr("Today","今日")
                val style=MaterialTheme.typography.headlineMedium.copy(fontWeight=FontWeight.Bold)
                val width=androidx.compose.ui.text.rememberTextMeasurer().measure(heading,style).size.width
                val scale=(constraints.maxWidth.toFloat()/width.coerceAtLeast(1)).coerceIn(.72f,1f)
                Text(heading,style=style,fontSize=style.fontSize*scale)
            }
            Text(agendaDate(day),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MotionIconButton(onClick=onSearch){Icon(Icons.Outlined.Search,tr("Search tasks","タスクを検索"))}
        MotionIconButton(onClick=onSettings){Icon(Icons.Outlined.Settings,tr("Settings","設定"))}
        AddButton(onClick=onAdd)
    }
}
@Composable internal fun GlassFocusSurface(content:@Composable ColumnScope.()->Unit){
    val c=MaterialTheme.colorScheme
    val dark=c.background.luminance()<.35f
    Box(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(28.dp),base=c.surfaceContainer)){
        Canvas(Modifier.matchParentSize()){
            val r=size.maxDimension*.75f
            drawRect(Brush.radialGradient(listOf(c.primary.copy(alpha=if(dark).21f else .13f),Color.Transparent),center=Offset(size.width*.94f,0f),radius=r))
            drawRect(Brush.radialGradient(listOf(c.tertiary.copy(alpha=if(dark).17f else .08f),Color.Transparent),center=Offset(size.width*.04f,size.height*.96f),radius=r))
            val ribbon=Path().apply{moveTo(size.width*.92f,0f);lineTo(size.width,0f);lineTo(size.width,size.height*.15f);cubicTo(size.width*.79f,size.height*.22f,size.width*.67f,size.height*.26f,size.width*.56f,size.height*.43f);cubicTo(size.width*.70f,size.height*.23f,size.width*.83f,size.height*.08f,size.width*.92f,0f);close()}
            drawPath(ribbon,Brush.linearGradient(listOf(c.primary.copy(alpha=if(dark).45f else .20f),c.tertiary.copy(alpha=.08f),Color.Transparent),start=Offset(size.width,0f),end=Offset(size.width*.55f,size.height*.46f)))
        }
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable private fun GlassRing(timer:FocusTimer,running:Boolean,onPlay:()->Unit,enabled:Boolean,modifier:Modifier=Modifier,openEnded:Boolean=false){
    val c=MaterialTheme.colorScheme
    val dark=c.background.luminance()<.35f
    val progress = if (openEnded) null else focusProgress(timer)
    val active by animateFloatAsState(if (running) 1f else 0f, travel(), label="Ring weight")
    val colors=if(!dynamicPalette&&accentChoice=="blue")listOf(Color(0xFFB4E8FF),Color(0xFF21D9FF),Color(0xFF7868FF),Color(0xFF427EFF),Color(0xFFB4E8FF))else listOf(lerp(c.primary,Color.White,.45f),c.primary,c.tertiary,lerp(c.primary,c.tertiary,.35f),lerp(c.primary,Color.White,.45f))
    Box(modifier.aspectRatio(1f),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            val stroke=(8f + active * 1.5f).dp.toPx()
            val diameter=(size.minDimension-28.dp.toPx()).coerceAtLeast(1f)
            val origin=Offset((size.width-diameter)/2,(size.height-diameter)/2)
            val sweep=(progress?.value ?: 1f).coerceIn(0f,1f)*360f
            drawArc(c.onSurface.copy(alpha=.12f),-90f,360f,false,origin,Size(diameter,diameter),style=Stroke(stroke,cap=StrokeCap.Round))
            if(sweep>0f){
                val gradient=Brush.sweepGradient(colors,center=center)
                if(dark){
                    drawArc(gradient,-90f,sweep,false,origin,Size(diameter,diameter),alpha=.08f,style=Stroke(stroke+18.dp.toPx(),cap=StrokeCap.Round))
                    drawArc(gradient,-90f,sweep,false,origin,Size(diameter,diameter),alpha=.18f,style=Stroke(stroke+7.dp.toPx(),cap=StrokeCap.Round))
                }
                drawArc(gradient,-90f,sweep,false,origin,Size(diameter,diameter),style=Stroke(stroke,cap=StrokeCap.Round))
            }
        }
        val interaction=remember{MutableInteractionSource()}
        IconButton(onClick=onPlay,enabled=enabled,interactionSource=interaction,modifier=Modifier.size(56.dp).secretaryPress(interaction)){
            SecretaryPlayIcon(running,Modifier.size(34.dp),tint=if(enabled)c.onSurface else c.onSurface.copy(alpha=.38f),playLabel=tr("Play","開始"))
        }
    }
}
internal fun focusStreak(today:LocalDate,minutes:(LocalDate)->Int):Int{
    var date=if(minutes(today)>0)today else today.minusDays(1)
    var count=0
    while(count<3660&&minutes(date)>0){count++;date=date.minusDays(1)}
    return count
}
@Composable private fun GlassMetrics(timer:FocusTimer,onStats:(()->Unit)?){
    val day=LocalDate.now()
    val mins=timer.minutes(day)
    val streak=remember(day,timer.revision){focusStreak(day,timer::minutes)}
    val c=MaterialTheme.colorScheme
    HorizontalDivider(color=c.onSurface.copy(alpha=.09f))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Icon(Icons.Outlined.Timer,null,Modifier.size(24.dp),tint=c.primary)
            Column{Text(tr("Today's focus","今日の集中"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant);Text(if(mins>=60)String.format(Locale.ROOT,"%.1f h",mins/60.0)else minutesLabel(mins),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)}
        }
        Box(Modifier.width(1.dp).height(32.dp).background(c.onSurface.copy(alpha=.12f)))
        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Icon(Icons.Outlined.LocalFireDepartment,null,Modifier.size(24.dp),tint=if(streak>0)Color(0xFFFFB569)else c.onSurfaceVariant)
            Column(Modifier.weight(1f)){Text(tr("Streak","連続日数"),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant);Text("$streak "+tr(if(streak==1)"day" else "days","日"),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)}
            if(onStats!=null)MotionIconButton(onClick=onStats,modifier=Modifier.size(36.dp)){Icon(Icons.Outlined.ChevronRight,tr("Statistics","統計"))}
        }
    }
}
@Composable private fun phaseName(phase:Phase)=when(phase){Phase.FOCUS->tr("Focus","集中");Phase.SHORT->tr("Short break","短い休憩");Phase.LONG->tr("Long break","長い休憩")}
@Composable internal fun GlassTimerDashboard(timer:FocusTimer,title:String?,onPlay:()->Unit,onStats:(()->Unit)?=null){
    val c=MaterialTheme.colorScheme
    val idle=!timer.running&&timer.remaining==timer.duration
    var phaseMenu by remember{mutableStateOf(false)}
    GlassFocusSurface{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Box{
                GlassTonalButton({phaseMenu=true},enabled=idle,contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp)){
                    Icon(Icons.Outlined.CenterFocusStrong,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text(phaseName(timer.phase),maxLines=1);Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp))
                }
                DropdownMenu(expanded=phaseMenu,onDismissRequest={phaseMenu=false}){Phase.entries.forEach{phase->DropdownMenuItem(text={Text(phaseName(phase))},onClick={if(idle)timer.select(phase);phaseMenu=false})}}
            }
            Spacer(Modifier.weight(1f))
            GlassIcon({timer.reset()}){Icon(Icons.Outlined.Replay,tr("Reset","リセット"))}
            Spacer(Modifier.width(6.dp))
            GlassIcon({timer.skip()}){Icon(Icons.Outlined.SkipNext,tr("Skip phase","フェーズをスキップ"))}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            Column(Modifier.weight(.92f),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Text(String.format(Locale.ROOT,"%02d:%02d",timer.remaining/60,timer.remaining%60),style=MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings="tnum",fontSize=38.sp,letterSpacing=(-1.4).sp),fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false)
                Text(tr("Sessions: ","セッション：")+timer.count,style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                title?.takeIf{it.isNotBlank()}?.let{Text(it,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)}
            }
            GlassRing(timer,timer.running,onPlay,true,Modifier.weight(1.08f).heightIn(max=170.dp))
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            val presets=listOf(Triple(tr("Focus","集中"),timer.focus,Icons.Outlined.CenterFocusStrong),Triple(tr("Rest","休憩"),if(timer.phase==Phase.LONG)timer.long else timer.short,Icons.Outlined.Coffee))
            presets.forEachIndexed{index,(name,minutes,icon)->
                val selected=if(index==1)timer.phase!=Phase.FOCUS else timer.phase==Phase.FOCUS
                val shape=RoundedCornerShape(17.dp)
                val source=remember { MutableInteractionSource() }
                Surface(interactionSource=source,onClick={if(idle){if(index==1){if(timer.phase==Phase.FOCUS)timer.select(Phase.SHORT)}else timer.select(Phase.FOCUS)}},enabled=idle,modifier=Modifier.weight(1f).secretaryPress(source).secretaryGlass(shape,highlighted=selected,subtle=true),shape=shape,color=Color.Transparent){
                    Row(Modifier.fillMaxWidth().padding(vertical=11.dp,horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        Icon(icon,null,Modifier.size(21.dp),tint=if(selected)c.primary else c.onSurfaceVariant)
                        Column{Text(name,style=MaterialTheme.typography.titleSmall,maxLines=1);Text(minutesLabel(minutes),style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant,maxLines=1)}
                    }
                }
            }
        }
        GlassMetrics(timer,onStats)
    }
}
@Composable internal fun GlassOpenFocusDashboard(session:OpenFocus,timer:FocusTimer,task:Task?,day:LocalDate,activeTitle:String?=null,onStats:(()->Unit)?=null){
    val seconds=session.elapsed
    val c=MaterialTheme.colorScheme
    GlassFocusSurface{
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){Icon(Icons.Outlined.CenterFocusStrong,null,tint=c.primary);Text(tr("Open focus","自由集中"),style=MaterialTheme.typography.titleMedium)}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Column(Modifier.weight(1.03f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60),style=MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings="tnum",fontSize=28.sp,letterSpacing=(-1).sp),fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false)
                Text(activeTitle?:task?.displayTitle()?:tr("Choose a day priority first","優先事項を選択してください"),style=MaterialTheme.typography.bodyMedium,maxLines=3,overflow=TextOverflow.Ellipsis)
            }
            GlassRing(timer,session.running,{if(session.active)session.toggle()else task?.let{session.start(it.id,day)}},session.active||(!timer.running&&timer.remaining==timer.duration&&task!=null),Modifier.weight(.97f).heightIn(max=170.dp),openEnded=true)
        }
        if(session.active)GlassTonalButton({session.finish(timer)},Modifier.fillMaxWidth()){Text(tr("Finish & record focus time","終了して集中時間を記録"))}
        else if(timer.running||timer.remaining!=timer.duration)Text(tr("Finish or reset the Pomodoro timer first.","先にポモドーロを終了またはリセットしてください。"),style=MaterialTheme.typography.bodySmall)
        Text(tr("No countdown. Take breaks and finish when you need to.","時間制限なし。休憩を取り、必要に応じて終了してください。"),style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
        GlassMetrics(timer,onStats)
    }
}
