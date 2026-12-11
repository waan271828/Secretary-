package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable internal fun GoalProjectCard(g:Goal,tasks:List<Task>,today:LocalDate,save:(Goal)->Unit,edit:()->Unit,remove:()->Unit,onLink:()->Unit,onTask:(Task)->Unit){
    var expanded by remember(g.id){mutableStateOf(false)}
    var menu by remember(g.id){mutableStateOf(false)}
    val progress=GoalProjects.progress(g,tasks,today)
    val links=GoalProjects.linked(g,tasks)
    Column(Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(24.dp),highlighted=expanded).padding(15.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)){
            Icon(if(g.kind==GoalKind.PROJECT)Icons.Outlined.FolderOpen else Icons.Outlined.Flag,null,tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)){Text(g.title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold);Text((if(g.kind==GoalKind.PROJECT)tr("Project","プロジェクト")else tr("Time goal","時間目標"))+" · "+g.area.display()+(if(g.archived)" · "+tr("Archived","保管済み")else ""),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            Box{IconButton(onClick={menu=true}){Icon(Icons.Outlined.MoreHoriz,tr("Options","オプション"))};DropdownMenu(menu,{menu=false}){
                DropdownMenuItem(text={Text(tr("Edit","編集"))},onClick={menu=false;edit()})
                DropdownMenuItem(text={Text(if(g.archived)tr("Restore","復元")else tr("Archive","保管"))},onClick={menu=false;save(g.copy(archived=!g.archived))})
                DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={menu=false;remove()})
            }}
        }
        LinearProgressIndicator(progress={progress.fraction},modifier=Modifier.fillMaxWidth())
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(if(g.kind==GoalKind.PROJECT)"${progress.done} / ${progress.total} "+tr("steps complete","完了")else "${progress.done} / "+minutesLabel(progress.total)+" · "+tr("completed estimates","完了見積もり"),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
            Text((progress.fraction*100).toInt().toString()+"%",style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)
        }
        g.due?.let{Text(tr("Target date","目標日")+": "+it+(if(it<today&&!progress.complete&&!g.archived)" · "+tr("Overdue","期限超過")else ""),style=MaterialTheme.typography.bodySmall,color=if(it<today&&!progress.complete&&!g.archived)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)}
        if(progress.missing>0)Text("${progress.missing} "+tr("linked tasks unavailable. Review links.","リンクしたタスクが見つかりません。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            GlassTonalButton({expanded=!expanded},Modifier.weight(1f)){Text(if(expanded)tr("Hide details","詳細を隠す")else tr("Details","詳細"))}
            GlassTonalButton(onLink,Modifier.weight(1f)){Icon(Icons.Outlined.Link,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text(tr("Link tasks","タスク連携"))}
        }
        if(expanded){
            if(g.notes.isNotBlank())Text(g.notes,style=MaterialTheme.typography.bodyMedium)
            if(g.kind==GoalKind.PROJECT){
                Text(tr("Milestones","マイルストーン"),style=MaterialTheme.typography.titleSmall)
                if(g.milestones.isEmpty())Text(tr("Add milestones in Edit.","編集からマイルストーンを追加できます。"),style=MaterialTheme.typography.bodySmall)
                g.milestones.forEachIndexed{i,m->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(m.done,{done->save(g.copy(milestones=g.milestones.mapIndexed{j,old->if(i==j)old.copy(done=done)else old}))},enabled=!g.archived);Text(m.title,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)}}
            }
            Text(tr("Linked tasks","連携タスク")+" · "+links.size,style=MaterialTheme.typography.titleSmall)
            if(links.isEmpty())Text(if(g.kind==GoalKind.TIME&&g.taskIds.isEmpty())tr("All tasks in this category contribute until you link specific tasks.","連携がない場合はカテゴリ内のタスクを集計します。")else tr("No linked tasks yet.","連携タスクはありません。"),style=MaterialTheme.typography.bodySmall)
            links.forEach{task->CompactMenuRow(if(task.completed.isNotEmpty())Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,task.displayTitle(),if(task.unscheduled)tr("Unscheduled","日付なし")else task.date.toString(),{onTask(task)})}
        }
    }
}
@Composable internal fun GoalTaskLinks(g:Goal,tasks:List<Task>,dismiss:()->Unit,save:(Set<String>)->Unit){
    var query by remember{mutableStateOf("")}
    var selected by remember(g.id){mutableStateOf(g.taskIds)}
    val eligible=tasks.filter{it.isActionable()&&!it.reminder&&it.area!=Area.REST&&(g.kind!=GoalKind.PROJECT||it.repeat==Repeat.NONE)}
    val visible=eligible.filter{query.isBlank()||it.title.contains(query,true)||it.english.contains(query,true)}.sortedWith(compareByDescending<Task>{it.id in selected}.thenBy{it.title})
    SecretaryPanel(onDismissRequest=dismiss,title={Text(tr("Link tasks","タスク連携"))},scrollContent=false,confirmButton={Button(onClick={save(selected.intersect(eligible.map{it.id}.toSet()))}){Text(tr("Save","保存"))}},text={
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(g.title,style=MaterialTheme.typography.titleMedium)
            Text(tr("Links do not change task dates, lists or Sheet rows.","連携は日付・リスト・Sheets行を変更しません。"),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text(tr("Search tasks","タスクを検索"))},singleLine=true)
            Text(selected.size.toString()+" "+tr("selected","件選択"),style=MaterialTheme.typography.labelMedium)
            LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=24.dp)){
                items(visible,key={it.id}){task->Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(task.id in selected,{on->selected=if(on)selected+task.id else selected-task.id});Column(Modifier.weight(1f)){Text(task.displayTitle(),maxLines=2,overflow=TextOverflow.Ellipsis);Text(if(task.unscheduled)tr("Unscheduled","日付なし")else task.date.toString(),style=MaterialTheme.typography.bodySmall)}}}
            }
        }
    })
}
