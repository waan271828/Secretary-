package com.secretary.planner

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal object StartupGuideState {
    const val KEY = "startupGuideSeen"
    // The icon migration marker predates this guide and is written on every old installation.
    // Explicitly record false before that marker is written on a fresh installation.
    fun initialize(prefs: SharedPreferences) {
        if (!prefs.contains(KEY)) prefs.edit().putBoolean(KEY, prefs.getBoolean("mainIconMigrated", false)).commit()
    }
    fun shouldShow(prefs: SharedPreferences) = !prefs.getBoolean(KEY, false)
    fun finish(prefs: SharedPreferences) { prefs.edit().putBoolean(KEY, true).commit() }
}

private data class GuideStep(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val rows: List<Pair<ImageVector, String>>
)

private fun guideSteps() = listOf(
    GuideStep(Icons.Outlined.Today, tr("Welcome to Secretary","Secretaryへようこそ"),
        tr("Start in Today. Capture tasks, see your agenda and choose one important thing to work on.","「今日」から始めましょう。タスクを追加し、予定を見て、大切なことを一つ選びます。"),
        listOf(Icons.Outlined.Add to tr("Add task","タスクを追加"), Icons.Outlined.CheckCircle to tr("Day focus","今日の集中目標"), Icons.Outlined.CalendarToday to tr("Agenda","予定"))),
    GuideStep(Icons.Outlined.CalendarMonth, tr("Plan a realistic day","無理のない一日を計画"),
        tr("Use the morning routine to check in and review a plan based on your energy and existing commitments. Apply it when you are ready.","朝のルーティンで体調を記録し、活力と既存の予定に合わせた計画を確認します。準備ができたら適用しましょう。"),
        listOf(Icons.Outlined.FavoriteBorder to tr("Daily check-in","今日の振り返り"), Icons.Outlined.EventNote to tr("Plan day","一日の計画"), Icons.Outlined.DoneAll to tr("Apply plan","計画を適用"))),
    GuideStep(Icons.Outlined.Timer, tr("Focus, then recover","集中して、休憩する"),
        tr("Open Focus, select a task and start the timer. Take breaks between sessions and mark tasks done when finished.","「集中」でタスクを選び、タイマーを開始します。合間に休憩し、終わったタスクを完了にしましょう。"),
        listOf(Icons.Outlined.PlayArrow to tr("Start focus","集中を開始"), Icons.Outlined.Coffee to tr("Take a break","休憩する"), Icons.Outlined.CheckCircle to tr("Mark done","完了にする"))),
    GuideStep(Icons.Outlined.BarChart, tr("See your progress","進捗を確認"),
        tr("Open Statistics from Today to review completed tasks, focus time and rest time. Explore the task library and Calendar to see the bigger picture.","「今日」から統計を開き、完了タスク、集中時間、休憩時間を確認します。タスク一覧とカレンダーで全体を把握できます。"),
        listOf(Icons.Outlined.BarChart to tr("Statistics","統計"), Icons.Outlined.ListAlt to tr("Task library","タスク一覧"), Icons.Outlined.CalendarToday to tr("Calendar","カレンダー"))),
    GuideStep(Icons.Outlined.Tune, tr("Make Secretary yours","自分に合ったSecretaryに"),
        tr("In Settings, customize appearance, language and notifications. Connect Sheets, use Secretary AI or exchange Markdown with Obsidian if you want. These are optional.","設定で外観、言語、通知を変更できます。必要に応じてSheets、Secretary AI、ObsidianとのMarkdown入出力を利用できます。"),
        listOf(Icons.Outlined.Palette to tr("Appearance & language","外観・言語"), Icons.Outlined.Sync to tr("Data & sync","データ・同期"), Icons.Outlined.Description to "Obsidian"))
)

@Composable
internal fun StartupGuide(onClose: () -> Unit) {
    val steps = guideSteps()
    var page by rememberSaveable { mutableIntStateOf(0) }
    val index = page.coerceIn(steps.indices)
    fun back() { if (index > 0) page = index - 1 else onClose() }
    BackHandler { back() }
    Surface(Modifier.fillMaxSize().colorWash(), color = androidx.compose.ui.graphics.Color.Transparent) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment=Alignment.Center) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Startup guide","スタートガイド"), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                MotionTextButton(onClick = onClose) { Text(tr("Skip","スキップ")) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.indices.forEach { i ->
                    val filled by animateFloatAsState(if (i <= index) 1f else 0f,
                        travel(), label = "Guide progress")
                    val start = if (layoutSign() > 0) 0f else 1f
                    Box(Modifier.weight(1f).height(4.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            transformOrigin = TransformOrigin(start, .5f)
                            scaleX = filled.coerceIn(0f, 1f)
                        }.background(MaterialTheme.colorScheme.primary, CircleShape))
                    }
                }
            }
            Text("${index + 1} / ${steps.size}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            val distance = with(LocalDensity.current) { 48.dp.roundToPx() } * layoutSign()
            AnimatedContent(
                targetState = index,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val direction = if (targetState > initialState) 1 else -1
                    pageTransition(direction, distance)
                },
                label = "startup guide pages"
            ) { stepIndex ->
                val step = steps[stepIndex]
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(112.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(step.icon, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(step.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(step.description, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            step.rows.forEach { (icon, label) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(label, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = index > 0, enter = fadeIn(tone()) + expandHorizontally(travel()),
                    exit = fadeOut(tone()) + shrinkHorizontally(travel())
                ) {
                    MotionOutlinedButton(onClick = { page = (page - 1).coerceAtLeast(0) }) { Text(tr("Back","戻る")) }
                }
                MotionButton(onClick = { if (index == steps.lastIndex) onClose() else page = index + 1 },
                    modifier = Modifier.weight(1f).heightIn(min=52.dp)) {
                    Text(if (index == steps.lastIndex) tr("Get started","はじめる") else tr("Next","次へ"))
                }
            }
        }
        }
    }
}
