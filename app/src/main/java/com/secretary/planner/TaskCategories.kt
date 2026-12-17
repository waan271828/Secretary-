package com.secretary.planner

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.util.UUID

// Existing custom category strings remain stable keys even after a rename.
data class TaskCategory(val key:String, val name:String="", val hidden:Boolean=false) {
    val area get() = Area.entries.find { it.name==key } ?: Area.OTHER
    val custom get() = key.removePrefix("@").takeIf { key.startsWith("@") }.orEmpty()
    fun label() = name.ifBlank { custom.ifBlank { area.display() } }
    fun json() = JSONObject().put("key",key).put("name",name).put("hidden",hidden)
    companion object {
        fun read(o:JSONObject) = TaskCategory(o.getString("key"),o.optString("name"),o.optBoolean("hidden"))
    }
}

internal fun categoryKey(area:Area,custom:String) = if(custom.isBlank()) area.name else "@"+custom
internal fun Task.categoryKey() = categoryKey(area,details.category)
internal fun Task.categoryLabel(options:List<TaskCategory>) =
    options.find { it.key==categoryKey() }?.label() ?: categoryLabel()

internal fun State.taskOptions(prefs:SharedPreferences):List<TaskCategory> {
    val base=taskCategories ?: run {
        val hidden=prefs.getStringSet("hiddenCategories",emptySet()).orEmpty()
        Area.entries.map { TaskCategory(it.name,hidden=it.name in hidden) } +
            categories(prefs.getString("categories","").orEmpty()).map { TaskCategory("@"+it,it) }
    }
    val used=tasks.filter { it.isActionable() }.map { it.categoryKey() }.distinct()
    val known=base.map { it.key }.toSet()
    return base + used.filterNot { it in known }.map { TaskCategory(it,hidden=true) }
}

internal fun State.removeCategory(options:List<TaskCategory>,key:String,target:TaskCategory?):State {
    val kept=options.filterNot { it.key==key }
    require(kept.any { !it.hidden && it.area!=Area.REST })
    require(target==null || target in kept)
    return copy(taskCategories=kept,tasks=tasks.map { task ->
        if (!task.isActionable() || task.categoryKey()!=key) task else {
            requireNotNull(target)
            task.copy(area=target.area,details=task.details.copy(category=target.custom))
        }
    })
}

@Composable internal fun TaskCategorySettings(state:State,options:List<TaskCategory>,save:(State)->Boolean) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    val counts=remember(state.tasks){state.tasks.filter { it.isActionable() }.groupingBy { it.categoryKey() }.eachCount()}
    val current=options.find { it.key==editing }
    fun finish() { editing=null; deleting=false; destination=null }
    fun update(items:List<TaskCategory>) = save(state.copy(taskCategories=items))
    fun move(index:Int,to:Int) {
        if(to in options.indices) update(options.toMutableList().apply { add(to,removeAt(index)) })
    }
    androidx.activity.compose.BackHandler(enabled=editing!=null) {
        if(deleting) deleting=false else finish()
    }
    val editor:@Composable ()->Unit = {
        val clean=name.trim()
        val duplicate=options.any { it.key!=editing && it.label().equals(clean,true) }
        Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            OutlinedTextField(name,{name=it},Modifier.weight(1f),singleLine=true,
                label={Text(tr("Category","カテゴリ"))},isError=duplicate)
            MotionIconButton({
                val next=if(current==null) {
                    val id=if(options.any { it.key=="@"+clean }) "@"+UUID.randomUUID() else "@"+clean
                    options+TaskCategory(id,clean)
                } else options.map { if(it==current && clean!=it.label()) it.copy(name=clean) else it }
                if(update(next)) finish()
            },enabled=clean.isNotEmpty() && !duplicate){Icon(Icons.Default.Check,tr("Save","保存"))}
            MotionIconButton({finish()}){Icon(Icons.Default.Close,tr("Cancel","キャンセル"))}
        }
        if(duplicate) Text(tr("Name already in use","この名前は使用中です"),color=MaterialTheme.colorScheme.error)
    }
    Column {
        Text(tr("Task categories","タスクのカテゴリ"),style=MaterialTheme.typography.titleLarge)
        if(editing=="") editor() else MotionTextButton({name="";editing=""},enabled=editing==null) {
            Icon(Icons.Default.Add,null)
            Text(tr("Add category","カテゴリを追加"))
        }
        options.forEachIndexed { index,item ->
            val count=counts[item.key] ?: 0
            val canRemove=options.any { it!=item && !it.hidden && it.area!=Area.REST }
            key(item.key) {
                HorizontalDivider()
                if(item!=current) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text(item.label(),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,
                            color=if(item.hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        Text(count.toString(),style=MaterialTheme.typography.bodySmall)
                        MotionIconButton({update(options.map { if(it==item) it.copy(hidden=!it.hidden) else it })},
                            enabled=editing==null && (item.hidden || canRemove)){
                            if(item.hidden) Icon(Icons.Default.VisibilityOff,tr("Show","表示"))
                            else Icon(Icons.Default.Visibility,tr("Hide","非表示"))
                        }
                        MotionIconButton({editing=item.key;name=item.label()},enabled=editing==null){
                            Icon(Icons.Default.Edit,tr("Rename","名前を変更"))
                        }
                    }
                } else if(!deleting) {
                    editor()
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        MotionIconButton({move(index,index-1)},enabled=index>0){Icon(Icons.Default.ArrowUpward,tr("Move up","上へ"))}
                        MotionIconButton({move(index,index+1)},enabled=index<options.lastIndex){Icon(Icons.Default.ArrowDownward,tr("Move down","下へ"))}
                        MotionTextButton({deleting=true;destination=null},enabled=canRemove){Text(tr("Delete","削除"))}
                    }
                    if(!canRemove)Text(tr("Keep at least one visible work category.","作業カテゴリを1つ以上表示してください。"),style=MaterialTheme.typography.bodySmall)
                } else {
                    Text(tr("Delete","削除")+" · "+item.label(),style=MaterialTheme.typography.titleMedium)
                    val target=options.find { it.key==destination && it!=item && !it.hidden }
                    if(count>0) {
                        Text(tr("Move tasks to","タスクの移動先")+" ($count)")
                        options.filter { it!=item && !it.hidden }.forEach { other ->
                            MotionTextButton({destination=other.key},Modifier.fillMaxWidth()) {
                                RadioButton(destination==other.key,null)
                                Text(other.label(),Modifier.weight(1f))
                            }
                        }
                    } else Text(tr("No tasks","タスクなし"))
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                        MotionTextButton({deleting=false}){Text(tr("Cancel","キャンセル"))}
                        MotionTextButton({
                            if(save(state.removeCategory(options,item.key,target))) finish()
                        },enabled=canRemove && (count==0 || target!=null),
                            colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)){
                            Text(tr("Delete","削除"))
                        }
                    }
                }
            }
        }
        HorizontalDivider()
    }
}
