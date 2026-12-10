package com.secretary.planner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDate

// Stable source names are used for sync. English labels are presentation only.
internal fun referenceLabel(name:String):String=if(appLanguage=="ja")name else when(name){
    "買い物"->"Shopping"
    "アイデア"->"Ideas"
    "思考"->"Thoughts"
    "ゲーム"->"Games"
    "本"->"Books"
    "日本語を知ったら"->"When I know Japanese"
    "日本に居たら"->"When I'm in Japan"
    "ライブで聞きたい歌手"->"Artists to see live"
    "映画"->"Movies"
    "色々メディア"->"Other media"
    "VN"->"Visual novels"
    "可能な買い物"->"Potential purchases"
    "方向"->"Directions"
    "学ぶ"->"Things to learn"
    "歌いたい曲"->"Songs to sing"
    "料理したい物"->"Things to cook"
    "英語映画"->"English movies"
    "描きたいキャラ"->"Characters to draw"
    "中国の作品"->"Chinese works"
    "ドラマ"->"TV series"
    else->name
}
internal fun newReferenceItem(list:String,listId:String,title:String,english:String=""):Task{
    require(list !in setOf("タスク","宿題")&&title.isNotBlank())
    return Task(title=title.trim(),english=english.trim(),date=LocalDate.of(1970,1,1),minutes=0,unscheduled=true,source=mapOf("Список" to list,"ID списка (источник)" to listId))
}
@Composable internal fun ReferenceLists(entries:List<Task>,pending:Set<String>,modifier:Modifier=Modifier,onExit:()->Unit,save:(Task)->Unit,remove:(Task)->Unit){
    var selected by remember{mutableStateOf<String?>(null)}
    var query by remember{mutableStateOf("")}
    var showDone by remember{mutableStateOf(false)}
    var editorOpen by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf<Task?>(null)}
    // Keep an opened list available even if its final item is removed.
    val known=remember{mutableStateMapOf<String,String>()}
    val groups=remember(entries){entries.groupBy{it.listName()}}
    LaunchedEffect(groups){
        groups.forEach{(name,rows)->known[name]=rows.firstNotNullOfOrNull{it.source["ID списка (источник)"]?.takeIf(String::isNotBlank)}?:known[name].orEmpty()}
    }
    fun back(){if(selected!=null){selected=null;query="";showDone=false}else onExit()}
    BackHandler{back()}
    Column(modifier.fillMaxSize()){
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick={back()}){Icon(Icons.Default.ArrowBack,tr("Back","戻る"))}
            Column(Modifier.weight(1f)){
                Text(selected?.let(::referenceLabel)?:tr("Lists","リスト"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                if(selected==null)Text(tr("Saved collections · separate from your plan","保存したリスト・予定とは別"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(selected!=null)IconButton(onClick={editing=null;editorOpen=true}){Icon(Icons.Default.Add,tr("Add item","項目を追加"))}
        }
        if(selected==null){
            val names=(groups.keys+known.keys).distinct().sortedWith(compareBy<String>{if(it=="買い物")0 else 1}.thenBy{referenceLabel(it).lowercase()})
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(horizontal=18.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(names.isEmpty())item{Text(tr("Your imported reference lists will appear here.","インポートしたリストがここに表示されます。"),modifier=Modifier.padding(12.dp))}
                items(names,key={it}){name->
                    Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth().clickable{selected=name;query="";showDone=false}){
                        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Icon(Icons.Default.FolderOpen,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(referenceLabel(name),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                            Icon(Icons.Default.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }else{
            val all=groups[selected].orEmpty()
            val visible=remember(all,query,showDone){all.filter{(showDone||!it.isDone(it.date))&&(it.title.contains(query,ignoreCase=true)||it.english.contains(query,ignoreCase=true))}.sortedWith(compareBy<Task>{it.isDone(it.date)}.thenBy{it.source["Порядок"]?.toLongOrNull()?:Long.MAX_VALUE}.thenBy{it.title.lowercase()})}
            OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),singleLine=true,shape=RoundedCornerShape(24.dp),placeholder={Text(tr("Find an item","項目を検索"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(query.isNotBlank())IconButton(onClick={query=""}){Icon(Icons.Default.Close,tr("Clear","クリア"))}})
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Text(tr("Show completed","完了済みを表示"),style=MaterialTheme.typography.bodyMedium)
                Switch(showDone,{showDone=it})
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(visible.isEmpty())item{Text(tr("No items to show","表示する項目がありません"),modifier=Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(visible,key={it.id}){entry->
                    Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.padding(horizontal=4.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                            val done=entry.isDone(entry.date)
                            Checkbox(checked=done,onCheckedChange={checked->save(entry.copy(completed=if(checked)entry.completed+entry.date else entry.completed-entry.date))})
                            Column(Modifier.weight(1f).clickable{editing=entry;editorOpen=true}.padding(vertical=8.dp)){
                                Text(entry.displayTitle(),textDecoration=if(done)TextDecoration.LineThrough else null)
                                if(entry.id in pending)Text(tr("Pending sync","同期待ち"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            var menu by remember{mutableStateOf(false)}
                            Box{
                                IconButton(onClick={menu=true}){Icon(Icons.Default.MoreVert,tr("Item actions","項目の操作"))}
                                DropdownMenu(menu,{menu=false}){
                                    DropdownMenuItem(text={Text(tr("Edit","編集"))},onClick={menu=false;editing=entry;editorOpen=true})
                                    DropdownMenuItem(text={Text(tr("Delete","削除"))},onClick={menu=false;remove(entry)})
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if(editorOpen&&selected!=null){
        val name=selected!!
        var title by remember(editing){mutableStateOf(editing?.title.orEmpty())}
        var english by remember(editing){mutableStateOf(editing?.english.orEmpty())}
        AlertDialog(onDismissRequest={editorOpen=false},title={Text(if(editing==null)tr("Add item","項目を追加")else tr("Edit item","項目を編集"))},text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(referenceLabel(name),style=MaterialTheme.typography.labelLarge)
                OutlinedTextField(title,{title=it},label={Text(tr("Name","名前"))},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(english,{english=it},label={Text(tr("English translation / notes","英語訳・メモ"))},modifier=Modifier.fillMaxWidth())
            }
        },confirmButton={TextButton(enabled=title.isNotBlank(),onClick={
            val row=editing?.copy(title=title.trim(),english=english.trim())?:newReferenceItem(name,known[name].orEmpty(),title,english)
            save(row);editorOpen=false
        }){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick={editorOpen=false}){Text(tr("Cancel","キャンセル"))}})
    }
}
