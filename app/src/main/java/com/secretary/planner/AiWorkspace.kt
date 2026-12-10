package com.secretary.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
    AiScope.PROFILE->tr("Personal profile & memory","個人プロフィール・記憶")
    AiScope.SHARED_MEMORY->tr("Shared Sheets memory","Sheets共有メモリ")
}
@Composable internal fun AiWorkspace(subject:String,state:State,models:List<ChatModel>,selected:String?,select:(String)->Unit,connectionBusy:Boolean,asking:Boolean,setAsking:(Boolean)->Unit,loadModels:()->Unit,infer:suspend(String,JSONArray,String)->String,applyProposal:(AiProposal,Set<Int>)->Boolean){
    val scope=rememberCoroutineScope()
    var prompt by remember{mutableStateOf("")}
    var scopes by remember{mutableStateOf(setOf(AiScope.TODAY))}
    var sharingOpen by remember{mutableStateOf(false)}
    var modelMenu by remember{mutableStateOf(false)}
    val context=LocalContext.current
    val archive=remember(subject){AiMemoryStore(context,subject)}
    var sharedMemory by remember{mutableStateOf<List<SharedMemoryRecord>?>(null)}
    var sharedOpen by remember{mutableStateOf(false)}
    var memory by remember(subject){mutableStateOf(AiMemory())}
    var memoryLoaded by remember(subject){mutableStateOf(false)}
    var saving by remember{mutableStateOf(false)}
    var chatsOpen by remember{mutableStateOf(false)}
    var profileOpen by remember{mutableStateOf(false)}
    var deleteChat by remember{mutableStateOf<SavedAiChat?>(null)}
    var renameChat by remember{mutableStateOf<SavedAiChat?>(null)}
    var historyOpen by remember{mutableStateOf(false)}
    var shareHistory by remember{mutableStateOf(false)}
    val history=memory.active?.turns.orEmpty()
    var proposal by remember{mutableStateOf<AiProposal?>(null)}
    var review by remember{mutableStateOf(false)}
    var approved by remember{mutableStateOf<Set<Int>>(emptySet())}
    var status by remember{mutableStateOf("")}
    var error by remember{mutableStateOf(false)}
    val disabled=connectionBusy||asking||saving||!memoryLoaded
    val day=LocalDate.now()
    val latestState by rememberUpdatedState(state)
    val latestApply by rememberUpdatedState(applyProposal)
    LaunchedEffect(archive){
        try{memory=withContext(Dispatchers.IO){archive.load()};memoryLoaded=true}
        catch(e:CancellationException){throw e}
        catch(e:Exception){error=true;status=tr("Could not read saved AI data. Existing data was not overwritten.","保存済みAIデータを読み込めません。既存データは上書きしていません。")}
    }
    suspend fun persist(next:AiMemory):Boolean{
        val before=memory
        return try{
            if(withContext(Dispatchers.IO){archive.save(before,next)}){memory=next;true}
            else{error=true;status=tr("Saved conversations changed. Reopen AI and try again.","保存済み会話が変更されました。AI画面を開き直してください。");false}
        }catch(e:CancellationException){throw e}
        catch(e:Exception){error=true;status=tr("Could not save AI data. Previous data was kept.","AIデータを保存できません。以前のデータは保持されています。");false}
    }
    fun resetProposal(){proposal=null;approved=emptySet();review=false}
    fun saveMemory(next:AiMemory,after:()->Unit={}){
        if(disabled)return
        saving=true;status="";error=false
        scope.launch{try{if(persist(next))after()}finally{saving=false}}
    }
    fun loadShared(){
        if(disabled)return
        saving=true;status="";error=false
        scope.launch{
            try{
                val rows=withContext(Dispatchers.IO){
                    val connection=SheetsConnection(context)
                    if(!connection.configured)throw SheetsFailure("Connect Google Sheets first")
                    connection.fetchSharedMemory()
                }
                sharedMemory=rows
                scopes=scopes-AiScope.SHARED_MEMORY
                shareHistory=false
                sharedOpen=true
            }catch(e:CancellationException){throw e}
            catch(e:Exception){
                sharedMemory=null;scopes=scopes-AiScope.SHARED_MEMORY;shareHistory=false
                error=true;status=tr("Could not load shared memory. Check the Sheets connection and update Apps Script.","共有メモリを取得できません。Sheets接続とApps Scriptの更新を確認してください。")
            }finally{saving=false}
        }
    }
    fun send(){
        val model=selected?:return
        val question=prompt.trim();if(question.isEmpty()||disabled)return
        val snapshot=state
        val base=if(memory.active==null)memory.newChat()else memory
        if(base==null){error=true;status=tr("Conversation limit reached. Delete a saved chat first.","会話数の上限です。保存した会話を削除してください。");return}
        val chat=base.active?:return
        if(chat.turns.size>=MAX_AI_TURNS){error=true;status=tr("This chat is full. Start a new conversation.","この会話は上限に達しました。新しい会話を開始してください。");return}
        if(AiScope.SHARED_MEMORY in scopes&&sharedMemory==null){error=true;status=tr("Load and review shared memory first.","共有メモリを取得して確認してください。");return}
        val data=AiPlanner.context(snapshot,scopes,day,memory.profile,sharedMemory.orEmpty())
        val input=AiPlanner.input(question,data,if(shareHistory)chat.turns else emptyList(),appLanguage)
        val language=if(appLanguage=="ja")"Japanese" else "English"
        setAsking(true);status="";error=false;proposal=null;approved=emptySet();prompt=""
        scope.launch{
            try{
                val raw=infer(model,input,AiPlanner.instructions+"\nReply language: "+language)
                val result=AiPlanner.parse(raw,data,day)
                val updated=chat.append(AiTurn(question,result.answer))?:throw IllegalStateException("Conversation is full")
                val saved=persist(base.replace(updated))
                if(!saved){prompt=question;status=tr("Response received but not saved. ","応答を受信しましたが保存できませんでした。")+result.answer;return@launch}
                proposal=result
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=true;status=if(e is ChatAuthError)e.message.orEmpty()else tr("AI request failed: ","AIリクエスト失敗：")+e.javaClass.simpleName;prompt=question}
            finally{setAsking(false)}
        }
    }
    var controlsOpen by remember{mutableStateOf(false)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(memory.active?.title?.ifBlank{tr("New conversation","新しい会話")}?:tr("New conversation","新しい会話"),style=MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                FilledTonalButton(onClick={chatsOpen=true},enabled=!disabled,modifier=Modifier.weight(1f)){Icon(Icons.Outlined.History,null);Spacer(Modifier.width(4.dp));Text(tr("Chats","会話"))}
                FilledTonalButton(onClick={profileOpen=true},enabled=!disabled,modifier=Modifier.weight(1f)){Icon(Icons.Outlined.Person,null);Spacer(Modifier.width(4.dp));Text(tr("Memory","記憶"))}
            }
            TextButton(onClick={controlsOpen=!controlsOpen},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.Tune,null);Spacer(Modifier.width(8.dp));Text(tr("Model, memory & privacy","モデル・記憶・プライバシー"));Spacer(Modifier.weight(1f));Icon(if(controlsOpen)Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,null)}
            if(controlsOpen){
            OutlinedButton(onClick={loadShared()},enabled=!disabled,modifier=Modifier.fillMaxWidth()){
                Icon(Icons.Default.Sync,null);Spacer(Modifier.width(8.dp));Text(tr("Load shared memory from Sheets","Sheetsから共有メモリを取得"))
            }
            sharedMemory?.let{rows->
                TextButton(onClick={sharedOpen=true},enabled=!disabled){Text(tr("Review loaded shared memory","共有メモリを確認")+" ("+rows.size+")")}
            }
            }
            if(!memoryLoaded&&!error)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(memoryLoaded&&memory.active!=null)Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                TextButton(onClick={saveMemory(memory.copy(activeId=null)){resetProposal();prompt="";shareHistory=false}},enabled=!disabled){Text(tr("New chat","新しい会話"))}
                TextButton(onClick={historyOpen=true},enabled=!disabled&&history.isNotEmpty()){Text(tr("Full history","全履歴")+" ("+history.size+")")}
            }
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
                TextButton(onClick={sharingOpen=true},enabled=!disabled){Text(tr("Choose","選択")+" (${scopes.size})")}
            }
            Text(if(scopes.isEmpty())tr("No planner data selected.","予定データは未選択です。")else scopes.sortedBy{it.ordinal}.joinToString(" · "){it.label()}+(if(shareHistory)" · "+tr("Conversation history","会話履歴") else ""),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(controlsOpen){
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(shareHistory,{shareHistory=it},enabled=!disabled)
                Text(tr("Include last four conversation turns","直近4往復の会話を含める"),style=MaterialTheme.typography.bodySmall)
            }
            Text(tr("Your profile and previous messages are shared only when selected. Earlier replies can contain previously shared planner data. Saved chats remain encrypted on this device.","プロフィールと過去の会話は選択時のみ送信されます。過去の応答に以前の予定データが含まれる場合があります。保存した会話は端末内で暗号化されます。"),style=MaterialTheme.typography.bodySmall)
            }
            if(history.isEmpty()){
                OutlinedButton(onClick={prompt=tr("Analyze today's workload and suggest priorities.","今日の作業量を分析し優先順位を提案して。")},enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Analyze my day","今日を分析"))}
                OutlinedButton(onClick={prompt=tr("Propose a realistic schedule for my remaining tasks, including recovery breaks.","残りのタスクと休憩の現実的な計画を提案して。")},enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Plan my day","今日の計画を提案"))}
                OutlinedButton(onClick={prompt=tr("Review my goals and propose specific next tasks that advance them without neglecting urgent obligations.","目標を確認し、急ぎの用事を守りながら前進する具体的なタスクを提案して。");scopes=scopes+setOf(AiScope.GOALS,AiScope.BACKLOG,AiScope.TODAY)},enabled=!disabled,modifier=Modifier.fillMaxWidth()){Text(tr("Plan toward my goals","目標に向けた計画"))}
            }
            history.takeLast(4).forEach{turn->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.primaryContainer){Text(turn.question,Modifier.padding(12.dp),style=MaterialTheme.typography.bodyLarge)}}
                Text("Secretary AI",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                SelectionContainer{Text(turn.answer,style=MaterialTheme.typography.bodyLarge)}
            }
            proposal?.let{result->
                result.warning?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
                if(result.changes.isNotEmpty())Button(onClick={review=true;approved=emptySet()},enabled=!disabled,modifier=Modifier.fillMaxWidth()){
                    Text(tr("Review proposed changes","変更提案を確認")+" (${result.changes.size})")
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(prompt,{prompt=it.take(4000)},placeholder={Text(tr("Ask Secretary","Secretaryに質問"))},modifier=Modifier.weight(1f),shape=RoundedCornerShape(24.dp),minLines=1,maxLines=6,enabled=!disabled)
                FilledIconButton(onClick={send()},enabled=!disabled&&selected!=null&&prompt.isNotBlank()){Icon(Icons.Outlined.Send,tr("Send","送信"))}
            }
            if(asking)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(status.isNotBlank())Text(status,color=if(error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            if(history.isNotEmpty())Text(tr("Showing the latest four turns. All saved turns are available in Full history.","直近4往復を表示中。全履歴から保存済み会話を確認できます。"),style=MaterialTheme.typography.bodySmall)
    }
    if(sharingOpen)AlertDialog(onDismissRequest={sharingOpen=false},title={Text(tr("Choose data to share","送信するデータを選択"))},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState())){
            AiScope.entries.forEach{item->Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(item in scopes,{on->scopes=if(on)scopes+item else scopes-item;shareHistory=false},enabled=item!=AiScope.SHARED_MEMORY||sharedMemory!=null)
                Text(item.label())
            }}
            Text(tr("Large collections are limited to a bounded selection. Counts indicate when data is incomplete.","大きなリストは一部のみ送信されます。件数で省略を表示します。"),style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={sharingOpen=false}){Text(tr("Done","完了"))}})
    if(sharedOpen)AlertDialog(onDismissRequest={sharedOpen=false},title={Text(tr("Shared memory preview","共有メモリのプレビュー"))},text={
        LazyColumn(Modifier.heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            item{Text(tr("Only checked rows from Secretary Memory were loaded. Review them before allowing AI access. Refresh after changing the sheet; this is a session snapshot.","Secretary Memoryのチェック済み行のみ取得しました。AIに送信する前に確認してください。シート変更後は再取得してください。"),style=MaterialTheme.typography.bodySmall)}
            items(sharedMemory.orEmpty()){record->Text(record.topic,style=MaterialTheme.typography.titleSmall);Text(record.value);HorizontalDivider()}
        }
    },confirmButton={TextButton(onClick={scopes=scopes+AiScope.SHARED_MEMORY;sharedOpen=false}){Text(tr("Include in AI requests","AIへの送信を許可"))}},dismissButton={TextButton(onClick={scopes=scopes-AiScope.SHARED_MEMORY;sharedOpen=false}){Text(tr("Keep private","共有しない"))}})
    if(profileOpen) PersonalProfileDialog(memory.profile,{profileOpen=false},{value->saveMemory(memory.copy(profile=value)){profileOpen=false}})
    if(chatsOpen)AlertDialog(onDismissRequest={chatsOpen=false},title={Text(tr("Saved conversations","保存した会話"))},text={
        LazyColumn(Modifier.heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            item{Text(tr("Saved on this device, separately from ChatGPT history. Up to 20 chats, 40 turns each.","ChatGPTの履歴とは別に端末内に保存します。最大20会話・各40往復。"),style=MaterialTheme.typography.bodySmall)}
            if(memory.chats.isEmpty())item{Text(tr("No saved conversations yet.","保存した会話はありません。"))}
            items(memory.chats.sortedByDescending{it.updated},key={it.id}){chat->
                Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={saveMemory(memory.copy(activeId=chat.id)){resetProposal();prompt="";shareHistory=false;chatsOpen=false}},modifier=Modifier.weight(1f)){
                        Column{Text(chat.title.ifBlank{tr("Untitled chat","無題の会話")});Text(chat.turns.size.toString()+" / "+MAX_AI_TURNS,style=MaterialTheme.typography.bodySmall)}
                    }
                    IconButton(onClick={renameChat=chat;chatsOpen=false}){Icon(Icons.Default.Edit,tr("Rename","名前を変更"))}
                    IconButton(onClick={deleteChat=chat;chatsOpen=false}){Icon(Icons.Default.Delete,tr("Delete","削除"))}
                }
                HorizontalDivider()
            }
        }
    },confirmButton={TextButton(onClick={saveMemory(memory.copy(activeId=null)){resetProposal();prompt="";shareHistory=false;chatsOpen=false}}){Text(tr("New chat","新しい会話"))}},dismissButton={TextButton(onClick={chatsOpen=false}){Text(tr("Close","閉じる"))}})
    renameChat?.let{chat->
        var name by remember(chat.id){mutableStateOf(chat.title)}
        AlertDialog(onDismissRequest={renameChat=null},title={Text(tr("Rename conversation","会話名を変更"))},text={OutlinedTextField(name,{name=it.take(100)},singleLine=true,label={Text(tr("Title","タイトル"))})},confirmButton={TextButton(enabled=name.isNotBlank()&&!disabled,onClick={saveMemory(memory.replace(chat.copy(title=name.trim()))){renameChat=null}}){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick={renameChat=null}){Text(tr("Cancel","キャンセル"))}})
    }
    deleteChat?.let{chat->
        AlertDialog(onDismissRequest={deleteChat=null},title={Text(tr("Delete conversation?","会話を削除しますか？"))},text={Text(tr("This removes the local saved conversation. It does not erase data already sent to OpenAI.","端末内の保存会話を削除します。すでにOpenAIへ送信したデータは消去されません。"))},confirmButton={TextButton(enabled=!disabled,onClick={saveMemory(memory.delete(chat.id)){if(memory.activeId==null){resetProposal();prompt="";shareHistory=false};deleteChat=null}}){Text(tr("Delete","削除"))}},dismissButton={TextButton(onClick={deleteChat=null}){Text(tr("Cancel","キャンセル"))}})
    }
    if(historyOpen)AlertDialog(onDismissRequest={historyOpen=false},title={Text(memory.active?.title.orEmpty())},text={
        LazyColumn(Modifier.heightIn(max=480.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            items(history){turn->Text(tr("You","あなた"),style=MaterialTheme.typography.labelMedium);SelectionContainer{Text(turn.question)};Text("Secretary AI",style=MaterialTheme.typography.labelMedium);SelectionContainer{Text(turn.answer)};HorizontalDivider()}
        }
    },confirmButton={TextButton(onClick={historyOpen=false}){Text(tr("Close","閉じる"))}})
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

@Composable private fun PersonalProfileDialog(profile:PersonalProfile,dismiss:()->Unit,save:(PersonalProfile)->Unit){
    var priorities by remember{mutableStateOf(profile.priorities)}
    var routines by remember{mutableStateOf(profile.routines)}
    var constraints by remember{mutableStateOf(profile.constraints)}
    var preferences by remember{mutableStateOf(profile.preferences)}
    var memory by remember{mutableStateOf(profile.memory)}
    AlertDialog(onDismissRequest=dismiss,title={Text(tr("Personal memory","個人の記憶"))},text={
        Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text(tr("Add or edit information you want Secretary to remember. It stays on this device until you select Personal profile & memory in the sharing menu. Nothing is learned automatically.","Secretaryに記憶させたい情報を編集します。共有メニューで選択するまで端末内に保持されます。自動学習はしません。"),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(priorities,{priorities=it.take(1500)},label={Text(tr("Long-term priorities","長期的な優先事項"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5)
            OutlinedTextField(routines,{routines=it.take(1500)},label={Text(tr("Routines & schedule","日課・予定"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5)
            OutlinedTextField(constraints,{constraints=it.take(1500)},label={Text(tr("Constraints & recovery needs","制約・休息の必要性"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5)
            OutlinedTextField(preferences,{preferences=it.take(1500)},label={Text(tr("Planning preferences","計画の好み"))},modifier=Modifier.fillMaxWidth(),minLines=2,maxLines=5)
            OutlinedTextField(memory,{memory=it.take(3000)},label={Text(tr("Things to remember","記憶すること"))},modifier=Modifier.fillMaxWidth(),minLines=3,maxLines=8)
        }
    },confirmButton={TextButton(onClick={save(PersonalProfile(priorities,routines,constraints,preferences,memory))}){Text(tr("Save","保存"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Cancel","キャンセル"))}})
}
