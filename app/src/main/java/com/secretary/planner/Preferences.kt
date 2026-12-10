package com.secretary.planner
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal var appLanguage by mutableStateOf("en")
internal var appTheme by mutableStateOf("system")
internal var dynamicPalette by mutableStateOf(true)
internal var accentChoice by mutableStateOf("blue")
internal var compactTasks by mutableStateOf(true)
internal fun tr(en:String,ja:String)=if(appLanguage=="ja")ja else en
internal fun minutesLabel(n:Int)=if(appLanguage=="ja")"$n 分" else "$n min"
internal fun Area.display()=when(this){Area.STUDY->tr("Study","学業");Area.JAPANESE->tr("Japanese","日本語");Area.PROJECT->tr("Projects","プロジェクト");Area.JAPAN->tr("Relocation","移住");Area.REST->tr("Rest","休憩");Area.OTHER->tr("Other","その他")}
internal fun Task.displayTitle()=if(appLanguage=="en" && english.isNotBlank()) english else title
internal fun localizedSuggestions(state:State,day:LocalDate):List<String>{
 val pending=tasksOn(state.tasks,day).filterNot{it.isDone(day)}
 val check=state.checkins.find{it.date==day}
 return buildList {
  if(check!=null && (check.energy<=4||check.sleep<6)) add(tr("Low energy: prioritize essentials and recovery.","活力が低めです。必須タスクと休養を優先しましょう。"))
  if(pending.filter{it.area!=Area.REST}.sumOf{it.minutes}>=180 && pending.filter{it.area==Area.REST}.sumOf{it.minutes}<30) add(tr("Plan at least 30 minutes of rest.","少なくとも30分の休憩を予定しましょう。"))
  pending.filter{it.area!=Area.REST}.maxByOrNull{it.priority}?.let{add(tr("Next priority: ","次の優先タスク：")+it.displayTitle())}
  if(pending.isEmpty())add(tr("No pending tasks today.","今日の未完了タスクはありません。"))
 }
}
@Composable internal fun PreferenceControls(prefs:SharedPreferences){
 Text(tr("Language","言語"),style=MaterialTheme.typography.titleMedium)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
  FilterChip(selected=appLanguage=="en",onClick={appLanguage="en";prefs.edit().putString("language","en").apply()},label={Text("English")})
  FilterChip(selected=appLanguage=="ja",onClick={appLanguage="ja";prefs.edit().putString("language","ja").apply()},label={Text("日本語")})
 }
 Text(tr("Appearance","外観"),style=MaterialTheme.typography.titleMedium)
 Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
  listOf("system","light","dark").forEach{ mode ->
   FilterChip(selected=appTheme==mode,onClick={appTheme=mode;prefs.edit().putString("theme",mode).apply()},label={Text(when(mode){"light"->tr("Light","ライト");"dark"->tr("Dark","ダーク");else->tr("System","システム")})})
  }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
  Text(tr("Dynamic colors (Android 12+)","ダイナミックカラー（Android 12+）"),Modifier.weight(1f))
  Switch(checked=dynamicPalette,onCheckedChange={dynamicPalette=it;prefs.edit().putBoolean("dynamic",it).apply()})
 }
 Text(tr("Accent color","アクセントカラー"),style=MaterialTheme.typography.titleMedium)
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
  secretaryPalettes.forEach{palette->
   IconButton(onClick={accentChoice=palette.id;dynamicPalette=false;prefs.edit().putString("accent",palette.id).putBoolean("dynamic",false).apply()}){
    Box(Modifier.size(34.dp).background(palette.light,CircleShape),contentAlignment=Alignment.Center){
     if(!dynamicPalette&&accentChoice==palette.id)Icon(Icons.Default.Check,tr("Selected","選択済み"),tint=Color.White,modifier=Modifier.size(20.dp))
    }
   }
  }
 }
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f)){Text(tr("Compact tasks","コンパクトなタスク"));Text(tr("Fit more tasks on screen","より多くのタスクを表示"),style=MaterialTheme.typography.bodySmall)}
  Switch(compactTasks,{compactTasks=it;prefs.edit().putBoolean("compactTasks",it).apply()})
 }
 Text(tr("Task titles are not automatically translated.","タスク名は自動翻訳されません。"),style=MaterialTheme.typography.bodySmall)
}
