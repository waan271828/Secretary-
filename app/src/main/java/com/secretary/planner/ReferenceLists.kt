package com.secretary.planner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
    "買い物"->tr("Shopping","買い物")
    "アイデア"->tr("Ideas","アイデア")
    "思考"->tr("Thoughts","思考")
    "ゲーム"->tr("Games","ゲーム")
    "本"->tr("Books","本")
    "日本語を知ったら"->tr("When I know Japanese","日本語を知ったら")
    "日本に居たら"->tr("When I'm in Japan","日本に居たら")
    "ライブで聞きたい歌手"->tr("Artists to see live","ライブで聞きたい歌手")
    "映画"->tr("Movies","映画")
    "色々メディア"->tr("Other media","色々メディア")
    "VN"->tr("Visual novels","VN")
    "可能な買い物"->tr("Potential purchases","可能な買い物")
    "方向"->tr("Directions","方向")
    "学ぶ"->tr("Things to learn","学ぶ")
    "歌いたい曲"->tr("Songs to sing","歌いたい曲")
    "料理したい物"->tr("Things to cook","料理したい物")
    "英語映画"->tr("English movies","英語映画")
    "描きたいキャラ"->tr("Characters to draw","描きたいキャラ")
    "中国の作品"->tr("Chinese works","中国の作品")
    "ドラマ"->tr("TV series","ドラマ")
    else->name
}
internal fun newReferenceItem(list:String,listId:String,title:String,english:String=""):Task{
    require(list !in setOf("タスク","宿題")&&title.isNotBlank())
    return Task(title=title.trim(),english=english.trim(),date=LocalDate.of(1970,1,1),minutes=0,unscheduled=true,source=mapOf("Список" to list,"ID списка (источник)" to listId))
}
@Composable internal fun ReferenceLists(entries:List<Task>,catalog:Map<String,CollectionRecord>,order:List<String>,pending:Set<String>,pendingLists:Set<String>,conflicts:List<CollectionConflict>,catalogSupported:Boolean?,modifier:Modifier=Modifier,onExit:()->Unit,createTask:(Task)->Unit,saveOrder:(List<String>)->Unit,save:(Task)->Unit,remove:(Task)->Unit,changeCollection:(CollectionRecord)->Unit,resolveCollection:(CollectionConflict,Boolean)->Unit){
    var selected by remember{mutableStateOf<String?>(null)}
    var query by remember{mutableStateOf("")}
    var showDone by remember{mutableStateOf(false)}
    var editorOpen by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf<Task?>(null)}
    var collectionEditor by remember{mutableStateOf(false)}
    var editingCollection by remember{mutableStateOf<CollectionRecord?>(null)}
    var deleteCollection by remember{mutableStateOf<CollectionRecord?>(null)}
    var archived by remember{mutableStateOf(false)}
    var conflictOpen by remember{mutableStateOf(false)}
    var reorderOpen by remember{mutableStateOf(false)}
    val groups=remember(entries){entries.groupBy{it.collectionKey()}}
    val current=selected?.let{catalog[it]}
    LaunchedEffect(selected,catalog){if(selected!=null&&(current==null||current.deleted)){selected=null;query=""}}
    fun back(){if(selected!=null){selected=null;query="";showDone=false}else onExit()}
    BackHandler{back()}
    Column(modifier.fillMaxSize()){
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            MotionIconButton(onClick={back()}){Icon(Icons.Default.ArrowBack,tr("Back","戻る"))}
            Column(Modifier.weight(1f)){
                Text(current?.displayName()?:tr("Lists","リスト"),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Medium)
            }
            if(selected!=null){
                MotionIconButton(onClick={editing=null;editorOpen=true}){Icon(Icons.Default.Add,tr("Add item","項目を追加"))}
            }else {
                if(!archived)MotionIconButton(onClick={reorderOpen=true}){Icon(Icons.Default.DragHandle,tr("Reorder lists","リストの並べ替え"))}
                MotionIconButton(onClick={editingCollection=null;collectionEditor=true}){Icon(Icons.Default.Add,tr("New list","新しいリスト"))}
            }
        }
        if(selected==null){
            val records=orderedCollections(catalog.values.filter{it.deleted==archived},order)
            if(catalogSupported==false&&pendingLists.isNotEmpty())Text(tr("List changes saved locally. Update Apps Script to sync them.","リストの変更は端末に保存されています。同期にはApps Scriptの更新が必要です。"),Modifier.padding(horizontal=18.dp),style=MaterialTheme.typography.bodySmall)
            if(conflicts.isNotEmpty())MotionTextButton(onClick={conflictOpen=true},modifier=Modifier.padding(horizontal=18.dp)){Text(tr("Review list conflicts","リストの競合を確認")+" (${conflicts.size})")}
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                MotionFilterChip(!archived,{archived=false},label={Text(tr("Lists","リスト"))})
                MotionFilterChip(archived,{archived=true},label={Text(tr("Deleted","削除済み"))})
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(horizontal=18.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(records.isEmpty())item{Text(if(archived)tr("No deleted lists","削除済みリストはありません")else tr("Tap + to create a list","＋を押してリストを作成"),modifier=Modifier.padding(12.dp))}
                items(records,key={it.id}){record->
                    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth().clickable(enabled=!record.deleted){selected=record.id;query="";showDone=false}){
                        Row(Modifier.padding(start=16.dp,top=2.dp,bottom=2.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Icon(Icons.Outlined.Folder,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f)){
                                Text(record.displayName(),style=MaterialTheme.typography.titleMedium)
                                if(record.id in pendingLists)Text(tr("Pending sync","同期待ち"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if(record.deleted)MotionTextButton(onClick={changeCollection(record.copy(deleted=false))}){Text(tr("Restore","復元"))}
                            else {
                                var menu by remember{mutableStateOf(false)}
                                Box{
                                    MotionIconButton(onClick={menu=true}){Icon(Icons.Outlined.MoreHoriz,tr("List actions","リストの操作"))}
                                    DropdownMenu(menu,{menu=false}){
                                        DropdownMenuItem(text={Text(tr("Rename","名前を変更"))},onClick={menu=false;editingCollection=record;collectionEditor=true})
                                        DropdownMenuItem(text={Text(tr("Delete list","リストを削除"))},onClick={menu=false;deleteCollection=record})
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }else{
            val all=groups[selected].orEmpty()
            val visible=remember(all,query,showDone){all.filter{(showDone||!it.isDone(it.date))&&(it.title.contains(query,ignoreCase=true)||it.english.contains(query,ignoreCase=true))}.sortedWith(compareBy<Task>{it.isDone(it.date)}.thenBy{it.source["Порядок"]?.toLongOrNull()?:Long.MAX_VALUE}.thenBy{it.title.lowercase()})}
            OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth().padding(horizontal=18.dp),singleLine=true,shape=RoundedCornerShape(24.dp),placeholder={Text(tr("Find an item","項目を検索"))},leadingIcon={Icon(Icons.Default.Search,null)},trailingIcon={if(query.isNotBlank())MotionIconButton(onClick={query=""}){Icon(Icons.Default.Close,tr("Clear","クリア"))}})
            Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Text(tr("Show completed","完了済みを表示"),style=MaterialTheme.typography.bodyMedium)
                TouchSwitch(showDone,{showDone=it})
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(start=18.dp,end=18.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                if(visible.isEmpty())item{Text(tr("No items to show","表示する項目がありません"),modifier=Modifier.padding(12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
                items(visible,key={it.id}){entry->
                    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth()){
                        Row(Modifier.padding(horizontal=4.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                            val done=entry.isDone(entry.date)
                            Checkbox(checked=done,onCheckedChange={checked->save(entry.copy(completed=if(checked)entry.completed+entry.date else entry.completed-entry.date))})
                            Column(Modifier.weight(1f).clickable{editing=entry;editorOpen=true}.padding(vertical=8.dp)){
                                Text(entry.displayTitle(),textDecoration=if(done)TextDecoration.LineThrough else null)
                                if(entry.id in pending)Text(tr("Pending sync","同期待ち"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            var menu by remember{mutableStateOf(false)}
                            Box{
                                MotionIconButton(onClick={menu=true}){Icon(Icons.Outlined.MoreHoriz,tr("Item actions","項目の操作"))}
                                DropdownMenu(menu,{menu=false}){
                                    DropdownMenuItem(text={Text(tr("Create task","タスクを作成"))},onClick={menu=false;createTask(entry)})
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
    if(editorOpen&&current!=null){
        val record=current
        val name=record.sourceName
        var title by remember(editing){mutableStateOf(editing?.title.orEmpty())}
        var english by remember(editing){mutableStateOf(editing?.english.orEmpty())}
        val changed = editing?.let { original -> entries.find { it.id == original.id } != original } == true
        SecretaryPanel(onDismissRequest={editorOpen=false},title={Text(if(editing==null)tr("Add item","項目を追加")else tr("Edit item","項目を編集"))},text={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(record.displayName(),style=MaterialTheme.typography.labelLarge)
                if (changed) Text(tr("This item changed. Reopen it to edit the latest version.","項目が変更されました。開き直して最新版を編集してください。"),color=MaterialTheme.colorScheme.error)
                OutlinedTextField(title,{title=it},label={Text(tr("Name","名前"))},modifier=Modifier.fillMaxWidth())
                OutlinedTextField(english,{english=it},label={Text(tr("Notes","英語訳・メモ"))},modifier=Modifier.fillMaxWidth())
            }
        },confirmButton={MotionTextButton(enabled=title.isNotBlank() && !changed,onClick={
            val row=editing?.copy(title=title.trim(),english=english.trim())?:newReferenceItem(name,record.sourceId(),title,english)
            save(row);editorOpen=false
        }){Text(tr("Save","保存"))}},dismissButton={MotionTextButton(onClick={editorOpen=false}){Text(tr("Cancel","キャンセル"))}})
    }

    if(reorderOpen) ListOrderDialog(orderedCollections(catalog.values.filterNot{it.deleted},order),{reorderOpen=false},{ids->saveOrder(ids+order.filter{it !in ids});reorderOpen=false})
    if(collectionEditor){
        val original=editingCollection
        var name by remember(original){mutableStateOf(original?.displayName().orEmpty())}
        val valid=CollectionCatalog.validName(name)&&catalog.values.none{it.id!=original?.id&&!it.deleted&&it.displayName().equals(name.trim(),ignoreCase=true)}
        SecretaryPanel(onDismissRequest={collectionEditor=false},title={Text(if(original==null)tr("New list","新しいリスト")else tr("Rename list","リストの名前を変更"))},text={
            OutlinedTextField(name,{name=it.take(100)},label={Text(tr("List name","リスト名"))},singleLine=true,modifier=Modifier.fillMaxWidth(),isError=name.isNotBlank()&&!valid)
        },confirmButton={MotionTextButton(enabled=valid,onClick={changeCollection(original?.copy(name=name.trim())?:CollectionCatalog.create(name));collectionEditor=false;archived=false}){Text(tr("Save","保存"))}},dismissButton={MotionTextButton(onClick={collectionEditor=false}){Text(tr("Cancel","キャンセル"))}})
    }
    deleteCollection?.let{record->
        AlertDialog(onDismissRequest={deleteCollection=null},title={Text(tr("Delete list?","リストを削除しますか？"))},text={Text(record.displayName()+"\n\n"+tr("The list and its items will be hidden. You can restore them from Deleted lists.","リストと項目は非表示になります。削除済みリストから復元できます。"))},confirmButton={MotionTextButton(onClick={changeCollection(record.copy(deleted=true));deleteCollection=null;if(selected==record.id)selected=null}){Text(tr("Delete","削除"))}},dismissButton={MotionTextButton(onClick={deleteCollection=null}){Text(tr("Cancel","キャンセル"))}})
    }
    if(conflictOpen)AlertDialog(onDismissRequest={conflictOpen=false},title={Text(tr("List conflicts","リストの競合"))},text={
        LazyColumn(Modifier.heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            items(conflicts,key={it.id}){conflict->
                val local=catalog[conflict.id]
                fun label(record:CollectionRecord?)=record?.let{it.displayName()+(if(it.deleted)" ("+tr("Deleted","削除済み")+")" else "")}?:tr("Missing","見つかりません")
                Text(tr("Local: ","端末：")+label(local))
                Text(tr("Sheet: ","シート：")+label(conflict.remote))
                Row{
                    MotionTextButton(onClick={resolveCollection(conflict,true)}){Text(tr("Keep local","端末を保持"))}
                    MotionTextButton(onClick={resolveCollection(conflict,false)}){Text(tr("Use sheet","シートを使用"))}
                }
                HorizontalDivider()
            }
        }
    },confirmButton={MotionTextButton(onClick={conflictOpen=false}){Text(tr("Close","閉じる"))}})
}
