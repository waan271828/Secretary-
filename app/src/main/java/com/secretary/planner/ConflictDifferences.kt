package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal data class ConflictField(val label:String,val local:String,val sheet:String)
internal fun changedFields(local:Task?,remote:Task?,deleted:Boolean):List<ConflictField>{
    val dash="—"
    fun value(t:Task?, read:(Task)->String)=t?.let(read)?:dash
    fun date(t:Task)=if(t.unscheduled)tr("Unscheduled","日付なし")else t.date.toString()
    fun time(t:Task)=t.time?.format(DateTimeFormatter.ofPattern("HH:mm"))?:tr("No time","時刻なし")
    fun status(t:Task)=if(t.isDone(t.date))tr("Done","完了")else tr("Open","未完了")
    fun dates(d:Set<LocalDate>)=d.sorted().joinToString(", ").ifEmpty{dash}
    fun field(en:String,ja:String,read:(Task)->String)=ConflictField(tr(en,ja),value(local,read),value(remote,read))
    return listOf(
        field("Title","タイトル"){it.title},
        field("Translation","翻訳"){it.english.ifBlank{dash}},
        field("Date","日付",::date),
        field("Time","時刻",::time),
        ConflictField(tr("Status","状態"),local?.let(::status)?:tr("Deleted","削除"),remote?.let(::status)?:if(deleted)tr("Deleted","削除")else tr("Missing","見つかりません")),
        field("Duration (min)","所要時間（分）"){it.minutes.toString()},
        field("Category","カテゴリー"){it.area.display()},
        field("Priority","優先度"){it.priority.toString()},
        field("Repeat","繰り返し"){it.repeat.label()},
        field("Interval","間隔"){it.interval.toString()},
        field("Weekdays (1–7)","曜日（1〜7）"){it.weekdays.sorted().joinToString(", ").ifEmpty{dash}},
        field("Repeat until","繰り返し終了日"){it.until?.toString()?:dash},
        field("Repeat limit","繰り返し上限"){it.maxOccurrences?.toString()?:dash},
        field("Month day","月の日"){it.monthDay?.toString()?:dash},
        field("Month week","月の週"){it.monthWeek?.toString()?:dash},
        field("Month weekday","月の曜日"){it.monthWeekday?.toString()?:dash},
        field("Completed dates","完了日"){dates(it.completed)},
        field("Skipped dates","スキップ日"){dates(it.skipped)}
    ).filter{it.local!=it.sheet}
}

@Composable internal fun ConflictDifferences(local:Task?,remote:Task?,deleted:Boolean){
    val fields=changedFields(local,remote,deleted)
    if(fields.isEmpty())Text(tr("No visible field differences. The server revision may have changed.","表示項目に差がありません。サーバー側の更新があった可能性があります。"),style=MaterialTheme.typography.bodySmall)
    else Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text(tr("Local","端末"),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                Text(tr("Google Sheets","シート"),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.secondary)
            }
            fields.forEachIndexed{i,field->
                if(i>0)HorizontalDivider()
                Text(field.label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(field.local,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyMedium)
                    Text(field.sheet,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,style=MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
