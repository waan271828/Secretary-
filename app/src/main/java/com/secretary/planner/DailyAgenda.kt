package com.secretary.planner

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

internal fun agendaDate(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern(tr("EEEE, MMMM d","M月d日 EEEE"), Locale.forLanguageTag(appLanguage)))

private fun durationText(minutes: Int): String {
    if (minutes < 60) return minutesLabel(minutes)
    val hours = minutes / 60
    val rest = minutes % 60
    return hours.toString()+tr("h","時間") + if (rest == 0) "" else " "+minutesLabel(rest)
}

@Composable
internal fun AgendaBreakCard(rest: AgendaBreak, onDone: () -> Unit, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    val haptic=LocalHapticFeedback.current
    val openOptions = { haptic.performHapticFeedback(HapticFeedbackType.LongPress);menu=true }
    val dark = MaterialTheme.colorScheme.background.luminance() < .35f
    val background = if (dark) Color(0xFF164D34) else Color(0xFFCBF3D8)
    val foreground = if (dark) Color(0xFFCBF3D8) else Color(0xFF10492D)
    Surface(
        modifier = modifier.fillMaxWidth()
            .pointerInput(haptic){detectTapGestures(onLongPress={openOptions()})}
            .semantics { onLongClick(label=tr("Break options", "休憩のオプション")) { openOptions();true } },
        shape = RoundedCornerShape(18.dp),
        color = background,
        contentColor = foreground
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MotionIconButton(onClick = onDone, enabled = rest.ready, colors = IconButtonDefaults.iconButtonColors(
                contentColor = foreground, disabledContentColor = foreground.copy(alpha = .45f)
            )) {
                Icon(Icons.Outlined.Coffee, contentDescription = tr("Complete break", "休憩を完了"))
            }
            Column(Modifier.weight(1f)) {
                Text(tr("Break", "休憩"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(minutesLabel(rest.minutes), style = MaterialTheme.typography.bodySmall)
            }
            Box {
                MotionIconButton(onClick = onSkip) {
                    Icon(Icons.Outlined.SkipNext, tr("Skip break", "休憩をスキップ"), Modifier.size(20.dp), tint = foreground)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu=false }) {
                    DropdownMenuItem(text={Text(tr("Complete break", "休憩を完了"))}, enabled=rest.ready,
                        onClick={menu=false;onDone()})
                    DropdownMenuItem(text={Text(tr("Skip break", "休憩をスキップ"))}, onClick={menu=false;onSkip()})
                }
            }
        }
    }
}

@Composable
private fun ProgressPercent(value: () -> Float, ink: Color) {
    val percent by remember(value) { derivedStateOf { (value() * 100).roundToInt().coerceIn(0,100) } }
    Text("$percent%",style=MaterialTheme.typography.labelMedium,color=ink,
        modifier=Modifier.clearAndSetSemantics { })
}

@Composable
internal fun DaySummary(
    day: LocalDate, tasks: List<Task>, checkedIn: Boolean, reviewed: Boolean,
    routine: () -> Unit, statistics: () -> Unit
) {
    val remaining = tasks.filterNot { it.isDone(day) }
    val done = tasks.size - remaining.size
    val fraction = done.toFloat() / tasks.size.coerceAtLeast(1)
    val progress by animateFloatAsState(fraction, travel(), visibilityThreshold=.0005f, label="Daily progress")
    val work = remaining.filter { !it.reminder && it.area != Area.REST }.sumOf { it.minutes }
    val rest = remaining.filter { !it.reminder && it.area == Area.REST }.sumOf { it.minutes }
    val detail = listOfNotNull(
        if (work > 0) durationText(work) + tr(" work"," 作業") else null,
        if (rest > 0) durationText(rest) + tr(" rest"," 休憩") else null
    ).joinToString("  ·  ")

    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(20.dp)).padding(horizontal=12.dp,vertical=6.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                val count = remaining.size
                Text(when {
                    tasks.isEmpty() -> tr("Open day","予定なし")
                    count==0 -> tr("All done","すべて完了")
                    count==1 -> tr("1 task left","残り1件")
                    else -> tr("Remaining","残り")+" · "+count
                },style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Text(detail.ifBlank {
                    if(tasks.isEmpty()) tr("Tap + to add a task","＋でタスクを追加")
                    else tr("Completed","完了")+" $done / ${tasks.size}"
                },style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
            val ink = colors.primary
            Box(Modifier.size(52.dp).clip(CircleShape).clickable(role=Role.Button,onClick=statistics)
                .semantics {
                    contentDescription=tr("Statistics","統計")
                    stateDescription=tr("Completed","完了")+" $done / ${tasks.size}"
                },contentAlignment=Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                    val stroke = Stroke(width=4.dp.toPx(), cap=StrokeCap.Round)
                    drawCircle(ink.copy(alpha=.23f),style=stroke)
                    if (progress > 0f) drawArc(ink,-90f,360f*progress.coerceIn(0f,1f),false,style=stroke)
                }
                ProgressPercent({ progress }, ink)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceAround) {
            MotionTextButton(onClick=routine) {
                Icon(if (checkedIn && reviewed) Icons.Outlined.CheckCircle else Icons.Outlined.AutoAwesome,null,Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Daily routine","毎日のルーティン"))
            }
            MotionTextButton(onClick=statistics) {
                Text(tr("Statistics","統計"))
            }
        }
    }
}

@Composable
internal fun DoNowCard(
    choice: NowTask, edit: () -> Unit, complete: () -> Unit, start: () -> Unit, skip: (() -> Unit)?
) {
    val task = choice.task
    val whenLabel = when {
        choice.upcoming -> tr("Up next","次の予定")
        task.unscheduled -> tr("Do now · Unscheduled","今やること・日付なし")
        choice.occurrence < LocalDate.now() -> tr("Do now · Overdue","今やること・期限超過")
        else -> tr("Do now","今やること")
    }
    val detail = listOfNotNull(whenLabel, task.time?.toString(),task.minutes.takeIf { it>0 }?.let(::durationText),
        if(task.dailyHabit()) tr("Streak","連続日数")+" "+task.streak(LocalDate.now()).current else null)
        .joinToString("  ·  ")
    val primary = MaterialTheme.colorScheme.primary
    val base = if (primary.luminance() > .2f) lerp(primary, Color(0xFF10203D), .52f) else primary
    val ink = Color.White
    val gradient = Brush.linearGradient(listOf(lerp(base, Color(0xFF111843), .47f), base))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(gradient)) {
        Canvas(Modifier.matchParentSize()) {
            val origin = Offset(size.width * .94f, -size.height * .26f)
            repeat(8) { i ->
                drawCircle(ink.copy(alpha=.085f), size.height * (.7f + .094f*i), origin, style=Stroke(1.dp.toPx()))
            }
        }
        Column(Modifier.padding(horizontal=16.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick=edit).heightIn(min=48.dp).secretaryArrival(task.id,1)) {
                    Text(detail,color=ink.copy(alpha=.88f),style=MaterialTheme.typography.labelLarge)
                    Text(task.displayTitle(),color=ink,style=MaterialTheme.typography.titleLarge,
                        maxLines=3,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
                }
                if (skip!=null) MotionIconButton(onClick=skip) {
                    Icon(Icons.Outlined.SkipNext,tr("Suggest another task","別のタスクを提案"),tint=ink)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                MotionButton(onClick=start,modifier=Modifier.weight(1.25f),contentPadding=PaddingValues(6.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=ink,contentColor=lerp(base,Color.Black,.22f))) {
                    Icon(Icons.Outlined.PlayArrow,null,Modifier.size(20.dp))
                    Text(tr("Start focus","集中を開始"))
                }
                MotionButton(onClick=complete,modifier=Modifier.weight(1f),contentPadding=PaddingValues(6.dp),
                    colors=ButtonDefaults.buttonColors(containerColor=ink.copy(alpha=.15f),contentColor=ink)) {
                    Icon(Icons.Outlined.Check,null,Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Done","完了"))
                }
            }
        }
    }
}

@Composable
internal fun ActiveSession(timer: FocusTimer, session: OpenFocus, tasks: List<Task>, open: () -> Unit) {
    val running = if (session.active) session.running else timer.running
    val seconds = if (session.active) session.elapsed else timer.remaining
    val id = if (session.active) session.taskId else timer.taskId
    val label = if (!session.active && timer.phase != Phase.FOCUS) tr("Break","休憩")
        else tasks.find { it.id == id }?.displayTitle() ?: tr("Focus session","集中セッション")
    Surface(onClick=open, shape=RoundedCornerShape(18.dp), color=MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start=14.dp,end=4.dp,top=4.dp,bottom=4.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Timer,tr("Open timer","タイマーを開く"))
            Text(label,Modifier.weight(1f),maxLines=3,overflow=TextOverflow.Ellipsis)
            Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),fontWeight=FontWeight.Bold)
            MotionIconButton(onClick={ if (session.active) session.toggle() else timer.startPause() }) {
                SecretaryPlayIcon(running, Modifier.size(24.dp), playLabel=tr("Resume","再開"))
            }
        }
    }
}

@Composable
internal fun AddButton(description: String=tr("Add task","タスクを追加"), onClick: () -> Unit) {
    MotionFilledIconButton(onClick=onClick) { Icon(Icons.Outlined.Add,description,Modifier.size(26.dp)) }
}

@Composable
internal fun MonthHeader(day: LocalDate, today: LocalDate, select: (LocalDate) -> Unit, add: () -> Unit) {
    val locale = Locale.forLanguageTag(appLanguage)
    Row(Modifier.fillMaxWidth().padding(start=18.dp,end=8.dp,top=6.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
        val distance = with(LocalDensity.current) { 18.dp.roundToPx() } * layoutSign()
        AnimatedContent(YearMonth.from(day), Modifier.weight(1f), transitionSpec = {
            pageTransition(targetState.compareTo(initialState).coerceIn(-1,1), distance)
        }, label="Month heading") { month ->
            Text(month.format(DateTimeFormatter.ofPattern(tr("MMM yyyy","yyyy年M月"),locale)),
                style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        }
        MotionTextButton(onClick={select(today)},contentPadding=PaddingValues(4.dp)) { Text(tr("Today","今日")) }
        MotionIconButton(onClick={select(day.minusMonths(1))}) { Icon(Icons.Outlined.ChevronLeft,tr("Previous month","前月")) }
        MotionIconButton(onClick={select(day.plusMonths(1))}) { Icon(Icons.Outlined.ChevronRight,tr("Next month","翌月")) }
        AddButton(onClick=add)
    }
}

@Composable
internal fun MonthCalendar(day: LocalDate, today: LocalDate, tasks: List<Task>, select: (LocalDate) -> Unit) {
    val month = YearMonth.from(day)
    val start = month.atDay(1).dayOfWeek.value - 1
    val dates = remember(month) { (1..month.lengthOfMonth()).map { month.atDay(it) } }
    val pending = remember(month,tasks) {
        dates.filter { date -> tasks.any { it.occurs(date) && !it.isDone(date) } }.toSet()
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(22.dp)).padding(6.dp)) {
        Row {
            val names = java.time.DayOfWeek.values().map { it.getDisplayName(java.time.format.TextStyle.SHORT,Locale.forLanguageTag(appLanguage)).takeLast(3) }
            names.forEach { name ->
                Box(Modifier.weight(1f).height(28.dp),contentAlignment=Alignment.Center) {
                    Text(name,style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
                }
            }
        }
        repeat((start+dates.size+6)/7) { week ->
            Row {
                repeat(7) { weekday ->
                    val date = dates.getOrNull(week*7+weekday-start)
                    if (date == null) Spacer(Modifier.weight(1f)) else {
                        val selected = date==day
                        val ink = if (selected) colors.onPrimary else if (date==today) colors.primary else colors.onSurface
                        val description = agendaDate(date) + if (date in pending) tr(", pending tasks","、未完了あり") else ""
                        Box(Modifier.weight(1f).height(44.dp).clip(CircleShape)
                            .selectable(selected,role=Role.Button,onClick={select(date)})
                            .semantics { contentDescription=description },contentAlignment=Alignment.Center) {
                            Box(Modifier.size(38.dp).clip(CircleShape)
                                .background(if (selected) colors.primary else Color.Transparent)
                                .then(if (!selected && date==today) Modifier.border(1.dp,colors.primary,CircleShape) else Modifier),
                                contentAlignment=Alignment.Center) {
                                Text(date.dayOfMonth.toString(),style=MaterialTheme.typography.bodyMedium,color=ink)
                                if (date in pending) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=3.dp)
                                    .size(4.dp).background(if (selected) ink else colors.primary,CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}
