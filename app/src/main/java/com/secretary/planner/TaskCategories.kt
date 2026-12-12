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

@Composable internal fun CategoryManager(state:State,options:List<TaskCategory>,close:()->Unit,save:(State)->Boolean) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    val counts=remember(state.tasks){state.tasks.filter { it.isActionable() }.groupingBy { it.categoryKey() }.eachCount()}
    fun update(items:List<TaskCategory>) = save(state.copy(taskCategories=items))
    fun move(index:Int,to:Int) {
        if(to in options.indices) update(options.toMutableList().apply { add(to,removeAt(index)) })
    }
    SecretaryPanel(close,{Text(tr("Task categories","タスクのカテゴリ"))},text={
        Column {
            OutlinedButton({name="";editing=""},Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add,null)
                Text(tr("Add category","カテゴリを追加"))
            }
            options.forEachIndexed { index,item ->
                val canRemove=options.any { it!=item && !it.hidden && it.area!=Area.REST }
                Column(Modifier.padding(vertical=6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(item.label(),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        Text((counts[item.key] ?: 0).toString())
                        IconButton({editing=item.key;name=item.label()}) { Icon(Icons.Default.Edit,tr("Rename","名前を変更")) }
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                        IconButton({move(index,index-1)},enabled=index>0){Icon(Icons.Default.ArrowUpward,tr("Move up","上へ"))}
                        IconButton({move(index,index+1)},enabled=index<options.lastIndex){Icon(Icons.Default.ArrowDownward,tr("Move down","下へ"))}
                        IconButton({update(options.map { if(it==item) it.copy(hidden=!it.hidden) else it })},enabled=item.hidden || canRemove){
                            if(item.hidden) Icon(Icons.Default.VisibilityOff,tr("Show","表示"))
                            else Icon(Icons.Default.Visibility,tr("Hide","非表示"))
                        }
                        IconButton({removing=item.key;destination=null},enabled=canRemove){Icon(Icons.Default.Delete,tr("Delete","削除"))}
                    }
                }
                HorizontalDivider()
            }
            Text(tr("Keep at least one visible work category.","作業カテゴリを1つ以上表示してください。"),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(close){Text(tr("Done","完了"))}})
    editing?.let { key ->
        val clean=name.trim()
        val duplicate=options.any { it.key!=key && it.label().equals(clean,true) }
        AlertDialog(onDismissRequest={editing=null},title={Text(if(key.isEmpty())tr("Add category","カテゴリを追加") else tr("Rename","名前を変更"))},
            text={OutlinedTextField(name,{name=it},singleLine=true,label={Text(tr("Category","カテゴリ"))},isError=duplicate,
                supportingText={if(duplicate)Text(tr("Name already in use","この名前は使用中です"))})},
            confirmButton={TextButton({
                val next=if(key.isEmpty()) options+TaskCategory(if(options.any { it.key=="@"+clean }) "@"+UUID.randomUUID() else "@"+clean,clean)
                    else options.map { if(it.key==key) it.copy(name=clean) else it }
                if(update(next)) editing=null
            },enabled=clean.isNotEmpty() && !duplicate){Text(tr("Save","保存"))}},
            dismissButton={TextButton({editing=null}){Text(tr("Cancel","キャンセル"))}})
    }
    options.find { it.key==removing }?.let { item ->
        val count=counts[item.key] ?: 0
        val target=options.find { it.key==destination }
        SecretaryPanel({removing=null},{Text(tr("Delete","削除")+" · "+item.label())},text={
            if(count>0) Column {
                Text(tr("Move tasks to","タスクの移動先")+" ($count)")
                options.filter { it!=item && !it.hidden }.forEach { other ->
                    TextButton({destination=other.key},Modifier.fillMaxWidth()) {
                        RadioButton(destination==other.key,null)
                        Text(other.label(),Modifier.weight(1f))
                    }
                }
            } else Text(tr("No tasks","タスクなし"))
        },confirmButton={TextButton({
            if(save(state.removeCategory(options,item.key,target))) removing=null
        },enabled=count==0 || target!=null){Text(tr("Delete","削除"))}},
        dismissButton={TextButton({removing=null}){Text(tr("Cancel","キャンセル"))}})
    }
}
