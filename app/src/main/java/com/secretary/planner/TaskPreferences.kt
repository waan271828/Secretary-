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
@Composable internal fun TaskPreferences(prefs:SharedPreferences) {
    var times by remember { mutableStateOf(prefs.getString("times",DEFAULT_TIMES).orEmpty()) }
    var names by remember { mutableStateOf(prefs.getString("categories","").orEmpty()) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hiddenCategories",emptySet()).orEmpty()) }
    var assist by remember { mutableStateOf(prefs.getBoolean("taskAi",false)) }
    Text(tr("Task defaults","タスクの設定"),style=MaterialTheme.typography.titleLarge)
    OutlinedTextField(times,{ times=it
        if (durationChoices(it)!=null) prefs.edit().putString("times",it).apply()
    },Modifier.fillMaxWidth(),label={Text(tr("Duration shortcuts","時間の候補"))},
        isError=durationChoices(times)==null,
        supportingText={Text(tr("Enter 1–16 minute values separated by commas. Valid changes save automatically.","分数をカンマ区切りで1～16個入力。有効な変更は自動保存されます。"))})
    TextButton(onClick={times=DEFAULT_TIMES;prefs.edit().remove("times").apply()}) { Text(tr("Reset durations","時間をリセット")) }
    Text(tr("Visible categories","表示するカテゴリ"))
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Area.entries.filter { it!=Area.OTHER }.forEach { area ->
            FilterChip(area.name !in hidden,{
                hidden=if(area.name in hidden) hidden-area.name else hidden+area.name
                prefs.edit().putStringSet("hiddenCategories",hidden).apply()
            },label={Text(area.display())})
        }
    }
    OutlinedTextField(names,{names=it;prefs.edit().putString("categories",it).apply()},
        Modifier.fillMaxWidth(),label={Text(tr("Custom categories","カスタムカテゴリ"))},
        supportingText={Text(tr("One per line. Removing a category keeps existing tasks labeled.","1行に1件。削除しても既存のタスクのラベルは保持されます。"))},minLines=2)
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text(tr("Automatic ChatGPT task details","ChatGPTによるタスク詳細の自動作成"),Modifier.weight(1f))
        Switch(assist,{assist=it;prefs.edit().putBoolean("taskAi",it).apply()})
    }
    Text(tr("Sends the title, type and language to your connected ChatGPT account for missing details. Offline estimates are available without a connection.","不足情報のため、タイトル・種類・言語を接続中のChatGPTに送ります。オフラインでも見積もれます。"),style=MaterialTheme.typography.bodySmall)
    HorizontalDivider()
}
