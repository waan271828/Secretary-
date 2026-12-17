package com.secretary.planner

import android.Manifest
import android.app.*
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.widget.RemoteViews
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter

internal object DeviceFeatures{
    private const val QUIET="secretary.quiet"
    private const val RUNNING="secretary.session"
    private const val TASKS="secretary.tasks"
    private const val REMINDERS="secretary.reminders"
    private const val FOCUS="secretary.focus.alarm.v2"
    private const val BRIEFING="secretary.briefing"
    private const val ADAPTIVE="secretary.adaptive"
    fun prefs(c:Context)=c.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE)
    internal fun language(c:Context,en:String,ja:String)=localized(prefs(c).getString("language","en")?:"en",en,ja)
    internal fun title(c:Context,t:Task)=t.title
    private fun manager(c:Context)=c.getSystemService(NotificationManager::class.java)
    fun allowed(c:Context) = manager(c).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT<33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
    fun exact(c:Context)=Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    private fun channels(c:Context){
        manager(c).createNotificationChannel(NotificationChannel(QUIET,"Quiet hours",NotificationManager.IMPORTANCE_LOW))
        manager(c).createNotificationChannel(NotificationChannel(RUNNING,"Active session",NotificationManager.IMPORTANCE_LOW))
        manager(c).createNotificationChannel(NotificationChannel(ADAPTIVE,language(c,"Adaptive suggestions","適応型の提案"),NotificationManager.IMPORTANCE_LOW))
        manager(c).createNotificationChannel(NotificationChannel(BRIEFING,language(c,"Daily briefing","毎日の概要"),NotificationManager.IMPORTANCE_DEFAULT))
        manager(c).createNotificationChannel(NotificationChannel(TASKS,language(c,"Scheduled tasks","予定タスク"),NotificationManager.IMPORTANCE_DEFAULT))
        manager(c).createNotificationChannel(NotificationChannel(REMINDERS,language(c,"Reminders","リマインダー"),NotificationManager.IMPORTANCE_DEFAULT))
        val sound=RingtoneManager.getActualDefaultRingtoneUri(c,RingtoneManager.TYPE_ALARM)?:RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val alarm=NotificationChannel(FOCUS,language(c,"Focus timer alarm","集中タイマーのアラーム"),NotificationManager.IMPORTANCE_HIGH).apply{
            setSound(sound,AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern=longArrayOf(0,300,150,300)
        }
        manager(c).createNotificationChannel(alarm)
    }
    internal fun quiet(hour:Int,start:Int,end:Int)=if(start<=end)hour in start until end else hour>=start||hour<end
    private fun notify(c:Context,id:Int,channel:String,heading:String,body:String,slot:Due?=null){
        if(!allowed(c))return
        channels(c)
        val prefs=prefs(c)
        val silent=channel!=FOCUS && quiet(LocalTime.now().hour,prefs.getInt("quietStart",0),prefs.getInt("quietEnd",0))
        val builder=Notification.Builder(c,if(silent)QUIET else channel).setSmallIcon(R.drawable.ic_notification_task)
            .setCategory(if(channel==FOCUS)Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setContentTitle(heading).setContentText(if(c.privateMode())"Open Secretary" else body).setAutoCancel(true)
            .setContentIntent(screen(c,if(channel==FOCUS)"focus" else if(channel==BRIEFING)"checkin" else "today"))
        if(slot!=null&&!c.privateMode()){
            fun button(op:String,label:String){
                val pi=alarm(c,"task_button",id){
                    data=Uri.parse("secretary://task/$op/${slot.ms}/"+Uri.encode(slot.task.id))
                    putExtra("operation",op);putExtra("id",slot.task.id);putExtra("day",slot.day.toString())
                    putExtra("time",slot.task.time.toString());putExtra("notice",id)
                }
                builder.addAction(Notification.Action.Builder(null,label,pi).build())
            }
            button("complete",language(c,"Done","完了"))
            if(!slot.task.reminder)button("focus",language(c,"Start","開始"))
            button("postpone","+15 min")
        }
        manager(c).notify(id,builder.build())
    }
    fun session(c:Context,t:FocusTimer){
        if(!allowed(c))return
        if(!t.running&&t.remaining==t.duration){manager(c).cancel(109);return}
        channels(c)
        val b=Notification.Builder(c,RUNNING).setSmallIcon(R.drawable.ic_notification_task)
            .setOnlyAlertOnce(true).setOngoing(true).setContentIntent(screen(c,"focus"))
            .setContentTitle(if(t.phase==Phase.FOCUS)"Focus" else "Break")
        if(t.running)b.setWhen(t.end).setUsesChronometer(true).setChronometerCountDown(true)
        else b.setContentText("Paused · %02d:%02d".format(t.remaining/60,t.remaining%60))
        if(!c.privateMode())for(op in listOf(if(t.running)"Pause" else "Resume","Finish")){
            val action=alarm(c,"session_button",op.hashCode()){
                putExtra("operation",op);putExtra("end",t.end);putExtra("phase",t.phase.name)
            }
            b.addAction(Notification.Action.Builder(null,op,action).build())
        }
        manager(c).notify(109,b.build())
    }
    fun adaptiveAlert(c:Context,reason:String,count:Int){
        val body=when(reason){
            "deadline"->"$count "+language(c,"unfinished tasks due by tomorrow. Review your plan.","件の明日までの未完了タスク。計画を確認しましょう。")
            "recovery"->language(c,"Recorded workload is high. Consider a recovery break.","記録負荷が高くなっています。休憩を検討しましょう。")
            else->language(c,"Update today's check-in to refine your plan.","今日の振り返りを更新しましょう。")
        }
        notify(c,108,ADAPTIVE,language(c,"Secretary suggestion","Secretaryの提案"),body)
    }
    fun testAlarm(c:Context){notify(c,104,FOCUS,language(c,"Test alarm","アラームテスト"),language(c,"Focus timer sound","集中タイマーの音"))}
    fun alarmSettings(c:Context){
        channels(c)
        c.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName).putExtra(Settings.EXTRA_CHANNEL_ID,FOCUS))
    }
    private fun alarm(c:Context,action:String,code:Int,extras:Intent.()->Unit={}):PendingIntent=PendingIntent.getBroadcast(c,code,Intent(c,ReminderReceiver::class.java).setAction(action).apply(extras),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun schedule(c:Context,whenMs:Long,p:PendingIntent){
        val am=c.getSystemService(AlarmManager::class.java)
        am.cancel(p)
        if(whenMs<=0)return
        try{if(exact(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)}
        catch(e:SecurityException){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,whenMs,p)}
    }
    internal data class Due(val task:Task,val day:LocalDate,val ms:Long) {
        val key get() = "$ms:${task.id}"
    }
    internal fun due(state:State,now:Long,zone:ZoneId=ZoneId.systemDefault()):List<Due>{
        val today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start=Instant.ofEpochMilli(now - 3_600_000L).atZone(zone).toLocalDate()
        return (if(start < today) -1L..1L else 0L..1L).flatMap{offset->
            val day=today.plusDays(offset)
            tasksOn(state.tasks,day).filter{!it.isDone(day)&&it.time!=null}.map{Due(it,day,day.atTime(it.time!!).atZone(zone).toInstant().toEpochMilli())}
        }
    }
    // A refresh can replace an inexact alarm while Android is delaying delivery.
    // Keep unsent slots eligible for the same one-hour window as the receiver.
    internal fun nextAlarm(slots:List<Due>, now:Long, delivered:Set<String>, tomorrow:Long):Long {
        val next = slots.asSequence()
            .filter { it.ms >= now - 3_600_000L && it.key !in delivered }
            .minOfOrNull { it.ms } ?: return tomorrow
        return maxOf(now + 100L, next)
    }

    fun refresh(c:Context,state:State){
        // A launcher failure must not prevent scheduling reminders.
        try { refreshWidget(c,state) } catch (e:RuntimeException) {
            android.util.Log.w("Secretary","Could not refresh widgets",e)
        }
        scheduleBriefing(c)
        AdaptiveAlerts.schedule(c)
        val pending=alarm(c,"task",101)
        if(!prefs(c).getBoolean("taskReminders",false)||!allowed(c)){schedule(c,0,pending);return}
        val now=System.currentTimeMillis()
        val delivered=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
            .getStringSet("deliveredSlots",emptySet()).orEmpty()
        val tomorrow=LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        schedule(c,nextAlarm(due(state,now),now,delivered,tomorrow),pending)
    }
    @Synchronized fun deliverTasks(c:Context,state:State){
        if(!prefs(c).getBoolean("taskReminders",false))return
        val now=System.currentTimeMillis()
        val sent=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
        // Identify the actual time slot so a postponed reminder can ring again.
        val previous = sent.getStringSet("deliveredSlots", emptySet()).orEmpty()
            .filter { (it.substringBefore(':').toLongOrNull() ?: 0L) >= now - 3_600_000L }.toSet()
        val candidates=due(state,now).filter{it.ms in (now-3_600_000L)..now && it.key !in previous}
        if(candidates.isNotEmpty()&&allowed(c)){
            candidates.groupBy{it.task.reminder}.forEach{(reminder,items)->
                val names=items.map{title(c,it.task)}
                notify(c,if(reminder)105 else 101,if(reminder)REMINDERS else TASKS,if(reminder)language(c,"Reminder","リマインダー")else language(c,"Scheduled tasks","予定タスク"),names.take(3).joinToString(" · ")+(if(names.size>3)" +"+(names.size-3) else ""),items.singleOrNull())
            }
            sent.edit().putStringSet("deliveredSlots",previous+candidates.map{it.key}).apply()
        }
        refresh(c,state)
    }
    fun scheduleBriefing(c:Context){
        val p=alarm(c,"briefing",106)
        if((!prefs(c).getBoolean("proactiveBriefing",false)&&!prefs(c).getBoolean("morningRoutine",true))||!allowed(c)){schedule(c,0,p);return}
        val now=ZonedDateTime.now()
        val hour=prefs(c).getInt("proactiveBriefingHour",8).coerceIn(6,12)
        val today=now.toLocalDate().atTime(hour,0).atZone(now.zone)
        val sent=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
            .getString("briefingDay","")==now.toLocalDate().toString()
        val next=when {
            sent -> today.plusDays(1)
            today.isAfter(now) -> today
            now.hour < hour+3 -> now.plusSeconds(1)
            else -> today.plusDays(1)
        }
        schedule(c,next.toInstant().toEpochMilli(),p)
    }
    @Synchronized fun deliverBriefing(c:Context,state:State){
        if((!prefs(c).getBoolean("proactiveBriefing",false)&&!prefs(c).getBoolean("morningRoutine",true))||!allowed(c)){scheduleBriefing(c);return}
        val day=LocalDate.now()
        val sent=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
        val hour=prefs(c).getInt("proactiveBriefingHour",8).coerceIn(6,12)
        val currentHour=LocalTime.now().hour
        if(currentHour in hour until hour+3&&sent.getString("briefingDay","")!=day.toString()){
            val pending=tasksOn(state.tasks,day).count{!it.reminder&&it.area!=Area.REST&&!it.isDone(day)}
            val overdue=state.tasks.count{!it.reminder&&it.area!=Area.REST&&it.overdueOn(day)!=null}
            sent.edit().putString("briefingDay",day.toString()).apply()
            if(prefs(c).getBoolean("proactiveBriefing",false)||prefs(c).getString("morningReviewed","")!=day.toString()||state.checkins.none{it.date==day})notify(c,106,BRIEFING,language(c,"Daily routine","毎日のルーティン"),"$pending "+language(c,"tasks today","今日の予定")+" · $overdue "+language(c,"overdue","期限超過"))
        }
        scheduleBriefing(c)
    }
    fun scheduleFocus(c:Context,end:Long){
        val p=alarm(c,"focus",102){putExtra("end",end)}
        schedule(c,if(end>0)maxOf(System.currentTimeMillis()+100,end)else 0,p)
    }
    @Synchronized fun focusFinished(c:Context,end:Long,phase:String){
        if(end<=0||!prefs(c).getBoolean("focusAlerts",true)||!allowed(c))return
        val p=c.getSharedPreferences("secretary-reminders",Context.MODE_PRIVATE)
        if(p.getLong("focusEnd",0)==end)return
        p.edit().putLong("focusEnd",end).apply()
        notify(c,102,FOCUS,language(c,"Timer finished","タイマー終了"),if(phase=="FOCUS")language(c,"Time for a break.","休憩しましょう。")else language(c,"Ready to focus again.","集中を再開しましょう。"))
    }
    internal fun screen(c:Context,route:String):PendingIntent=PendingIntent.getActivity(c,route.hashCode(),Intent(c,MainActivity::class.java).setData(Uri.parse("secretary://screen/"+route)).putExtra("secretary_screen",route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun refreshWidget(c:Context,state:State,ids:IntArray?=null){
        SecretaryWidgets.refresh(c,state)
        val manager=AppWidgetManager.getInstance(c)
        val widgets=ids?:manager.getAppWidgetIds(ComponentName(c,TodayWidget::class.java))
        if(widgets.isEmpty())return
        val day=LocalDate.now()
        val tasks=tasksOn(state.tasks,day)
        val done=tasks.count{it.isDone(day)}
        for(widget in widgets){
            val views=RemoteViews(c.packageName,R.layout.today_widget)
            SecretaryWidgets.styleToday(c,views)
            views.setTextViewText(R.id.widget_title,language(c,"Today","今日"))
            views.setTextViewText(R.id.widget_count,"$done/${tasks.size}")
            views.setProgressBar(R.id.widget_progress,maxOf(1,tasks.size),done,false)
            views.setOnClickPendingIntent(R.id.widget_title,screen(c,"today"))
            views.setOnClickPendingIntent(R.id.widget_add,screen(c,"add"))
            views.setOnClickPendingIntent(R.id.widget_focus,screen(c,"focus"))
            views.setOnClickPendingIntent(R.id.widget_ai,screen(c,"ai"))
            views.setOnClickPendingIntent(R.id.widget_checkin,screen(c,"checkin"))
            views.setContentDescription(R.id.widget_checkin,language(c,"Daily check-in","今日の振り返り"))
            views.setOnClickPendingIntent(R.id.widget_sync,alarm(c,"widget_refresh",105))
            views.setContentDescription(R.id.widget_add,language(c,"Add task","タスクを追加"))
            views.setContentDescription(R.id.widget_focus,language(c,"Focus timer","集中タイマー"))
            views.setContentDescription(R.id.widget_ai,language(c,"Secretary AI","Secretary AI"))
            views.setContentDescription(R.id.widget_sync,language(c,"Refresh and sync","更新・同期"))
            val adapter=Intent(c,WidgetTasksService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widget).setData(Uri.parse("secretary://widget/"+widget))
            views.setViewVisibility(R.id.widget_rows,if(c.privateMode())android.view.View.GONE else android.view.View.VISIBLE)
            views.setRemoteAdapter(R.id.widget_rows,adapter)
            views.setEmptyView(R.id.widget_rows,R.id.widget_empty)
            views.setTextViewText(R.id.widget_empty,if(c.privateMode())"Open Secretary" else language(c,"All done for today","今日のタスクは完了しました"))
            // The collection template must be mutable for row fill-in extras. It targets
            // only the private receiver and fixes the action, not an external component.
            val template=Intent(c,ReminderReceiver::class.java).setAction("widget_row").setData(Uri.parse("secretary://widget-action/"+widget))
            views.setPendingIntentTemplate(R.id.widget_rows,PendingIntent.getBroadcast(c,widget,template,PendingIntent.FLAG_UPDATE_CURRENT or if(Build.VERSION.SDK_INT>=31)PendingIntent.FLAG_MUTABLE else 0))
            manager.updateAppWidget(widget,views)
        }
        manager.notifyAppWidgetViewDataChanged(widgets,R.id.widget_rows)
    }
}
class ReminderReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        if(c.privateMode() && intent.action in setOf("widget_row","complete","task_button","session_button","widget_timer"))return
        if(intent.action=="session_button"){
            val timer=if(AppPresence.active)AppPresence.timer?.get()?:return else FocusTimer(c)
            if(timer.end!=intent.getLongExtra("end",-1)||timer.phase.name!=intent.getStringExtra("phase"))return
            when(intent.getStringExtra("operation")){
                "Pause"->if(timer.running)timer.startPause()
                "Resume"->if(!timer.running&&timer.remaining!=timer.duration)timer.startPause()
                "Finish"->timer.finishEarly()
            }
            return
        }
        if(intent.action=="task_button"&&AppPresence.active){
            if(AppPresence.action?.invoke(intent)==true)c.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra("notice",0))
            return
        }
        if(intent.action=="widget_timer"){SecretaryWidgets.timerAction(c,intent.getStringExtra("operation").orEmpty());return}
        if(intent.action=="focus"){
            val p=c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
            val end=intent.getLongExtra("end",0)
            if(end>0&&p.getLong("end",0)==end&&end<=System.currentTimeMillis()){
                synchronized(AppPresence.lock){if(!AppPresence.active)FocusTimer(c).tick()else DeviceFeatures.focusFinished(c,end,p.getString("phase","FOCUS")?:"FOCUS")}
            }
            return
        }
        val pending=goAsync()
        Thread{
            try{
                val store=Store(c);val state=store.load()
                if(intent.action=="task")DeviceFeatures.deliverTasks(c,state)
                if(intent.action=="briefing")DeviceFeatures.deliverBriefing(c,state)
                if(intent.action=="widget_refresh"){
                    DeviceFeatures.refreshWidget(c,state)
                    val configured=SheetsConnection(c).configured
                    if(configured)BackgroundSync.requestNow(c)
                    android.os.Handler(android.os.Looper.getMainLooper()).post{
                        android.widget.Toast.makeText(c,if(configured)DeviceFeatures.language(c,"Sync requested","同期を要求しました")else DeviceFeatures.language(c,"Widget refreshed","ウィジェットを更新しました"),android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                if(intent.action in setOf("complete","widget_row","task_button")){
                    val day=runCatching{LocalDate.parse(intent.getStringExtra("day"))}.getOrNull()
                    val id=intent.getStringExtra("id")
                    val task=state.tasks.find{it.id==id&&it.isActionable()}
                    val operation=if(intent.action=="complete")"complete" else intent.getStringExtra("operation")
                    val notice=intent.action=="task_button"
                    if(day!=null && (day==LocalDate.now()||notice) && task!=null && task.occurs(day)&&!task.isDone(day)
                        && (!notice || task.time?.toString()==intent.getStringExtra("time"))){
                        fun dismiss(){if(notice)c.getSystemService(NotificationManager::class.java).cancel(intent.getIntExtra("notice",0))}
                        if(operation=="focus"){
                            val latch=java.util.concurrent.CountDownLatch(1)
                            android.os.Handler(android.os.Looper.getMainLooper()).post{
                                try{
                                    val started=synchronized(AppPresence.lock){!task.reminder&&!AppPresence.active&&FocusTimer(c).startForTask(task.id,task.categoryKey())
                                    }
                                    if(started){dismiss()}
                                    android.widget.Toast.makeText(c,if(started)DeviceFeatures.language(c,"Focus started","集中を開始")else DeviceFeatures.language(c,"Open Secretary to manage the current timer","Secretaryでタイマーを管理してください"),android.widget.Toast.LENGTH_SHORT).show()
                                }finally{latch.countDown()}
                            }
                            latch.await(2,java.util.concurrent.TimeUnit.SECONDS)
                        }else if(operation=="complete"||operation=="postpone"){
                            val changes=if(operation=="complete")listOf(task.toggle(day))
                                else if(notice)task.postpone(day,LocalDateTime.now().plusMinutes(15))
                                else listOfNotNull(widgetPostpone(task,day,LocalDateTime.now()))
                            if(changes.isNotEmpty() && changes!=listOf(task)){
                                val next=state.replaceScheduledTask(task,changes)
                                val tracked=if(SheetsConnection(c).configured)TwoWaySync.track(state,next)else next
                                val saved = store.updateInactive(state,tracked)
                                if(saved != null){dismiss();DeviceFeatures.refresh(c,saved);BackgroundSync.schedule(c,immediate=true)}
                                else android.os.Handler(android.os.Looper.getMainLooper()).post{android.widget.Toast.makeText(c,DeviceFeatures.language(c,"Task changed; refresh and try again","タスクが変更されました。更新して再試行してください"),android.widget.Toast.LENGTH_SHORT).show()}
                            }
                        }
                    }
                }
            }catch(e:Exception){
                android.util.Log.w("Secretary", "Could not complete reminder or widget action", e)
            }finally{pending.finish()}
        }.start()
    }
}
class DeviceEventReceiver:BroadcastReceiver(){
    override fun onReceive(c:Context,intent:Intent){
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> Unit
            else -> return
        }
        val p=goAsync()
        Thread{try{runCatching{DeviceFeatures.refresh(c,Store(c).load())};DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0));BackgroundSync.schedule(c)}finally{p.finish()}}.start()
    }
}
class TodayWidget:AppWidgetProvider(){
    override fun onAppWidgetOptionsChanged(c:Context,manager:AppWidgetManager,id:Int,newOptions:Bundle){onUpdate(c,manager,intArrayOf(id))}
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
    var exact by remember { mutableStateOf(DeviceFeatures.exact(c)) }
    var requested by remember { mutableStateOf(false) }
    fun refreshPermissions() {
        permission = DeviceFeatures.allowed(c)
        exact = DeviceFeatures.exact(c)
        changed()
        DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0))
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshPermissions() }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        requested = true
        refreshPermissions()
    }
    fun save(){p.edit().putBoolean("taskReminders",task).putBoolean("focusAlerts",focus).putBoolean("backgroundSync",bg).apply();changed();DeviceFeatures.scheduleFocus(c,c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getLong("end",0))}
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Android integration","Android連携"))},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if (!permission) MotionButton(onClick={
                if (Build.VERSION.SDK_INT >= 33 && !requested) request.launch(Manifest.permission.POST_NOTIFICATIONS)
                else runCatching {
                    settings.launch(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
                }
            }){Text(tr("Allow notifications","通知を許可"))}
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Task & reminder notifications","タスク・リマインダー通知"),Modifier.weight(1f));Switch(task,{task=it;save()})}
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Focus timer alarm","集中タイマーアラーム"),Modifier.weight(1f));Switch(focus,{focus=it;save()})}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                GlassTonalButton(onClick={DeviceFeatures.testAlarm(c)},enabled=permission,modifier=Modifier.weight(1f)){Text(tr("Test sound","音のテスト"))}
                GlassTonalButton(onClick={DeviceFeatures.alarmSettings(c)},modifier=Modifier.weight(1f)){Text(tr("Sound settings","音の設定"))}
            }
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Background sync","バックグラウンド同期"),Modifier.weight(1f));Switch(bg,{bg=it;save()})}
            Text(tr("Background sync is approximate (15 minutes or longer). Exact alarms require Android permission; without it alerts may be delayed.","バックグラウンド同期は約15分以上の間隔です。正確な通知には権限が必要です。"),style=MaterialTheme.typography.bodySmall)
            if(Build.VERSION.SDK_INT>=31&&!exact)GlassTonalButton(onClick={runCatching{settings.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName)))}}){Text(tr("Allow exact alarms","正確なアラームを許可"))}
            HourSettings(c,"quietStart","quietEnd","Quiet hours",0,0)
            Text(tr("Home screen widgets","ホーム画面のウィジェット"),style=MaterialTheme.typography.titleMedium)
            SecretaryWidgets.PinControls(c)
            Text(tr("Or add Secretary from your launcher widget picker.","ホーム画面のウィジェット一覧からも追加できます。"),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={MotionTextButton(onClick=dismiss){Text(tr("Close","閉じる"))}})
}
