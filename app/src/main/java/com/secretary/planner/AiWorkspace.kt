package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import java.time.LocalDate

private fun AiScope.label()=when(this){
    AiScope.TODAY->tr("Today's tasks","今日のタスク")
    AiScope.BACKLOG->tr("Backlog & upcoming","未計画・今後の予定")
    AiScope.GOALS->tr("Goals","目標")
    AiScope.STATS->tr("Statistics (14 days)","統計（14日間）")
    AiScope.CHECKINS->tr("Energy & sleep (no notes)","活力・睡眠（メモなし）")
    AiScope.LISTS->tr("Reference lists","参考リスト")
}
@Composable internal fun AiWorkspace(state:State,models:List<ChatModel>,selected:String?,select:(String)->Unit,connectionBusy:Boolean,asking:Boolean,setAsking:(Boolean)->Unit,loadModels:()->Unit,infer:suspend(String,JSONArray,String)->String,applyProposal:(AiProposal,Set<Int>)->Boolean){
    val scope=rememberCoroutineScope()
    var prompt by remember{mutableStateOf("")}
    var scopes by remember{mutableStateOf(setOf(AiScope.TODAY))}
    var sharingOpen by remember{mutableStateOf(false)}
    var modelMenu by remember{mutableStateOf(false)}
    var history by remember{mutableStateOf<List<AiTurn>>(emptyList())}
    var proposal by remember{mutableStateOf<AiProposal?>(null)}
    var review by remember{mutableStateOf(false)}
    var approved by remember{mutableStateOf<Set<Int>>(emptySet())}
    var status by remember{mutableStateOf("")}
    var error by remember{mutableStateOf(false)}
    val disabled=connectionBusy||asking
    val day=LocalDate.now()
    val latestState by rememberUpdatedState(state)
    val latestApply by rememberUpdatedState(applyProposal)
    fun send(){
        val model=selected?:return
        val question=prompt.trim();if(question.isEmpty()||disabled)return
        val snapshot=state
        val data=AiPlanner.context(snapshot,scopes,day)
        val input=AiPlanner.input(question,data,history,appLanguage)
        val language=if(appLanguage=="ja")"Japanese" else "English"
        setAsking(true);status="";error=false;proposal=null;approved=emptySet();prompt=""
        scope.launch{
            try{
                val raw=infer(model,input,AiPlanner.instructions+"\nReply language: "+language)
                val result=AiPlanner.parse(raw,data,day)
                history=(history+AiTurn(question,result.answer)).takeLast(8)
                proposal=result
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=true;status=if(e is ChatAuthError)e.message.orEmpty()else tr("AI request failed: ","AIリクエスト失敗：")+e.javaClass.simpleName;prompt=question}
            finally{setAsking(false)}
        }
    }
    ElevatedCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("AI workspace","AIワークスペース"),style=MaterialTheme.typography.titleLarge)
            if(models.isEmpty()){
                Text(tr("Load the models available to your connected ChatGPT account.","接続したChatGPTアカウントの利用可能モデルを取得してください。"),style=MaterialTheme.typography.bodySmall)
                Button(onClick=loadModels,enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Load models","モデルを取得"))}
            }else Box{
                OutlinedButton(onClick={modelMenu=true},enabled=!disabled,modifier=Modifier.fillMaxWidth()){
                    Text(models.find{it.slug==selected}?.name?:tr("Select model","モデル選択"),Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)
                }
                DropdownMenu(modelMenu,{modelMenu=false}){models.forEach{m->DropdownMenuItem(text={Text(m.name)},onClick={select(m.slug);modelMenu=false})}}
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(tr("Data shared per request","送信するデータ"),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                TextButton(onClick={sharingOpen=true},enabled=!disabled){Text(tr("Choose","選択")+" (\${scopes.size})")}
            }
            Text(if(scopes.isEmpty())tr("No planner data selected.","予定データは未選択です。")else scopes.sortedBy{it.ordinal}.joinToString(" · "){it.label()},style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("Selected data and recent messages are sent to OpenAI when you press Send. No credentials, raw spreadsheet rows or check-in notes are included.","送信時に選択したデータと最近の会話をOpenAIへ送ります。認証情報・元の行データ・振り返りメモは含めません。"),style=MaterialTheme.typography.bodySmall)
            if(history.isEmpty()){
                OutlinedButton(onClick={prompt=tr("Analyze today's workload and suggest priorities.","今日の作業量を分析し優先順位を提案して。")},enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Analyze my day","今日を分析"))}
                OutlinedButton(onClick={prompt=tr("Propose a realistic schedule for my remaining tasks, including recovery breaks.","残りのタスクと休憩の現実的な計画を提案して。")},enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Plan my day","今日の計画を提案"))}
            }
            history.takeLast(4).forEach{turn->
                HorizontalDivider()
                Text(tr("You","あなた"),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                Text(turn.question)
                Text("Secretary AI",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                SelectionContainer{Text(turn.answer)}
            }
            proposal?.let{result->
                result.warning?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
                if(result.changes.isNotEmpty())Button(onClick={review=true;approved=emptySet()},enabled=!disabled,modifier=Modifier.fillMaxWidth()){
                    Text(tr("Review proposed changes","変更提案を確認")+" (\${result.changes.size})")
                }
            }
            OutlinedTextField(prompt,{prompt=it.take(4000)},label={Text(tr("Ask Secretary","Secretaryに質問"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=6,enabled=!disabled)
            Button(onClick={send()},enabled=!disabled&&selected!=null&&prompt.isNotBlank(),modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Send,null);Spacer(Modifier.width(8.dp));Text(tr("Send","送信"))}
            if(asking)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(status.isNotBlank())Text(status,color=if(error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            if(history.isNotEmpty())TextButton(onClick={history=emptyList();proposal=null;approved=emptySet();status=""},enabled=!disabled){Text(tr("Clear conversation","会話をクリア"))}
        }
    }
    if(sharingOpen)AlertDialog(onDismissRequest={sharingOpen=false},title={Text(tr("Choose data to share","送信するデータを選択"))},text={
        Column{
            AiScope.entries.forEach{item->Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(item in scopes,{on->scopes=if(on)scopes+item else scopes-item})
                Text(item.label())
            }}
            Text(tr("Large collections are limited to a bounded selection. Counts indicate when data is incomplete.","大きなリストは一部のみ送信されます。件数で省略を表示します。"),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={sharingOpen=false}){Text(tr("Done","完了"))}})
    val result=proposal
    if(review&&result!=null)AlertDialog(onDismissRequest={review=false},title={Text(tr("Approve task changes","タスク変更を承認"))},text={
        LazyColumn(Modifier.heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            item{Text(tr("Select the changes to apply. Nothing is applied automatically.","適用する変更を選択してください。自動適用はありません。"),style=MaterialTheme.typography.bodySmall)}
            itemsIndexed(result.changes){index,change->
                val existing=change.before
                val stale=existing!=null&&latestState.tasks.find{it.id==existing.id}!=existing
                Row(verticalAlignment=Alignment.Top){
                    Checkbox(index in approved,{on->approved=if(on)approved+index else approved-index},enabled=!stale)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(if(existing==null)tr("Create task","タスク作成")else tr("Update task","タスク更新"),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium)
                        if(existing!=null)Text(tr("Before: ","変更前：")+describeAiTask(existing),style=MaterialTheme.typography.bodySmall)
                        Text(tr("After: ","変更後：")+describeAiTask(change.after))
                        if(change.reason.isNotBlank())Text(change.reason,style=MaterialTheme.typography.bodySmall)
                        if(stale)Text(tr("Task changed. Generate a new proposal.","タスクが変更されました。再提案してください。"),color=MaterialTheme.colorScheme.error)
                    }
                }
                HorizontalDivider()
            }
        }
    },confirmButton={Button(enabled=approved.isNotEmpty(),onClick={
        val count=approved.size
        val applied=latestApply(result,approved)
        review=false;error=!applied
        status=if(applied)tr("Applied changes: ","適用した変更：")+count else tr("Data changed. Generate a new proposal.","データが変更されました。再提案してください。")
        if(applied)proposal=null
        approved=emptySet()
    }){Text(tr("Apply selected","選択した変更を適用"))}},dismissButton={TextButton(onClick={review=false}){Text(tr("Cancel","キャンセル"))}})
}
private fun describeAiTask(t:Task):String{
    val schedule=if(t.unscheduled)tr("Unscheduled","日付なし")else t.date.toString()+(t.time?.let{" "+it.toString()}?:"")
    return listOf(t.title,t.english.takeIf{it.isNotBlank()}?: "",schedule,minutesLabel(t.minutes),t.area.display(),tr("Priority","優先度")+" "+t.priority).filter{it.isNotBlank()}.joinToString(" · ")
}
