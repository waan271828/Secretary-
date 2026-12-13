package com.secretary.planner
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

internal object SecretaryWidgets{
    private data class Palette(val dark:Boolean,val text:Int,val secondary:Int,val accent:Int){
        val panel get()=if(dark)R.drawable.widget_background_dark else R.drawable.widget_background
        val tile get()=if(dark)R.drawable.widget_action_dark else R.drawable.widget_action_background
    }
    private fun palette(c:Context):Palette{
        val p=DeviceFeatures.prefs(c)
        val dark=when(p.getString("theme","system")){"dark"->true;"light"->false;else->(c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES}
        val dynamic=p.getBoolean("dynamic",true)&&android.os.Build.VERSION.SDK_INT>=31
        val accent=if(dynamic)c.getColor(if(dark)android.R.color.system_accent1_200 else android.R.color.system_accent1_600)else when(p.getString("accent","blue")){
            "violet"->if(dark)0xFFBE91FF.toInt()else 0xFF7831D5.toInt()
            "teal"->if(dark)0xFF38E4CA.toInt()else 0xFF007E78.toInt()
            "rose"->if(dark)0xFFFFA34D.toInt()else 0xFFC43B35.toInt()
            "graphite"->if(dark)0xFFE0E0E0.toInt()else 0xFF454545.toInt()
            else->if(dark)0xFF8DBBFF.toInt()else 0xFF004DEB.toInt()
        }
        return Palette(dark,if(dark)0xFFF4F7FF.toInt()else 0xFF172238.toInt(),if(dark)0xFFBBC8E0.toInt()else 0xFF54627B.toInt(),accent)
    }
    private fun tint(v:RemoteViews,id:Int,color:Int){v.setInt(id,"setColorFilter",color)}
    fun styleToday(c:Context,v:RemoteViews){
        val p=palette(c)
        v.setInt(R.id.widget_root,"setBackgroundResource",p.panel)
        v.setInt(R.id.widget_actions,"setBackgroundResource",p.tile)
        v.setTextColor(R.id.widget_title,p.text);v.setTextColor(R.id.widget_count,p.accent);v.setTextColor(R.id.widget_empty,p.secondary)
        listOf(R.id.widget_add,R.id.widget_focus,R.id.widget_ai,R.id.widget_sync,R.id.widget_checkin).forEach{tint(v,it,p.accent)}
    }
    fun styleRow(c:Context,v:RemoteViews){
        val p=palette(c)
        v.setInt(R.id.widget_row_root,"setBackgroundResource",p.tile)
        v.setTextColor(R.id.widget_task_name,p.text);v.setTextColor(R.id.widget_task_time,p.secondary)
        listOf(R.id.widget_check,R.id.widget_task_focus,R.id.widget_postpone).forEach{tint(v,it,p.accent)}
    }
    private fun action(c:Context,op:String)=PendingIntent.getBroadcast(c,("timer:"+op).hashCode(),Intent(c,ReminderReceiver::class.java).setAction("widget_timer").putExtra("operation",op),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun refreshTimer(c:Context){
        val manager=AppWidgetManager.getInstance(c)
        val ids=manager.getAppWidgetIds(ComponentName(c,PomodoroWidget::class.java))
        if(ids.isEmpty())return
        val p=palette(c);val timer=c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
        val phase=timer.getString("phase","FOCUS")
        val duration=when(phase){"SHORT"->timer.getInt("short",5);"LONG"->timer.getInt("long",15);else->timer.getInt("focus",25)}*60L
        val end=timer.getLong("end",0)
        val left=if(end>0)((end-System.currentTimeMillis()+999)/1000).coerceAtLeast(0)else timer.getLong("remaining",duration).coerceAtLeast(0)
        val running=end>System.currentTimeMillis()
        val blocked=c.getSharedPreferences("secretary-open-focus",Context.MODE_PRIVATE).getString("task","").orEmpty().isNotBlank()||c.getSharedPreferences("secretary-day-focus",Context.MODE_PRIVATE).getBoolean("enabled:"+LocalDate.now(),false)
        val v=RemoteViews(c.packageName,R.layout.pomodoro_widget)
        v.setInt(R.id.mini_root,"setBackgroundResource",p.panel);v.setInt(R.id.mini_play,"setBackgroundResource",p.tile)
        v.setTextColor(R.id.mini_title,p.secondary);v.setTextColor(R.id.mini_time,p.text);v.setTextColor(R.id.mini_clock,p.text)
        v.setTextViewText(R.id.mini_title,if(blocked&&!running&&left==duration)DeviceFeatures.language(c,"Day focus active","一日集中が有効")else if(phase=="FOCUS")DeviceFeatures.language(c,"Focus","集中")else DeviceFeatures.language(c,"Rest","休憩"))
        v.setViewVisibility(R.id.mini_clock,if(running)View.VISIBLE else View.GONE);v.setViewVisibility(R.id.mini_time,if(running)View.GONE else View.VISIBLE)
        v.setChronometerCountDown(R.id.mini_clock,true);v.setChronometer(R.id.mini_clock,SystemClock.elapsedRealtime()+left*1000,null,running)
        v.setTextViewText(R.id.mini_time,String.format(Locale.ROOT,"%02d:%02d",left/60,left%60))
        v.setImageViewResource(R.id.mini_play,if(running)R.drawable.widget_pause else R.drawable.widget_play)
        v.setContentDescription(R.id.mini_play,if(running)DeviceFeatures.language(c,"Pause","一時停止") else DeviceFeatures.language(c,"Start","開始"))
        v.setContentDescription(R.id.mini_reset,DeviceFeatures.language(c,"Reset","リセット"))
        v.setContentDescription(R.id.mini_next,DeviceFeatures.language(c,"Skip phase","フェーズをスキップ"))
        listOf(R.id.mini_play,R.id.mini_reset,R.id.mini_next).forEach{tint(v,it,p.accent)}
        v.setOnClickPendingIntent(R.id.mini_root,DeviceFeatures.screen(c,"focus"))
        v.setOnClickPendingIntent(R.id.mini_play,action(c,"toggle"));v.setOnClickPendingIntent(R.id.mini_reset,action(c,"reset"));v.setOnClickPendingIntent(R.id.mini_next,action(c,"next"))
        manager.updateAppWidget(ids,v)
    }
    fun timerAction(c:Context,op:String){
        synchronized(AppPresence.lock){
            if(AppPresence.active){Toast.makeText(c,DeviceFeatures.language(c,"Manage the timer in Secretary while it is open.","Secretaryでタイマーを操作してください。"),Toast.LENGTH_SHORT).show();return}
            val timer=FocusTimer(c);timer.tick()
            val blocked=DayFocus(c).enabled(LocalDate.now())||c.getSharedPreferences("secretary-open-focus",Context.MODE_PRIVATE).getString("task","").orEmpty().isNotBlank()
            when(op){
                "toggle"->if(!blocked||timer.running||timer.remaining!=timer.duration)timer.startPause()else Toast.makeText(c,DeviceFeatures.language(c,"Day focus is active. Open Secretary.","一日集中が有効です。Secretaryを開いてください。"),Toast.LENGTH_SHORT).show()
                "reset"->timer.reset()
                "next"->if(!blocked)timer.skip()
            }
            refreshTimer(c)
        }
    }
    private fun shortcut(c:Context,type:Class<*>,route:String,title:String,icon:Int){
        val manager=AppWidgetManager.getInstance(c);val ids=manager.getAppWidgetIds(ComponentName(c,type));if(ids.isEmpty())return
        val p=palette(c);val v=RemoteViews(c.packageName,R.layout.shortcut_widget)
        v.setInt(R.id.mini_root,"setBackgroundResource",p.panel);v.setImageViewResource(R.id.mini_icon,icon);tint(v,R.id.mini_icon,p.accent);v.setTextColor(R.id.mini_title,p.text);v.setTextViewText(R.id.mini_title,title)
        v.setContentDescription(R.id.mini_icon,title)
        v.setOnClickPendingIntent(R.id.mini_root,DeviceFeatures.screen(c,route));manager.updateAppWidget(ids,v)
    }
    fun refresh(c:Context,state:State){
        refreshTimer(c)
        shortcut(c,AddTaskWidget::class.java,"add",DeviceFeatures.language(c,"New task","新規タスク"),R.drawable.widget_add)
        shortcut(c,CheckInWidget::class.java,"checkin",DeviceFeatures.language(c,"Check-in","振り返り"),R.drawable.widget_checkin_icon)
        shortcut(c,CaptureWidget::class.java,"capture","Quick capture",R.drawable.widget_add)
        refreshProgress(c,state)
        val day=LocalDate.now()
        val manager=AppWidgetManager.getInstance(c)
        val tasks=state.tasks.filter{it.isActionable()&&!it.extra.archived}
        val agenda=tasksOn(tasks,day)
        val open=agenda.filterNot{it.isDone(day)}
        fun summary(type:Class<*>,title:String,route:String,content:()->Pair<String,String>){
            val ids=manager.getAppWidgetIds(ComponentName(c,type))
            if(ids.isEmpty())return
            val (value,detail)=if(c.privateMode())"Locked" to "Open Secretary" else content()
            val v=RemoteViews(c.packageName,R.layout.progress_widget)
            val p=palette(c)
            v.setInt(R.id.mini_root,"setBackgroundResource",p.panel)
            v.setTextViewText(R.id.mini_title,title)
            v.setTextViewText(R.id.mini_time,value)
            v.setTextViewTextSize(R.id.mini_time,android.util.TypedValue.COMPLEX_UNIT_SP,17f)
            v.setInt(R.id.mini_time,"setMaxLines",2)
            v.setTextViewText(R.id.mini_detail,detail)
            v.setViewVisibility(R.id.mini_progress,View.GONE)
            v.setTextColor(R.id.mini_time,p.text)
            v.setTextColor(R.id.mini_title,p.accent)
            v.setTextColor(R.id.mini_detail,p.secondary)
            v.setOnClickPendingIntent(R.id.mini_root,DeviceFeatures.screen(c,route))
            manager.updateAppWidget(ids,v)
        }
        summary(NextWidget::class.java,"Next task","today"){
            val next=suggestedTasks(tasks,day,java.time.LocalTime.now(),DayFocus(c).priorities(day),state.checkins.find{it.date==day}).firstOrNull()?.task
            (next?.title?:"All clear") to (next?.summary()?:"")
        }
        summary(HabitsWidget::class.java,"Habits","habits"){
            val habits=agenda.filter{it.details.habit}
            "${habits.count{it.isDone(day)}} / ${habits.size}" to habits.filterNot{it.isDone(day)}.take(3).joinToString(" · "){it.title}
        }
        summary(WeekWidget::class.java,"Week ahead","week"){
            val days=(0L..6L).map{day.plusDays(it)}
            days.joinToString("  "){it.dayOfWeek.name.take(1)} to days.joinToString("    "){date->tasksOn(tasks,date).count{!it.isDone(date)}.toString()}
        }
        summary(PriorityWidget::class.java,"Priorities","priorities"){
            val ids=DayFocus(c).priorities(day)
            val picks=open.filter{it.id in ids||it.extra.pinned}.ifEmpty{open.filter{it.suggestible()}.sortedByDescending{it.priority}}
            (picks.firstOrNull()?.title?:"Choose priorities") to picks.getOrNull(1)?.title.orEmpty()
        }
        summary(DeadlineWidget::class.java,"Next deadline","deadlines"){
            val due=tasks.filterNot(::libraryCompleted).mapNotNull{t->DailyPlanner.deadline(t)?.let{it to t}}.minByOrNull{it.first}
            (due?.second?.title?:"No deadlines") to (due?.first?.let{"$it · ${java.time.temporal.ChronoUnit.DAYS.between(day,it)} days"}?:"")
        }
    }
    fun refreshProgressAsync(c:Context){
        if(AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c,ProgressWidget::class.java)).isEmpty())return
        val app=c.applicationContext
        Thread{runCatching{refreshProgress(app,Store(app).load())}}.start()
    }
    private fun refreshProgress(c:Context,state:State){
        val manager=AppWidgetManager.getInstance(c);val ids=manager.getAppWidgetIds(ComponentName(c,ProgressWidget::class.java));if(ids.isEmpty())return
        val day=LocalDate.now();val tasks=tasksOn(state.tasks,day).filter{!it.reminder&&it.area!=Area.REST};val done=tasks.count{it.isDone(day)}
        val recorded=c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE).getInt("minutes:"+day,0)
        val check=state.checkins.any{it.date==day};val p=palette(c)
        val v=RemoteViews(c.packageName,R.layout.progress_widget)
        v.setInt(R.id.mini_root,"setBackgroundResource",p.panel);v.setTextColor(R.id.mini_title,p.secondary);v.setTextColor(R.id.mini_time,p.text);v.setTextColor(R.id.mini_detail,p.secondary)
        v.setTextViewText(R.id.mini_title,DeviceFeatures.language(c,"Daily progress","今日の進捗"));v.setTextViewText(R.id.mini_time,"$done / ${tasks.size}")
        v.setProgressBar(R.id.mini_progress,maxOf(1,tasks.size),done,false)
        v.setTextViewText(R.id.mini_detail,DeviceFeatures.language(c,"$recorded min focus · "+if(check)"Checked in"else "Check-in due","集中 $recorded 分 · "+if(check)"記録済み"else "未記録"))
        v.setOnClickPendingIntent(R.id.mini_root,DeviceFeatures.screen(c,"progress"));manager.updateAppWidget(ids,v)
    }
    @Composable fun PinControls(c:Context){
        val manager=AppWidgetManager.getInstance(c)
        val widgets=listOf(CaptureWidget::class.java to "Quick capture",NextWidget::class.java to "Next task",HabitsWidget::class.java to "Habit tracker",WeekWidget::class.java to "Week ahead",PriorityWidget::class.java to "Daily priorities",DeadlineWidget::class.java to "Next deadline",TodayWidget::class.java to tr("Today tasks","今日のタスク"),PomodoroWidget::class.java to tr("Pomodoro timer","ポモドーロ"),AddTaskWidget::class.java to tr("New task shortcut","新規タスク"),CheckInWidget::class.java to tr("Daily check-in shortcut","振り返り"),ProgressWidget::class.java to tr("Daily progress","今日の進捗"))
        widgets.forEach{(type,title)->GlassTonalButton(onClick={manager.requestPinAppWidget(ComponentName(c,type),null,null)},enabled=manager.isRequestPinAppWidgetSupported,modifier=Modifier.fillMaxWidth()){Text(title)}}
    }
}
abstract class SecretaryMiniWidget:AppWidgetProvider(){
    override fun onAppWidgetOptionsChanged(c:Context,m:AppWidgetManager,id:Int,options:Bundle){onUpdate(c,m,intArrayOf(id))}
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){
        val p=goAsync()
        Thread{try{runCatching{SecretaryWidgets.refresh(c,Store(c).load())}}finally{p.finish()}}.start()
    }
}
class PomodoroWidget:SecretaryMiniWidget()
class AddTaskWidget:SecretaryMiniWidget()
class CheckInWidget:SecretaryMiniWidget()
class ProgressWidget:SecretaryMiniWidget()

class CaptureWidget:SecretaryMiniWidget()

class NextWidget:SecretaryMiniWidget()

class HabitsWidget:SecretaryMiniWidget()

class WeekWidget:SecretaryMiniWidget()

class PriorityWidget:SecretaryMiniWidget()

class DeadlineWidget:SecretaryMiniWidget()
