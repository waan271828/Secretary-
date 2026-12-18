package com.secretary.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal enum class LibraryFilter { ACTIVE, ALL, COMPLETED, RECURRING, HABITS }
internal fun libraryList(task:Task)=task.listName()
internal fun libraryCompleted(task:Task)=task.repeat==Repeat.NONE&&task.isDone(task.date)
internal fun libraryResults(tasks:List<Task>,query:String,list:String?,filter:LibraryFilter, categories:List<TaskCategory> = emptyList()):List<Task>{
    val words=query.trim().split(Regex("\\s+")).filter{it.isNotBlank()}
    return tasks.filter{task->
        val text = if (words.isEmpty()) "" else listOf(
            task.title, task.english, libraryList(task), task.details.description,
            task.details.category, task.categoryLabel(categories), task.extra.tags, task.extra.checklist, task.extra.routine, task.extra.waiting, task.extra.deadline,
            if (task.unscheduled) "" else task.date.toString()
        ).joinToString(" ")
        (list==null||libraryList(task)==list)&&words.all{text.contains(it,ignoreCase=true)}&&when(filter){
            LibraryFilter.ACTIVE->!libraryCompleted(task)&&!task.skippedOneOff()
            LibraryFilter.ALL->true
            LibraryFilter.COMPLETED->libraryCompleted(task)
            LibraryFilter.RECURRING->task.repeat!=Repeat.NONE
            LibraryFilter.HABITS->task.details.habit
        }
    }.sortedWith(compareBy<Task>{libraryCompleted(it)}.thenBy{if(it.unscheduled)LocalDate.MAX else it.date}.thenBy{it.time?:LocalTime.MAX}.thenBy{it.title.lowercase()})
}

@OptIn(ExperimentalFoundationApi::class)
@Composable internal fun TaskLibrary(tasks:List<Task>,pending:Set<String>,modifier:Modifier=Modifier,reset:Int=0,recent:Set<String> = emptySet(),categories:List<TaskCategory> = emptyList(),edit:(Task)->Unit,openDay:(Task)->Unit,remove:(Task)->Unit,toggle:(Task)->Unit,skip:(Task,LocalDate)->Unit,restoreSkipped:(Task,LocalDate)->Unit){
    val tools=LocalTaskTools.current
    val haptic=rememberFeedback()
    var query by rememberSaveable(reset){mutableStateOf("")}
    var list by rememberSaveable(reset){mutableStateOf<String?>(null)}
    var filter by rememberSaveable(reset){mutableStateOf(LibraryFilter.ACTIVE)}
    var listsOpen by remember{mutableStateOf(false)}
    val lists=remember(tasks){tasks.map(::libraryList).distinct().sorted()}
    val selectedList = list?.takeIf { it in lists }
    LaunchedEffect(selectedList) { if(selectedList==null) list=null }
    val results=remember(tasks,query,selectedList,filter,categories,appLanguage,recent){
        libraryResults(tasks.map{if(it.id in recent && libraryCompleted(it)) it.copy(completed=emptySet()) else it},
            query,selectedList,filter,categories)
    }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
    var previous by remember { mutableStateOf(Triple(query,selectedList,filter)) }
    LaunchedEffect(query,selectedList,filter) {
        val current = Triple(query,selectedList,filter)
        if (current!=previous) scroll.scrollToItem(0)
        previous = current
    }
    val dock = LocalDockPadding.current.calculateBottomPadding()
    Column(modifier.fillMaxSize()){
        Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            TextField(query,{query=it},modifier=Modifier.fillMaxWidth().floatingField(),singleLine=true,
                keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(imeAction=androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions=androidx.compose.foundation.text.KeyboardActions(onSearch={focusManager.clearFocus()}),
                colors=TextFieldDefaults.colors(
                    unfocusedContainerColor=MaterialTheme.colorScheme.surfaceContainerLow,focusedContainerColor=MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent),
                shape=RoundedCornerShape(30.dp),placeholder={Text(tr("Search tasks","タスクを検索"))},leadingIcon={Icon(SecretaryIcons.Search,null)},trailingIcon={if(query.isNotBlank())MotionIconButton(onClick={query=""}){Icon(SecretaryIcons.Close,tr("Clear search","検索を消去"))}})
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){
                    MotionOutlinedButton(onClick={listsOpen=true},modifier=Modifier.fillMaxWidth()){
                        Text(list?:tr("All lists","すべてのリスト"),Modifier.weight(1f),maxLines=1)
                        Icon(SecretaryIcons.ArrowDropDown,null)
                    }
                    DropdownMenu(expanded=listsOpen,onDismissRequest={listsOpen=false},modifier=Modifier.heightIn(max=320.dp)){
                        DropdownMenuItem(text={Text(tr("All lists","すべてのリスト"))},onClick={list=null;listsOpen=false})
                        lists.forEach{item->DropdownMenuItem(text={Text(item)},onClick={list=item;listsOpen=false})}
                    }
                }
                Text("${results.size} / ${tasks.size}",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)){
                MotionFilterChip(filter==LibraryFilter.ACTIVE,{filter=LibraryFilter.ACTIVE},label={Text(tr("Active","未完了"))})
                MotionFilterChip(filter==LibraryFilter.ALL,{filter=LibraryFilter.ALL},label={Text(tr("All","すべて"))})
                MotionFilterChip(filter==LibraryFilter.COMPLETED,{filter=LibraryFilter.COMPLETED},label={Text(tr("Done","完了"))})
                MotionFilterChip(filter==LibraryFilter.HABITS,{filter=LibraryFilter.HABITS},label={Text(tr("Habits","習慣"))})
                MotionFilterChip(filter==LibraryFilter.RECURRING,{filter=LibraryFilter.RECURRING},label={Text(tr("Repeat","繰り返し"))})
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().featherViewport(dock),state=scroll,contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=dock+24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(results.isEmpty())item{
                Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(if(tasks.isEmpty())tr("Tap + to add your first task","＋で最初のタスクを追加")else tr("No matching tasks","一致するタスクはありません"),color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(tasks.isNotEmpty()) MotionTextButton(onClick={query="";list=null;filter=LibraryFilter.ALL;focusManager.clearFocus()}){Text(tr("Show all tasks","すべてのタスクを表示"))}
                }
            }
            items(results,key={it.id}){task->
                var menu by remember{mutableStateOf(false)}
                val day=if(task.repeat==Repeat.NONE)task.date else LocalDate.now()
                val skipped=task.isSkipped(day)
                val canSkip=task.isActionable()&&!task.extra.archived&&!task.isDone(day)&&!skipped&&
                    (task.occurs(day)||task.unscheduled)
                Surface(shape=RoundedCornerShape(22.dp),color=if(task.reminder)MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,modifier=rowMotion().iceCut(task.id in recent).fillMaxWidth().combinedClickable(onClick={edit(task)},
                    onLongClickLabel=tr("Task options","タスクのオプション"),
                    onLongClick={haptic.play(Cue.Hold);menu=true})){
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Icon(if(libraryCompleted(task))SecretaryIcons.CheckCircle else if(task.reminder)SecretaryIcons.NotificationsNone else if(task.repeat!=Repeat.NONE)SecretaryIcons.Repeat else SecretaryIcons.RadioButtonUnchecked,null,tint=MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            Text(task.displayTitle(),fontWeight=FontWeight.Medium,textDecoration=if(libraryCompleted(task))TextDecoration.LineThrough else null)
                            if(task.dailyHabit()) {
                                val streak=task.streak(LocalDate.now())
                                Text(tr("Streak","連続日数")+" "+streak.current+" · "+tr("Best","最高")+" "+streak.best,
                                    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                            }
                            val schedule=if(task.unscheduled)tr("Unscheduled","日付なし")else task.date.toString()+(task.time?.format(DateTimeFormatter.ofPattern(" HH:mm"))?:"")
                            Text(listOf(when(val name=libraryList(task)) { "タスク" -> tr("Tasks","タスク"); "宿題" -> tr("Homework","宿題"); else -> name },schedule,if(task.repeat!=Repeat.NONE)task.repeat.label()else "").filter{it.isNotBlank()}.joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            if(skipped)Text(tr("Skipped","スキップ済み"),style=MaterialTheme.typography.labelSmall)
                            if(task.id in pending)Text(tr("Pending sync","同期待ち"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                        }
                        Box{
                            if(canSkip)MotionIconButton(onClick={skip(task,day)}){
                                Icon(SecretaryIcons.SkipNext,tr("Skip task","タスクをスキップ")+": "+task.displayTitle(),Modifier.size(20.dp))
                            }
                            DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                                if(skipped)DropdownMenuItem(text={Text(tr("Restore skipped task","スキップを取り消す"))},
                                    onClick={menu=false;restoreSkipped(task,day)})
                                if (!skipped && (task.repeat == Repeat.NONE || task.occurs(LocalDate.now()))) {
                                    DropdownMenuItem(text={Text("Postpone & more")},onClick={
                                        menu=false;tools(task,if(task.repeat==Repeat.NONE)task.date else LocalDate.now())
                                    })
                                }
                                if (!skipped && task.repeat == Repeat.NONE) {
                                    DropdownMenuItem(
                                        text={Text(if (libraryCompleted(task)) tr("Reopen task","未完了に戻す") else tr("Complete task","完了にする"))},
                                        onClick={menu=false;if(task.id !in recent)toggle(task)}
                                    )
                                }
                                DropdownMenuItem(text={Text(tr("Edit","編集"))},onClick={menu=false;edit(task)})
                                if(!task.unscheduled)DropdownMenuItem(text={Text(tr("View in calendar","カレンダーで表示"))},onClick={menu=false;openDay(task)})
                                DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={menu=false;remove(task)})
                            }
                        }
                    }
                }
            }
        }
    }
}
