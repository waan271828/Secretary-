package com.secretary.planner
import android.content.SharedPreferences
import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
internal const val DEFAULT_ICON=1
internal var iconChoice by mutableIntStateOf(DEFAULT_ICON)
internal val secretaryIcons=intArrayOf(R.drawable.secretary_icon_0,R.drawable.secretary_icon_1,R.drawable.secretary_icon_2,R.drawable.secretary_icon_3,R.drawable.secretary_icon_4,R.drawable.secretary_icon_5,R.drawable.secretary_icon_6,R.drawable.secretary_icon_7,R.drawable.secretary_icon_8,R.drawable.secretary_icon_9,R.drawable.secretary_icon_10,R.drawable.secretary_icon_11)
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
internal fun selectSecretaryIcon(context:android.content.Context,prefs:SharedPreferences,i:Int):Boolean{
    val chosen=i.coerceIn(0,11)
    val pm=context.packageManager
    val previous=prefs.getInt("iconChoice",DEFAULT_ICON).coerceIn(0,11)
    fun component(index:Int)=ComponentName(context.packageName,context.packageName+".Launcher"+index)
    fun desired(index:Int)=if(index==chosen)PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    fun current(index:Int):Int{
        val state=pm.getComponentEnabledSetting(component(index))
        return if(state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT){
            if(index==DEFAULT_ICON)PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }else state
    }
    // Persist intent before changing the launcher component, because some launchers
    // recreate the activity despite DONT_KILL_APP.
    if(!prefs.edit().putInt("iconChoice",chosen).putBoolean("mainIconMigrated",true).commit())return false
    return runCatching{
        val changed=(listOf(chosen)+(0..11).filter{it!=chosen}).filter{current(it)!=desired(it)}
        if(android.os.Build.VERSION.SDK_INT>=33&&changed.isNotEmpty()){
            pm.setComponentEnabledSettings(changed.map { index ->
                val setting = if (index == chosen) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                PackageManager.ComponentEnabledSetting(component(index), setting, PackageManager.DONT_KILL_APP)
            })
        } else changed.forEach { index ->
            val setting = if (index == chosen) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            pm.setComponentEnabledSetting(component(index), setting, PackageManager.DONT_KILL_APP)
        }
        check((0..11).all{current(it)==desired(it)})
        iconChoice=chosen
        true
    }.getOrElse{
        prefs.edit().putInt("iconChoice",previous).apply()
        iconChoice=previous
        false
    }
}
@Composable internal fun PreferenceControls(prefs:SharedPreferences){
 Text(tr("Language","言語"),style=MaterialTheme.typography.titleMedium)
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
  FilterChip(selected=appLanguage=="en",onClick={appLanguage="en";prefs.edit().putString("language","en").apply()},label={Text("English")})
  FilterChip(selected=appLanguage=="ja",onClick={appLanguage="ja";prefs.edit().putString("language","ja").apply()},label={Text("日本語")})
 }
 Text(tr("Appearance","外観"),style=MaterialTheme.typography.titleMedium)
 GlassTonalButton(onClick={appTheme="dark";dynamicPalette=false;accentChoice="blue";prefs.edit().putString("theme","dark").putBoolean("dynamic",false).putString("accent","blue").apply()},modifier=Modifier.fillMaxWidth()){Text(tr("Ocean glass · reference theme","Ocean glass・参考テーマ"))}
 Text(tr("Glass styling adapts to your theme and Android dynamic colors.","ガラス風の外観はテーマとAndroidの動的配色に対応します。"),style=MaterialTheme.typography.bodySmall)
 Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
  listOf("system","light","dark").forEach{ mode ->
   FilterChip(selected=appTheme==mode,onClick={appTheme=mode;prefs.edit().putString("theme",mode).apply()},label={Text(when(mode){"light"->tr("Light","ライト");"dark"->tr("Dark","ダーク");else->tr("System","システム")})})
  }
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
  Text(tr("Dynamic colors (Android 12+)","ダイナミックカラー（Android 12+）"),Modifier.weight(1f))
  Switch(checked=dynamicPalette,onCheckedChange={dynamicPalette=it;prefs.edit().putBoolean("dynamic",it).apply()})
 }
 Text(tr("Accent color","アクセントカラー"),style=MaterialTheme.typography.titleMedium)
 secretaryPalettes.chunked(2).forEach{group-> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){group.forEach{palette->
  FilterChip(selected=!dynamicPalette&&accentChoice==palette.id,onClick={accentChoice=palette.id;dynamicPalette=false;prefs.edit().putString("accent",palette.id).putBoolean("dynamic",false).apply()},label={Text(paletteName(palette.id))},leadingIcon={Box(Modifier.size(18.dp).background(palette.light,CircleShape))})
 }}}
 Text(tr("App icon","アプリアイコン"),style=MaterialTheme.typography.titleMedium)
 Text(tr("Blue ribbon on white is the default. Choose another launcher icon if you prefer.","既定は白地に青いリボンです。別のアイコンも選べます。"),style=MaterialTheme.typography.bodySmall)
 val context=LocalContext.current
 var iconStatus by remember{mutableStateOf("")}
 fun chooseIcon(i:Int){iconStatus=if(selectSecretaryIcon(context,prefs,i))tr("Icon selected. Your launcher may take a moment to refresh.","アイコンを選択しました。ホーム画面の更新に時間がかかる場合があります。")else tr("Could not change the launcher icon. Try again.","アイコンを変更できません。再試行してください。")}
 (0..2).forEach{row->
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
   (listOf(DEFAULT_ICON)+(0..11).filter{it!=DEFAULT_ICON}).drop(row*4).take(4).forEach{i->
    IconButton(onClick={
     chooseIcon(i)
    }){
     Box(contentAlignment=Alignment.Center){
      Icon(painterResource(secretaryIcons[i]),if(i==DEFAULT_ICON)tr("Default app icon","既定のアイコン")else tr("App icon","アイコン")+" "+(i+1),Modifier.size(38.dp).clip(CircleShape),tint=Color.Unspecified)
      if(iconChoice==i)Icon(Icons.Default.Check,tr("Selected","選択済み"),Modifier.size(18.dp).align(Alignment.BottomEnd).background(MaterialTheme.colorScheme.primary,CircleShape),tint=MaterialTheme.colorScheme.onPrimary)
     }
    }
   }
  }
 }
 OutlinedButton(onClick={chooseIcon(DEFAULT_ICON)},modifier=Modifier.fillMaxWidth()){Text(tr("Restore default icon","既定のアイコンに戻す"))}
 if(iconStatus.isNotBlank())Text(iconStatus,style=MaterialTheme.typography.bodySmall)
 Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
  Column(Modifier.weight(1f)){Text(tr("Compact tasks","コンパクトなタスク"));Text(tr("Fit more tasks on screen","より多くのタスクを表示"),style=MaterialTheme.typography.bodySmall)}
  Switch(compactTasks,{compactTasks=it;prefs.edit().putBoolean("compactTasks",it).apply()})
 }
 Text(tr("Task titles are not automatically translated.","タスク名は自動翻訳されません。"),style=MaterialTheme.typography.bodySmall)
 LaunchedEffect(appTheme,dynamicPalette,accentChoice,appLanguage){kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){runCatching{DeviceFeatures.refreshWidget(context,Store(context).load())}}}
}
