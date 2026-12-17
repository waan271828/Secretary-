package com.secretary.planner

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.*
import java.time.format.*
import java.util.Locale
import kotlinx.coroutines.delay

internal fun sleepTitle() = tr("Sleep & alarms","睡眠とアラーム")
private fun weekday(i: Int) = DayOfWeek.of(i+1).getDisplayName(TextStyle.SHORT,Locale.forLanguageTag(appLanguage))
private fun Long.shortDate() = local().format(DateTimeFormatter.ofPattern("EEE, MMM d",Locale.forLanguageTag(appLanguage)))
private fun Long.atTime(c: Context, set: (Long)->Unit) {
    val date = local()
    TimePickerDialog(c,{_,h,m->set(date.withHour(h).withMinute(m).withSecond(0).withNano(0).toInstant().toEpochMilli())},
        date.hour,date.minute,true).show()
}

@Composable
private fun AlarmEditor(original: WakeRule?, close: ()->Unit, save: (WakeRule)->Boolean) {
    var minute by rememberSaveable { mutableIntStateOf(original?.minute ?: 420) }
    var days by rememberSaveable { mutableIntStateOf(original?.days ?: 0) }
    val context=LocalContext.current
    var failed by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest=close,title={Text(tr("Wake alarm","起床アラーム"))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Surface(onClick={
                    TimePickerDialog(context,{_,h,m->minute=h*60+m},minute/60,minute%60,true).show()
                },shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.Center,
                        verticalAlignment=Alignment.CenterVertically) {
                        Text(DailyPlanner.label(minute),fontSize=38.sp,lineHeight=46.sp)
                        Spacer(Modifier.width(10.dp))
                        Icon(Icons.Outlined.Edit,tr("Change time","時刻を変更"))
                    }
                }
                Text(when(days) { 0 -> tr("Once","1回");127 -> tr("Every day","毎日")
                    else -> tr("Repeat","繰り返し") },style=MaterialTheme.typography.titleMedium)
                Column {
                    for(row in 0..1)Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(i in row*4..minOf(6,row*4+3)){
                            val bit=1 shl i
                            val selected=days and bit != 0
                            val colors=MaterialTheme.colorScheme
                            Surface(onClick={days=days xor bit},modifier=Modifier.weight(1f).padding(vertical=3.dp),
                                shape=CircleShape,color=if(selected)colors.primary else colors.surfaceContainerHigh){
                                Box(Modifier.heightIn(min=44.dp),contentAlignment=Alignment.Center){
                                    Text(weekday(i),style=MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                Text(nextWake(minute,days,System.currentTimeMillis()).shortDate(),color=MaterialTheme.colorScheme.primary)
                if(failed)Text(tr("Check alarm access first","アラーム権限を確認してください"),color=MaterialTheme.colorScheme.error)
            }
        },confirmButton={
            MotionButton({
                val rule=WakeRule(minute,days,nextWake(minute,days,System.currentTimeMillis()))
                if(save(if(original!=null)rule.copy(id=original.id) else rule)) close() else failed=true
            }){Text(tr("Save","保存"))}
        },dismissButton={MotionTextButton(close){Text(tr("Cancel","キャンセル"))}})
}

@Composable
private fun RestEditor(entry: RestEntry?, close: ()->Unit, save: (RestEntry?)->Boolean) {
    val c=LocalContext.current
    var end by rememberSaveable { mutableLongStateOf(entry?.end ?: System.currentTimeMillis()) }
    var begin by rememberSaveable { mutableLongStateOf(entry?.start ?: end-8*3600000) }
    var nap by rememberSaveable { mutableStateOf(entry?.nap ?: false) }
    var failed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest=close,title={Text(tr("Sleep record","睡眠記録"))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(deleting) Text(tr("Delete this sleep record?","この睡眠記録を削除しますか？"))
            else {
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(tr("Nap","昼寝"),Modifier.weight(1f))
                    TouchSwitch(nap,{nap=it})
                }
                for(start in listOf(true,false)) {
                    val time=if(start)begin else end
                    val update:(Long)->Unit={if(start)begin=it else end=it}
                    Text(if(start)tr("Bedtime","就寝")else tr("Wake time","起床"),style=MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        MotionTextButton({
                            val d=time.local()
                            DatePickerDialog(c,{_,y,m,day->
                                update(LocalDate.of(y,m+1,day).atTime(d.toLocalTime()).atZone(d.zone).toInstant().toEpochMilli())
                            },d.year,d.monthValue-1,d.dayOfMonth).show()
                        }){Text(time.shortDate())}
                        FilledTonalButton({time.atTime(c,update)}){Text(time.clockLabel())}
                    }
                }
                if(end>begin)Text(sleepLength(end-begin),style=MaterialTheme.typography.headlineSmall)
                if (failed) Text(tr("Choose a past interval of 1 min to 24 h without overlaps.","過去の重複しない1分から24時間の期間を選択してください。"),
                    color=MaterialTheme.colorScheme.error)
                if(entry!=null)MotionTextButton({deleting=true}){Text(tr("Delete","削除"),color=MaterialTheme.colorScheme.error)}
            }
        }
    },confirmButton={
        MotionButton({if(save(if(deleting)null else RestEntry(begin,end,nap)))close() else failed=true}){
            Text(if(deleting)tr("Delete","削除") else tr("Save","保存"))
        }
    },dismissButton={MotionTextButton(close){Text(tr("Cancel","キャンセル"))}})
}

@Composable
private fun SleepWeek(log:SleepLog, today:LocalDate) {
    val colors=MaterialTheme.colorScheme
    val dates=(6 downTo 0).map { today.minusDays(it.toLong()) }
    val longest=dates.maxOf { log.total(it) }.coerceAtLeast(8*3600000L)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
        dates.forEach { day ->
            Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                Column(Modifier.size(16.dp,68.dp).background(colors.onSurface.copy(.055f),CircleShape),
                    verticalArrangement=Arrangement.Bottom){
                    for(nap in listOf(true,false)){
                        val part=log.total(day,nap).toFloat()/longest
                        if(part>0) Box(Modifier.fillMaxWidth().height(68.dp*part)
                            .background(if(nap)colors.tertiary else colors.primary,CircleShape))
                    }
                }
                Text(weekday(day.dayOfWeek.value-1),style=MaterialTheme.typography.labelSmall,modifier=Modifier.padding(top=6.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Text(tr("Night","夜")+"  "+sleepLength(log.total(today,false)),color=colors.primary)
        Text(tr("Nap","昼寝")+"  "+sleepLength(log.total(today,true)),color=colors.tertiary)
    }
}

@Composable
internal fun SleepPanel(close: ()->Unit, morning: ()->Unit) {
    val c=LocalContext.current
    val prefs=remember { WakeBook.prefs(c) }
    val feedback=rememberFeedback()
    var log by remember { mutableStateOf(SleepJournal.read(c)) }
    var book by remember { mutableStateOf(WakeBook.read(c)) }
    var ready by remember { mutableStateOf(WakeBook.ready(c)) }
    var full by remember { mutableStateOf(WakeBook.full(c)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var alarmEdit by remember { mutableStateOf(false) }
    var alarm by remember { mutableStateOf<WakeRule?>(null) }
    var editing by remember { mutableStateOf(false) }
    var entry by remember { mutableStateOf<RestEntry?>(null) }
    var more by rememberSaveable { mutableIntStateOf(5) }
    var error by remember { mutableStateOf(false) }
    var vibrate by remember { mutableStateOf(prefs.getBoolean("vibrate",true)) }
    var deviceTone by remember { mutableStateOf(prefs.getBoolean("deviceTone",false)) }
    fun reload() {
        now=System.currentTimeMillis()
        ready=WakeBook.ready(c)
        full=WakeBook.full(c)
        log=SleepJournal.read(c)
        book=WakeBook.read(c)
    }
    fun change(block:(WakeState)->WakeState):Boolean {
        val ok=WakeBook.edit(c,block)
        reload()
        error=!ok
        feedback.play(if(ok)Cue.Confirm else Cue.Reject)
        return ok
    }
    fun journal(block:(SleepLog)->SleepLog?):Boolean {
        val ok=SleepJournal.update(c,block)
        reload()
        feedback.play(if(ok)Cue.Confirm else Cue.Reject)
        return ok
    }
    val settings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        WakeBook.refresh(c)
        reload()
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){
        WakeBook.refresh(c)
        reload()
    }
    var requested by rememberSaveable { mutableStateOf(false) }
    fun launch(intent:Intent) {
        runCatching { settings.launch(intent) }.onFailure {
            settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+c.packageName)))
        }
    }
    LaunchedEffect(Unit) {
        WakeBook.refresh(c)
        while (true) {
            reload()
            delay(if(book.ringing>0 || book.next in now..now+15000)1000 else 10000)
        }
    }
    val today = now.local().toLocalDate()
    val colors = MaterialTheme.colorScheme
    val active = log.since > 0
    SecretaryPanel(close,title={Text(sleepTitle())},confirmButton={
        MotionIconButton({alarm=null;alarmEdit=true}){Icon(Icons.Outlined.AlarmAdd,tr("Add alarm","アラームを追加"))}
    },text={
        Column(Modifier.fillMaxWidth().animateContentSize(travel()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.fillMaxWidth().lightPool().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(if(active) (if(log.nap)tr("Nap","昼寝") else tr("Night","夜"))+" · "+log.since.clockLabel()
                    else tr("Sleep today","今日の睡眠"),color=colors.onSurfaceVariant)
                Text(sleepLength(if(active)now-log.since else log.total(today)),style=MaterialTheme.typography.displaySmall,
                    fontWeight=FontWeight.Light,modifier=Modifier.padding(vertical=6.dp))
                if(active) {
                    MotionButton({
                        val nap=log.nap
                        if(journal{it.awakened(System.currentTimeMillis())}){
                            change { s->s.copy(rules=s.rules.filterNot{it.nap}) }
                            if(!nap)morning()
                        }
                    },Modifier.fillMaxWidth()){Text(tr("I'm awake","起きました"))}
                    MotionTextButton({
                        journal{it.copy(since=0,nap=false)}
                        change { s->s.copy(rules=s.rules.filterNot{it.nap}) }
                    }){Text(tr("Cancel tracking","計測をやめる"))}
                } else {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        MotionButton({journal{it.copy(since=System.currentTimeMillis(),nap=false)}},Modifier.weight(1f),
                            contentPadding=PaddingValues(8.dp)){Text(tr("Start night","夜の睡眠を開始"))}
                        FilledTonalButton({journal{it.copy(since=System.currentTimeMillis(),nap=true)}},Modifier.weight(1f),
                            contentPadding=PaddingValues(8.dp)){Text(tr("Start nap","昼寝を開始"))}
                    }
                    if(log.wake>0)Text(tr("Wake time","起床")+" · "+log.wake.shortDate()+"  "+log.wake.clockLabel(),
                        style=MaterialTheme.typography.bodySmall,modifier=Modifier.padding(top=6.dp))
                }
                if(book.next>0 && ready)Text(tr("Next alarm","次のアラーム")+" · "+book.next.shortDate()+"  "+book.next.clockLabel(),
                    style=MaterialTheme.typography.labelLarge,modifier=Modifier.padding(top=8.dp))
            }
            Text(tr("Time in bed is an estimate. Correct it in your sleep records.","睡眠は推定です。睡眠記録で調整できます。"),
                style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            if(book.ringing>0) MotionButton({
                c.startActivity(Intent(c,WakeActivity::class.java).setAction(RING))
            }){Text(tr("Open alarm","アラームを開く"))}
            if(book.snooze>0)MotionTextButton({change{it.copy(snooze=0)}}){
                Text(tr("Cancel snooze","スヌーズを解除")+" · "+book.snooze.clockLabel())
            }
            if(book.missed>0)MotionTextButton({change{it.copy(missed=0)}}){
                Text(tr("Missed alarm","停止しなかったアラーム")+" · "+book.missed.shortDate()+" "+book.missed.clockLabel()+"  ×")
            }
            if(!ready || error)Text(tr("Alarms need notifications and exact timing. Check access below.","通知と正確なアラームの権限を確認してください。"),color=colors.error)
            if(!DeviceFeatures.allowed(c)) MotionButton({
                if(Build.VERSION.SDK_INT>=33 && !requested){
                    requested=true
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }else launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
            }){Text(tr("Allow notifications","通知を許可"))}
            else if(WakeBook.channel(c).importance<NotificationManager.IMPORTANCE_HIGH) MotionButton({
                launch(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,WAKE_CHANNEL))
            }){Text(tr("Enable alarm pop-ups","アラーム通知を有効化"))}
            if(Build.VERSION.SDK_INT>=31 && !DeviceFeatures.exact(c)) MotionButton({
                launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)))
            }){Text(tr("Allow exact alarms","正確なアラームを許可"))}
            if(Build.VERSION.SDK_INT>=34 && !full) {
                Text(tr("Without full-screen access, open the alarm from its notification.","全画面表示を許可しない場合は通知から開いてください。"),style=MaterialTheme.typography.bodySmall)
                FilledTonalButton({launch(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+c.packageName)))}){
                    Text(tr("Allow full screen","全画面を許可"))
                }
            }
            if(c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM)==0)
                Text(tr("Alarm volume is muted","アラーム音量はゼロです"),color=colors.error)
            if(active && log.nap && ready) {
                Text(tr("Wake me in","アラームまで"))
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    for(mins in listOf(20,30,60)) FilledTonalButton({
                        val end=System.currentTimeMillis()+mins*60000L
                        val rule=WakeRule(end.local().hour*60+end.local().minute,0,end,nap=true)
                        change { s->s.copy(rules=s.rules.filterNot{it.nap}+rule) }
                    },Modifier.weight(1f),contentPadding=PaddingValues(6.dp)){Text(minutesLabel(mins))}
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(tr("Alarms","アラーム"),style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
                MotionTextButton({alarm=null;alarmEdit=true}){
                    Icon(Icons.Outlined.Add,null)
                    Text(tr("Add alarm","アラームを追加"))
                }
            }
            book.rules.sortedBy{if(it.next==0L)Long.MAX_VALUE else it.next}.forEach{rule->
                key(rule.id) {
                    Row(Modifier.fillMaxWidth().tonalSurface().padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f).clickable(enabled=!rule.nap){alarm=rule;alarmEdit=true}.padding(6.dp)){
                            Text(DailyPlanner.label(rule.minute),style=MaterialTheme.typography.headlineSmall)
                            Text(when {
                                rule.next==book.testAt && rule.next>0 -> tr("Test alarm","アラームテスト")
                                rule.nap -> tr("Nap","昼寝")
                                rule.days==0 -> tr("Once","1回")
                                rule.days==127 -> tr("Every day","毎日")
                                else -> (0..6).filter{rule.days and (1 shl it)!=0}.joinToString(" "){weekday(it)}
                            },style=MaterialTheme.typography.bodySmall)
                        }
                        if(!rule.nap)TouchSwitch(rule.next>0,{on->
                            change { s->s.copy(rules=s.rules.map{if(it.id!=rule.id)it else it.copy(next=if(on)
                                nextWake(it.minute,it.days,System.currentTimeMillis())else 0L)}) }
                        })
                        MotionIconButton({change{s->s.copy(rules=s.rules.filterNot{it.id==rule.id})}}){
                            Icon(Icons.Outlined.DeleteOutline,tr("Delete","削除"))
                        }
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(tr("Vibrate when ringing","アラーム時に振動"),Modifier.weight(1f))
                TouchSwitch(vibrate,{vibrate=it;prefs.edit().putBoolean("vibrate",it).apply()})
            }
            if(Build.VERSION.SDK_INT>=28)Row(verticalAlignment=Alignment.CenterVertically){
                Text(tr("Use phone alarm tone","端末のアラーム音を使用"),Modifier.weight(1f))
                TouchSwitch(deviceTone,{deviceTone=it;prefs.edit().putBoolean("deviceTone",it).apply()})
            }
            FilledTonalButton({
                val end=System.currentTimeMillis()+10000
                val rule=WakeRule(end.local().hour*60+end.local().minute,0,end,nap=true)
                change{s->s.copy(rules=s.rules+rule,testAt=end)}
            },enabled=ready && !active && book.ringing==0L && book.next !in 1..now+30000,modifier=Modifier.fillMaxWidth()){
                Text(tr("Test alarm in 10 seconds","10秒後にテスト"))
            }
            Text(tr("Last 7 days","過去7日間"),style=MaterialTheme.typography.titleLarge)
            SleepWeek(log,today)
            MotionTextButton({entry=null;editing=true}){Text(tr("Add sleep record","睡眠記録を追加"))}
            log.entries.take(more).forEach { session->
                Row(Modifier.fillMaxWidth().clickable{entry=session;editing=true}.padding(vertical=10.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text((if(session.nap)tr("Nap","昼寝")else tr("Night","夜"))+" · "+session.end.shortDate())
                        Text(session.start.clockLabel()+" – "+session.end.clockLabel(),style=MaterialTheme.typography.bodySmall)
                    }
                    Text(sleepLength(session.length))
                    Icon(Icons.Outlined.ChevronRight,null)
                }
            }
            if(log.entries.size>more)MotionTextButton({more+=10}){Text(tr("More","その他"))}
            Spacer(Modifier.height(24.dp))
        }
    })
    if(alarmEdit)AlarmEditor(alarm,{alarmEdit=false}){rule->
        change { s->s.copy(rules=s.rules.filterNot{it.id==rule.id}+rule) }
    }
    if(editing)RestEditor(entry,{editing=false}){value->
        journal { old->if(value==null)old.copy(entries=old.entries.filterNot{it==entry})
            else old.record(value,System.currentTimeMillis(),entry) }
    }
}
