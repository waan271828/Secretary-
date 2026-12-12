package com.secretary.planner

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal const val DEFAULT_TIMES = "15, 25, 30, 45, 60, 90"
internal fun durationChoices(raw:String): List<Int>? {
    val values=raw.replace('，',',').split(',').map { it.trim().toIntOrNull() ?: return null }
    return values.distinct().takeIf { it.size in 1..16 && it.all { n->n in 1..1440 } }
}

internal fun categories(raw:String) = raw.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun TaskPreferences(prefs:SharedPreferences,manage:()->Unit) {
    var times by remember { mutableStateOf(prefs.getString("times",DEFAULT_TIMES).orEmpty()) }
    var assist by remember { mutableStateOf(prefs.getBoolean("taskAi",false)) }
    Text(tr("Task defaults","タスクの設定"),style=MaterialTheme.typography.titleLarge)
    OutlinedTextField(times,{ times=it
        if (durationChoices(it)!=null) prefs.edit().putString("times",it).apply()
    },Modifier.fillMaxWidth(),label={Text(tr("Duration shortcuts","時間の候補"))},
        isError=durationChoices(times)==null,
        supportingText={Text(tr("Enter 1–16 minute values separated by commas. Valid changes save automatically.","分数をカンマ区切りで1～16個入力。有効な変更は自動保存されます。"))})
    TextButton(onClick={times=DEFAULT_TIMES;prefs.edit().remove("times").apply()}) { Text(tr("Reset durations","時間をリセット")) }
    OutlinedButton(manage,Modifier.fillMaxWidth()) { Text(tr("Task categories","タスクのカテゴリ")) }
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text(tr("Automatic ChatGPT task details","ChatGPTによるタスク詳細の自動作成"),Modifier.weight(1f))
        Switch(assist,{assist=it;prefs.edit().putBoolean("taskAi",it).apply()})
    }
    Text(tr("Sends the title, type and language to your connected ChatGPT account for missing details. Offline estimates are available without a connection.","不足情報のため、タイトル・種類・言語を接続中のChatGPTに送ります。オフラインでも見積もれます。"),style=MaterialTheme.typography.bodySmall)
    HorizontalDivider()
}
