package com.secretary.planner

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter

internal object DeviceFeatures{
    private const val TASKS="secretary.tasks"
    private const val FOCUS="secretary.focus"
    fun prefs(c:Context)=c.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE)
    private fun language(c:Context,en:String,ja:String)=if(prefs(c).getString("language","en")=="ja")ja else en
    private fun title(c:Context,t:Task)=if(prefs(c).getString("language","en")=="en"&&t.english.isNotBlank())t.english else t.title
    private fun manager(c:Context)=c.getSystemService(NotificationManager::class.java)
    fun allowed(c:Context)=Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED
    fun exact(c:Context)=Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun open(c:Context)=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun notify(c:Context,id:Int,channel:String,heading:String,body:String){
        if(!allowed(c)||!manager(c).areNotificationsEnabled())return
        manager(c).createNotificationChannel(NotificationChannel(TASKS,language(c,"Task reminders","タスク通知"),NotificationManager.IMPORTANCE_DEFAULT))
        manager(c).createNotificationChannel(NotificationChannel(FOCUS,language(c,"Focus timer","集中タイマー"),NotificationManager.IMPORTANCE_HIGH))
        manager(c).notify(id,Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(heading).setContentText(body).setAutoCancel(true).setContentIntent(open(c)).build())
    }
    private fun alarm(c:Context,action:String,code:Int,extras:Intent.()->Unit={}):PendingIntent=PendingIntent.getBroadcast(c,code,Intent(c,ReminderReceiver::class.java).setAction(action).apply(extras),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun schedule(c:Context,whenMs:Long,p:PendingIntent){
        val am=c.getSystemService(AlarmManager::class.java)
        am.cancel(p)
        if(whenMs<=0)return
        try{if(exact(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)}
        catch(e:SecurityException){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)}
    }
    private data class Due(val task:Task,val day:LocalDate,val ms:Long)
    private fun due(state:State,now:Long):List<Due>{
        val zone=ZoneId.systemDefault();val today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return (0L..1L).flatMap{offset->
            val day=today.plusDays(offset)
            tasksOn(state.tasks,day).filter{!it.isDone(day)&&it.time!=null}.map{Due(it,day,day.atTime(it.time!!).atZone(zone).toInstant().toEpochMilli())}
        }
    }
    fun refresh(c:Context,state:State){
        refreshWidget(c,state)
        val pending=alarm(c,"task",101)
        if(!prefs(c).getBoolean("taskReminders",false)||!allowed(c)){schedule(c,0,pending);return}
        val now=System.currentTimeMillis()
        val next=due(state,now).filter{it.ms>now}.minOfOrNull{it.ms}
        val tomorrow=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        schedule(c,next?:tomorrow,pending)
    }
    fun deliverTasks(c:Context,state:State){
        if(!prefs(c).getBoolean("taskReminders",false))return
        val now=System.currentTimeMillis()
        val sent=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
        val day=LocalDate.now().toString()
        val previous=if(sent.getString("day","")==day)sent.getStringSet("sent",emptySet()).orEmpty() else emptySet()
        val candidates=due(state,now).filter{it.ms in (now-60*60*1000)..now&&it.task.id !in previous}
        if(candidates.isNotEmpty()&&allowed(c)){
            val names=candidates.map{title(c,it.task)}
            notify(c,101,TASKS,language(c,"Scheduled tasks","予定タスク"),names.take(3).joinToString(" · ")+(if(names.size>3)" +"+(names.size-3) else ""))
            sent.edit().putString("day",day).putStringSet("sent",previous+candidates.map{it.task.id}).apply()
        }
        refresh(c,state)
    }
    fun scheduleFocus(c:Context,end:Long){
        val p=alarm(c,"focus",102){putExtra("end",end)}
        schedule(c,if(prefs(c).getBoolean("focusAlerts",true)&&allowed(c)&&end>0)maxOf(System.currentTimeMillis()+100,end)else 0,p)
    }
    fun focusFinished(c:Context,end:Long,phase:String){
        if(end<=0||!prefs(c).getBoolean("focusAlerts",true)||!allowed(c))return
        val p=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
        if(p.getLong("focusEnd",0)==end)return
        p.edit().putLong("focusEnd",end).apply()
        notify(c,102,FOCUS,language(c,"Timer finished","タイマー終了"),if(phase=="FOCUS")language(c,"Time for a break.","休憩しましょう。")else language(c,"Ready to focus again.","集中を再開しましょう。"))
    }
    fun refreshWidget(c:Context,state:State,ids:IntArray?=null){
        val manager=AppWidgetManager.getInstance(c)
        val widgets=ids?:manager.getAppWidgetIds(ComponentName(c,TodayWidget::class.java))
        if(widgets.isEmpty())return
        val day=LocalDate.now()
        val tasks=tasksOn(state.tasks,day)
        val remaining=tasks.filterNot{it.isDone(day)}
        val views=RemoteViews(c.packageName,R.layout.today_widget)
        views.setTextViewText(R.id.widget_title,language(c,"Today","今日")+"  "+tasks.count{it.isDone(day)}+"/"+tasks.size)
        views.setTextViewText(R.id.widget_tasks,remaining.take(3).joinToString("\n"){(it.time?.format(DateTimeFormatter.ofPattern("HH:mm"))?.plus("  ")?:"")+title(c,it)}.ifBlank{language(c,"No pending tasks","未完了のタスクはありません")})
        views.setOnClickPendingIntent(R.id.widget_root,open(c))
        val first=remaining.firstOrNull()
        views.setViewVisibility(R.id.widget_done,if(first==null)android.view.View.GONE else android.view.View.VISIBLE)
        if(first!=null){
            views.setTextViewText(R.id.widget_done,language(c,"Complete first task","最初のタスクを完了"))
            val p=alarm(c,"complete",103){putExtra("id",first.id);putExtra("day",day.toString())}
            views.setOnClickPendingIntent(R.id.widget_done,p)
        }
        manager.updateAppWidget(widgets,views)
    }
}
class ReminderReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        if(intent.action=="focus"){
            val p=c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
            val end=intent.getLongExtra("end",0)
            if(end>0&&p.getLong("end",0)==end&&end<=System.currentTimeMillis())DeviceFeatures.focusFinished(c,end,p.getString("phase","FOCUS")?:"FOCUS")
            return
        }
        val pending=goAsync()
        Thread{
            try{
                val store=Store(c);val state=store.load()
                if(intent.action=="task")DeviceFeatures.deliverTasks(c,state)
                if(intent.action=="complete"){
                    val day=runCatching{LocalDate.parse(intent.getStringExtra("day"))}.getOrNull()
                    val id=intent.getStringExtra("id")
                    val task=state.tasks.find{it.id==id&&it.isActionable()}
                    if(day==LocalDate.now()&&task!=null&&task.occurs(day)&&!task.isDone(day)){
                        val next=state.copy(tasks=state.tasks.map{if(it.id==task.id)task.toggle(day)else it})
                        val tracked=if(SheetsConnection(c).configured)TwoWaySync.track(state,next)else next
                        if(store.updateInactive(state,tracked)){DeviceFeatures.refresh(c,tracked);BackgroundSync.schedule(c,immediate=true)}
                    }
                }
            }finally{pending.finish()}
        }.start()
    }
}
class DeviceEventReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        val p=goAsync()
        Thread{try{runCatching{DeviceFeatures.refresh(c,Store(c).load())};DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0));BackgroundSync.schedule(c)}finally{p.finish()}}.start()
    }
}
class TodayWidget:AppWidgetProvider(){
    override fun onUpdate(c:Context,manager:AppWidgetManager,ids:IntArray){
        val p=goAsync()
        Thread{try{runCatching{DeviceFeatures.refreshWidget(c,Store(c).load(),ids)}}finally{p.finish()}}.start()
    }
}
@Composable internal fun AndroidControls(c:Context,dismiss:()->Unit,changed:()->Unit){
    val p=remember{DeviceFeatures.prefs(c)}
    var task by remember{mutableStateOf(p.getBoolean("taskReminders",false))}
    var focus by remember{mutableStateOf(p.getBoolean("focusAlerts",true))}
    var bg by remember{mutableStateOf(p.getBoolean("backgroundSync",false))}
    var permission by remember{mutableStateOf(DeviceFeatures.allowed(c))}
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){permission=it;changed();DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0))}
    fun save(){p.edit().putBoolean("taskReminders",task).putBoolean("focusAlerts",focus).putBoolean("backgroundSync",bg).apply();changed();DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0))}
    AlertDialog(onDismissRequest=dismiss,title={Text(tr("Android integration","Android連携"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(!permission&&Build.VERSION.SDK_INT>=33)Button(onClick={request.launch(Manifest.permission.POST_NOTIFICATIONS)}){Text(tr("Allow notifications","通知を許可"))}
            Row{Text(tr("Task reminders","タスク通知"),Modifier.weight(1f));Switch(task,{task=it;save()})}
            Row{Text(tr("Focus timer alerts","集中タイマー通知"),Modifier.weight(1f));Switch(focus,{focus=it;save()})}
            Row{Text(tr("Background sync","バックグラウンド同期"),Modifier.weight(1f));Switch(bg,{bg=it;save()})}
            Text(tr("Background sync is approximate (15 minutes or longer). Exact alarms require Android permission; without it alerts may be delayed.","バックグラウンド同期は約15分以上の間隔です。正確な通知には権限が必要です。"),style=MaterialTheme.typography.bodySmall)
            if(Build.VERSION.SDK_INT>=31&&!DeviceFeatures.exact(c))OutlinedButton(onClick={runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)))}}){Text(tr("Allow exact alarms","正確なアラームを許可"))}
            OutlinedButton(onClick={val manager=AppWidgetManager.getInstance(c);if(manager.isRequestPinAppWidgetSupported)manager.requestPinAppWidget(ComponentName(c,TodayWidget::class.java),null,null)},enabled=AppWidgetManager.getInstance(c).isRequestPinAppWidgetSupported){Text(tr("Add Today widget","今日のウィジェットを追加"))}
            Text(tr("Or add Secretary from your launcher widget picker.","ホーム画面のウィジェット一覧からも追加できます。"),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=dismiss){Text(tr("Close","閉じる"))}})
}
