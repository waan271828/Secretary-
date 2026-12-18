package com.secretary.planner

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import android.view.View
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// Only a one-off task is moved. Never modify a recurring series from a quick action.
internal fun widgetPostpone(task:Task,day:LocalDate,now:LocalDateTime):Task?{
    if(!task.isActionable()||task.repeat!=Repeat.NONE||!task.occurs(day)||task.isDone(day))return null
    val original=task.time?.let{day.atTime(it)}?:now
    val next=maxOf(now,original).plusMinutes(15).withSecond(0).withNano(0)
    return task.copy(date=next.toLocalDate(),time=next.toLocalTime(),unscheduled=false)
}
class WidgetTasksService:RemoteViewsService(){
    override fun onGetViewFactory(intent:Intent):RemoteViewsFactory=Factory(applicationContext)
    private class Factory(val context:Context):RemoteViewsFactory{
        private var rows:List<Task> = emptyList()
        private var day=LocalDate.now()
        override fun onCreate(){}
        override fun onDataSetChanged(){
            val today=LocalDate.now()
            // Clear Binder identity before loading private app data.
            val token=android.os.Binder.clearCallingIdentity()
            try{
                rows=if(context.privateMode())emptyList() else runCatching{tasksOn(Store(context).load().tasks,today).filterNot{it.isDone(today)}}.getOrDefault(emptyList())
                day=today
            }finally{android.os.Binder.restoreCallingIdentity(token)}
        }
        override fun onDestroy(){rows=emptyList()}
        override fun getCount()=rows.size
        override fun getViewAt(position:Int):RemoteViews?{
            val task=rows.getOrNull(position)?:return null
            val views=RemoteViews(context.packageName,R.layout.today_widget_row)
            SecretaryWidgets.styleRow(context,views)
            views.setTextViewText(R.id.widget_task_name,DeviceFeatures.title(context,task))
            views.setImageViewResource(R.id.widget_check,if(task.reminder)R.drawable.widget_bell else R.drawable.widget_circle)
            val time=task.time?.format(DateTimeFormatter.ofPattern("HH:mm"))?:DeviceFeatures.language(context,"Any time","時刻なし")
            views.setTextViewText(R.id.widget_task_time,time+(if(task.minutes>0)" · ${task.minutes} min" else ""))
            fun fill(operation:String)=Intent().putExtra("id",task.id).putExtra("day",day.toString()).putExtra("operation",operation)
            views.setOnClickFillInIntent(R.id.widget_check,fill("complete"))
            views.setOnClickFillInIntent(R.id.widget_task_focus,fill("focus"))
            views.setOnClickFillInIntent(R.id.widget_postpone,fill("postpone"))
            views.setContentDescription(R.id.widget_check,DeviceFeatures.language(context,"Complete ","完了：")+DeviceFeatures.title(context,task))
            views.setContentDescription(R.id.widget_task_focus,DeviceFeatures.language(context,"Start focus","集中を開始"))
            views.setContentDescription(R.id.widget_postpone,DeviceFeatures.language(context,"Postpone 15 minutes","15分延期"))
            views.setViewVisibility(R.id.widget_task_focus,if(task.reminder)View.INVISIBLE else View.VISIBLE)
            views.setViewVisibility(R.id.widget_postpone,if(task.repeat==Repeat.NONE)View.VISIBLE else View.INVISIBLE)
            return views
        }
        override fun getLoadingView():RemoteViews?=null
        override fun getViewTypeCount()=1
        override fun getItemId(position:Int)=rows.getOrNull(position)?.id?.hashCode()?.toLong()?:position.toLong()
        override fun hasStableIds()=false
    }
}
