package com.secretary.planner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.*

internal fun calendarEnabled(c:Context)=DeviceFeatures.prefs(c).getBoolean("busyCalendar",false)&&
    c.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED

@Composable internal fun CalendarSetting(){
    val c=LocalContext.current
    var enabled by remember{mutableStateOf(calendarEnabled(c))}
    var denied by remember{mutableStateOf(false)}
    fun set(value:Boolean){enabled=value;DeviceFeatures.prefs(c).edit().putBoolean("busyCalendar",value).apply()}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){set(it);denied=!it}
    SettingToggle("Device calendars","Reserve busy time from visible calendars, including synced Google calendars. Event titles stay private.",enabled,{
        if(it)permission.launch(Manifest.permission.READ_CALENDAR)else set(false)
    })
    if(denied)Text("Allow Calendar access in Android settings to reserve busy time.")
}

// Return anonymous local intervals only. They never enter Store, sync or AI context.
internal fun busyIntervals(c:Context,date:LocalDate,days:Int):List<Task> {
    if(!calendarEnabled(c))return emptyList()
    val zone=ZoneId.systemDefault()
    val from=date.atStartOfDay(zone).toInstant().toEpochMilli()
    val until=date.plusDays(days.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    val uri=CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri,from-86400000L)
    ContentUris.appendId(uri,until+86400000L)
    val columns=arrayOf(CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,CalendarContract.Instances.ALL_DAY)
    val rows=mutableListOf<Task>()
    c.contentResolver.query(uri.build(),columns,
        "visible=1 AND availability!=1 AND (eventStatus IS NULL OR eventStatus!=2)",null,"begin ASC")?.use{ cursor->
        while(cursor.moveToNext()){
            val calendarZone=if(cursor.getInt(2)==1)ZoneOffset.UTC else zone
            val begin=Instant.ofEpochMilli(cursor.getLong(0)).atZone(calendarZone).toLocalDateTime()
            val finish=Instant.ofEpochMilli(cursor.getLong(1)).atZone(calendarZone).toLocalDateTime()
            for(i in 0 until days){
                val d=date.plusDays(i.toLong())
                val start=maxOf(d.atStartOfDay(),begin)
                val end=minOf(d.plusDays(1).atStartOfDay(),finish)
                if(end<=start)continue
                val time=start.toLocalTime().withSecond(0).withNano(0)
                val minutes=(Duration.between(d.atTime(time),end).seconds+59)/60
                rows+=Task(id="busy:${rows.size}",title="Calendar · busy",date=d,time=time,
                    minutes=minutes.toInt().coerceIn(1,1440),area=Area.REST)
            }
        }
    }?:error("Calendar unavailable")
    return rows
}
@Composable internal fun rememberBusy(date:LocalDate,days:Int):List<Task>?{
    val c=LocalContext.current

    var result by remember(date,days){mutableStateOf<List<Task>?>(null)}
    LaunchedEffect(date,days){
        val read=withContext(Dispatchers.IO){runCatching{busyIntervals(c,date,days)}}
        result=read.getOrNull()
    }
    return result
}
