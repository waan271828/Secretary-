package com.secretary.planner

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.LocalDate
import java.time.LocalTime
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable internal fun TaskEditor(task:Task?,day:LocalDate,dismiss:()->Unit,save:(Task)->Unit){
    var reminder by remember{mutableStateOf(task?.reminder?:false)}
    var title by remember{mutableStateOf(task?.title.orEmpty())}
    var english by remember{mutableStateOf(task?.english.orEmpty())}
    var date by remember{mutableStateOf(if(task?.unscheduled==true)null else task?.date?:day)}
    var time by remember{mutableStateOf(task?.time)}
    var mins by remember{mutableStateOf((task?.minutes?:30).toString())}
    var area by remember{mutableStateOf(task?.area?:Area.OTHER)}
    var repeat by remember{mutableStateOf(task?.repeat?:Repeat.NONE)}
    var priority by remember{mutableIntStateOf(task?.priority?:2)}
    var interval by remember{mutableStateOf((task?.interval?:1).toString())}
    var weekdays by remember{mutableStateOf(task?.weekdays?:emptySet())}
    var picker by remember{mutableStateOf("")}
    var showTranslation by remember{mutableStateOf(english.isNotBlank())}
    val history=task?.completed?.isNotEmpty()==true
    val locale=Locale.forLanguageTag(appLanguage)
    val today=LocalDate.now()
    val duration=if(reminder)0 else mins.toIntOrNull()
    val every=interval.toIntOrNull()
    val valid=title.isNotBlank()&&duration!=null&&duration in 0..1440&&(repeat==Repeat.NONE||(date!=null&&every!=null&&every in 1..10000))
    fun submit(){
        val anchor=date?:LocalDate.of(1970,1,1)
        val preserve=task!=null&&task.repeat==repeat
        save((task?:Task(title=title,date=anchor)).copy(
            title=title.trim(),english=english.trim(),date=anchor,time=time,minutes=duration?:0,reminder=reminder,area=area,repeat=repeat,priority=priority,
            unscheduled=date==null,interval=if(history)task?.interval?:1 else if(repeat==Repeat.NONE)1 else every?:1,
            weekdays=if(history)task?.weekdays?:emptySet() else if(repeat==Repeat.WEEKLY)weekdays else emptySet(),
            until=if(preserve)task?.until else null,maxOccurrences=if(preserve)task?.maxOccurrences else null,
            monthDay=if(preserve)task?.monthDay else null,monthWeek=if(preserve)task?.monthWeek else null,monthWeekday=if(preserve)task?.monthWeekday else null
        ))
    }
    Dialog(onDismissRequest=dismiss,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=true)){
        Surface(Modifier.fillMaxSize().safeDrawingPadding().imePadding().secretaryArrival(),color=MaterialTheme.colorScheme.background){
            Scaffold(modifier=Modifier.fillMaxSize(),contentWindowInsets=WindowInsets(0,0,0,0),
                topBar={TopAppBar(windowInsets=WindowInsets(0,0,0,0),title={Text(if(task==null)tr("New item","新規項目") else tr("Edit item","項目を編集"),fontWeight=FontWeight.SemiBold)},
                    navigationIcon={IconButton(onClick=dismiss){Icon(Icons.Default.Close,tr("Close","閉じる"))}},
                    actions={TextButton(enabled=valid,onClick={submit()}){Text(tr("Save","保存"))}})},
                bottomBar={Surface(color=MaterialTheme.colorScheme.surfaceContainer,tonalElevation=2.dp){
                    Box(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp)){
                        Button(onClick={submit()},enabled=valid,modifier=Modifier.fillMaxWidth().height(56.dp)){
                            Icon(if(task==null)Icons.Default.Add else Icons.Default.Check,null)
                            Spacer(Modifier.width(8.dp))
                            Text(if(task==null)tr("Create","作成")else tr("Save changes","変更を保存"))
                        }
                    }
                }}
            ){padding->
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                    TextField(value=title,onValueChange={title=it},placeholder={Text(tr("What needs to be done?","何をしますか？"))},label={Text(tr("Task name","タスク名"))},
                        modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),textStyle=MaterialTheme.typography.titleLarge,
                        colors=TextFieldDefaults.colors(focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent),maxLines=3)
                    if(showTranslation)OutlinedTextField(english,{english=it},label={Text(tr("English translation (optional)","英語訳（任意）"))},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp))
                    else TextButton(onClick={showTranslation=true}){Icon(Icons.Default.Translate,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr("Add English translation","英語訳を追加"))}
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Default.NotificationsNone,null,Modifier.size(22.dp));Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text(tr("Reminder","リマインダー"),style=MaterialTheme.typography.titleMedium);Text(tr("A notification, not planned work time","通知のみ・作業時間に含めない"),style=MaterialTheme.typography.bodySmall)};Switch(reminder,{reminder=it})
                    }
                    EditorGroup(tr("Schedule","スケジュール"),Icons.Default.DateRange){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            FilterChip(selected=date==today,onClick={date=today},enabled=!history,label={Text(tr("Today","今日"))})
                            FilterChip(selected=date==today.plusDays(1),onClick={date=today.plusDays(1)},enabled=!history,label={Text(tr("Tomorrow","明日"))})
                            FilterChip(selected=date==null,onClick={date=null;repeat=Repeat.NONE},enabled=!history,label={Text(tr("No date","日付なし"))})
                        }
                        EditorRow(Icons.Default.CalendarMonth,tr("Date","日付"),date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))?:tr("Not scheduled","未設定"),enabled=!history){picker="date"}
                        EditorRow(Icons.Default.AccessTime,tr("Time","時刻"),time?.format(DateTimeFormatter.ofPattern("HH:mm"))?:tr("Any time","指定なし")){picker="time"}
                        if(time!=null)TextButton(onClick={time=null}){Text(tr("Clear time","時刻をクリア"))}
                    }
                    if(!reminder) EditorGroup(tr("Duration","所要時間"),Icons.Default.Timer){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            listOf(15,25,30,45,60,90).forEach{m->FilterChip(selected=duration==m,onClick={mins=m.toString()},label={Text(minutesLabel(m))})}
                        }
                        OutlinedTextField(mins,{mins=it.filter(Char::isDigit).take(4)},label={Text(tr("Custom minutes","分数を指定"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=duration==null||duration !in 0..1440,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp))
                    }
                    EditorGroup(tr("Category","カテゴリ"),Icons.Default.Label){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Area.entries.forEach{item->FilterChip(selected=area==item,onClick={area=item},label={Text(item.display())})}
                        }
                    }
                    EditorGroup(tr("Priority","優先度"),Icons.Default.Flag){
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            listOf(tr("Low","低"),tr("Medium","中"),tr("High","高")).forEachIndexed{i,label->FilterChip(selected=priority==i+1,onClick={priority=i+1},label={Text(label)},modifier=Modifier.weight(1f))}
                        }
                    }
                    EditorGroup(tr("Repeat","繰り返し"),Icons.Default.Repeat){
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Repeat.entries.forEach{r->FilterChip(selected=repeat==r,enabled=!history,onClick={repeat=r;if(r!=Repeat.NONE&&date==null)date=today},label={Text(r.label())})}
                        }
                        if(repeat!=Repeat.NONE){
                            OutlinedTextField(interval,{interval=it.filter(Char::isDigit).take(5)},enabled=!history,label={Text(tr("Repeat interval","繰り返し間隔"))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),isError=every==null||every !in 1..10000,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp))
                            if(repeat==Repeat.WEEKLY){
                                Text(tr("Days of week","曜日"),style=MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    listOf(tr("Mon","月"),tr("Tue","火"),tr("Wed","水"),tr("Thu","木"),tr("Fri","金"),tr("Sat","土"),tr("Sun","日")).forEachIndexed{i,label->
                                        val selected=i+1 in weekdays.ifEmpty{setOf(date?.dayOfWeek?.value?:1)}
                                        FilterChip(selected=selected,enabled=!history,onClick={val current=weekdays.ifEmpty{setOf(date?.dayOfWeek?.value?:1)};val next=if(selected)current-(i+1)else current+(i+1);if(next.isNotEmpty())weekdays=next},label={Text(label)})
                                    }
                                }
                            }
                            if(task?.until!=null||task?.maxOccurrences!=null||task?.monthDay!=null||task?.monthWeek!=null)Text(tr("Existing advanced recurrence settings are retained if the repeat type is unchanged.","繰り返しの種類が同じ場合、詳細設定は保持されます。"),style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    if(history)Text(tr("Date and recurrence are locked to protect completion history. Changing duration or category also changes past planned statistics.","完了履歴を保護するため、日付と繰り返しは固定されています。時間やカテゴリの変更は過去の統計にも反映されます。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val context=LocalContext.current
        val config=remember(appLanguage,context){Configuration(context.resources.configuration).apply{setLocale(locale)}}
        val localized=remember(config,context){context.createConfigurationContext(config)}
        CompositionLocalProvider(LocalContext provides localized,LocalConfiguration provides config){
            if(picker=="date"){
                val dateState=rememberDatePickerState(initialSelectedDateMillis=(date?:today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                DatePickerDialog(onDismissRequest={picker=""},confirmButton={TextButton(onClick={dateState.selectedDateMillis?.let{date=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()};picker=""}){Text(tr("Select","選択"))}},dismissButton={TextButton(onClick={picker=""}){Text(tr("Cancel","キャンセル"))}}){DatePicker(state=dateState)}
            }
            if(picker=="time"){
                val timeState=rememberTimePickerState(initialHour=time?.hour?:9,initialMinute=time?.minute?:0,is24Hour=true)
                AlertDialog(onDismissRequest={picker=""},title={Text(tr("Select time","時刻を選択"))},text={Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){TimePicker(state=timeState)}},confirmButton={TextButton(onClick={time=LocalTime.of(timeState.hour,timeState.minute);picker=""}){Text(tr("Select","選択"))}},dismissButton={TextButton(onClick={picker=""}){Text(tr("Cancel","キャンセル"))}})
            }
        }
    }
}

@Composable private fun EditorGroup(title:String,icon:ImageVector,content:@Composable ColumnScope.()->Unit){
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(icon,null,tint=MaterialTheme.colorScheme.primary)
                Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            }
            content()
        }
    }
}
@Composable private fun EditorRow(icon:ImageVector,label:String,value:String,enabled:Boolean=true,click:()->Unit){
    Surface(onClick=click,enabled=enabled,shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()){
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Icon(icon,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)){Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(value,style=MaterialTheme.typography.bodyLarge)}
            Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
