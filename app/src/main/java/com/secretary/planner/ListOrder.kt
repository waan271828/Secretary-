package com.secretary.planner
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

internal fun orderedCollections(records:Collection<CollectionRecord>,order:List<String>):List<CollectionRecord>{
    val rank=order.withIndex().associate{it.value to it.index}
    return records.sortedWith(compareBy<CollectionRecord>{rank[it.id]?:Int.MAX_VALUE}.thenBy{if(it.sourceName=="買い物")0 else 1}.thenBy{it.sourceName.lowercase()})
}
internal fun moveList(ids:List<String>,id:String,step:Int):List<String>{
    val index=ids.indexOf(id)
    if(index<0)return ids
    val target=(index+step).coerceIn(0,ids.lastIndex)
    if(index==target)return ids
    return ids.toMutableList().apply{add(target,removeAt(index))}
}
@Composable internal fun ListOrderDialog(records:List<CollectionRecord>,dismiss:()->Unit,save:(List<String>)->Unit){
    val lookup=records.associateBy{it.id}
    var order by remember{mutableStateOf(records.map{it.id})}
    val rowPx=with(LocalDensity.current){56.dp.toPx()}
    val latestOrder by rememberUpdatedState(order)
    val move:(String,Int)->Unit={id,step->order=moveList(order,id,step)}
    val latestMove by rememberUpdatedState(move)
    AlertDialog(onDismissRequest=dismiss,title={Text(tr("Reorder lists","リストの並べ替え"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(tr("Drag the handle or use the arrows.","ハンドルをドラッグするか、矢印で移動します。"),style=MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.heightIn(max=400.dp)){
                items(order,key={it}){id->
                    Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(Icons.Default.DragHandle,tr("Drag to reorder","ドラッグして並べ替え"),Modifier.size(44.dp).pointerInput(id,rowPx){
                            var delta=0f
                            detectDragGestures(onDragStart={delta=0f},onDragEnd={delta=0f},onDragCancel={delta=0f}){change,amount->
                                change.consume();delta+=amount.y
                                while(delta>=rowPx){latestMove(id,1);delta-=rowPx}
                                while(delta<=-rowPx){latestMove(id,-1);delta+=rowPx}
                            }
                        })
                        Text(lookup[id]?.displayName()?:id,Modifier.weight(1f),maxLines=2)
                        MotionIconButton(enabled=latestOrder.firstOrNull()!=id,onClick={move(id,-1)}){Icon(Icons.Default.KeyboardArrowUp,tr("Move up","上へ移動"))}
                        MotionIconButton(enabled=latestOrder.lastOrNull()!=id,onClick={move(id,1)}){Icon(Icons.Default.KeyboardArrowDown,tr("Move down","下へ移動"))}
                    }
                    HorizontalDivider()
                }
            }
        }
    },confirmButton={MotionTextButton(onClick={save(order)}){Text(tr("Save","保存"))}},dismissButton={MotionTextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}})
}
