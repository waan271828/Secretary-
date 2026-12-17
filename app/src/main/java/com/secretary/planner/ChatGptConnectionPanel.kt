package com.secretary.planner

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import org.json.JSONArray
import org.json.JSONObject

// Keep the request and account session above tab-specific UI after first use.
@Composable internal fun RetainedAiPanel(visible:Boolean,content:@Composable ()->Unit){
    var opened by remember { mutableStateOf(false) }
    if(visible && !opened) SideEffect { opened=true }
    if(visible || opened) content()
}

@Composable internal fun ChatGptConnectionPanel(visible:Boolean,state:State,timer:FocusTimer,dayFocus:DayFocus,protectedIds:Set<String>,canUndo:Boolean,settingsOnly:Boolean,onLocalAction:(String)->Unit,onOpenSettings:()->Unit,sharedSession:AiSharedSession,undo:()->Boolean,applyProposal:(AiProposal,Set<Int>)->Boolean){
    val context=LocalContext.current
    val vault=remember{ChatVault(context)}
    val modelPrefs=remember{context.applicationContext.getSharedPreferences("secretary-chat-models",android.content.Context.MODE_PRIVATE)}
    val scope=rememberCoroutineScope()
    val activity=context as? MainActivity
    var profiles by remember{mutableStateOf(ChatProfiles(emptyList(),null))}
    var loaded by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var error by remember{mutableStateOf(false)}
    var attempt by remember{mutableStateOf<LoginAttempt?>(null)}
    var models by remember{mutableStateOf<List<ChatModel>>(emptyList())}
    var selected by remember{mutableStateOf<String?>(null)}
    var menu by remember{mutableStateOf(false)}
    var accountMenu by remember{mutableStateOf(false)}
    var asking by remember{mutableStateOf(false)}
    var connectionExpanded by remember{mutableStateOf(false)}
    var initializedFor by remember{mutableStateOf<String?>(null)}
    fun catalogKey(account:ChatAccount)="catalog:"+account.clientId+":"+account.subject
    fun clearModels(){models=emptyList();selected=null;initializedFor=null}
    fun selectModel(slug:String){
        selected=slug
        profiles.active?.let{modelPrefs.edit().putString(catalogKey(it)+":selected",slug).apply()}
    }
    fun restoreCatalog(account:ChatAccount):Long{
        val key=catalogKey(account)
        models=runCatching{
            val array=JSONArray(modelPrefs.getString(key,"[]")?: "[]")
            (0 until array.length()).map{index->val item=array.getJSONObject(index);ChatModel(item.getString("slug"),item.getString("name"),modelEfforts(item))}
        }.getOrDefault(emptyList())
        selected=modelPrefs.getString(key+":selected",null)?.takeIf{slug->models.any{it.slug==slug}}?:models.firstOrNull()?.slug
        return modelPrefs.getLong(key+":timestamp",0)
    }
    fun cacheCatalog(account:ChatAccount,items:List<ChatModel>){
        val key=catalogKey(account)
        val preferred=selected?:modelPrefs.getString(key+":selected",null)
        models=items
        selected=preferred?.takeIf{slug->items.any{it.slug==slug}}?:items.firstOrNull()?.slug
        val array=JSONArray()
        items.forEach{array.put(JSONObject().put("slug",it.slug).put("name",it.name).put("efforts",JSONArray(it.efforts)))}
        modelPrefs.edit().putString(key,array.toString()).putString(key+":selected",selected).putLong(key+":timestamp",System.currentTimeMillis()).apply()
    }
    fun report(e:Exception){
        error=true
        message=when(e){
            is ChatAuthError->e.message.orEmpty()
            is java.net.SocketTimeoutException->tr("Connection timed out.","接続がタイムアウトしました。")
            is java.net.UnknownHostException->tr("OpenAI service is unreachable.","OpenAIに接続できません。")
            is javax.net.ssl.SSLException->tr("Secure connection failed.","安全な接続に失敗しました。")
            else->tr("Connection failed: ","接続失敗：")+e.javaClass.simpleName
        }
    }
    LaunchedEffect(Unit){
        try{profiles=withContext(Dispatchers.IO){vault.load()};loaded=true}
        catch(e:CancellationException){throw e}catch(e:Exception){report(e)}
    }
    val active=profiles.active
    fun launchWork(block:suspend ()->Unit){
        if(busy||asking||!loaded)return
        busy=true;message="";error=false
        scope.launch{
            try{block()}catch(e:CancellationException){throw e}catch(e:Exception){report(e)}
            finally{busy=false}
        }
    }
    fun signIn(previous:ChatAccount?){
        launchWork{
            val pending=withContext(Dispatchers.IO){ChatProtocol.prepare(vault.hostId(),previous)}
            attempt=pending
            try{
                context.startActivity(Intent(Intent.ACTION_VIEW,pending.url))
                message=tr("Finish authorization in your browser, then return to Secretary.","ブラウザで認証を完了してからSecretaryに戻ってください。")
                val callback=withContext(Dispatchers.IO){pending.await()}
                pending.close()
                message=tr("Browser callback received. Return to Secretary to finish secure sign-in.","ブラウザ認証を受信しました。Secretaryに戻ってログインを完了してください。")
                // Avoid starting the token exchange while the browser is foregrounded.
                val deadline=android.os.SystemClock.elapsedRealtime()+120_000
                while(activity!=null&&!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){
                    if(android.os.SystemClock.elapsedRealtime()>=deadline)throw ChatAuthError("Return to Secretary and start sign-in again.")
                    delay(200)
                }
                message=tr("Exchanging authorization code and verifying identity…","認証コードの交換と本人確認中…")
                val account=withContext(Dispatchers.IO){ChatProtocol.exchange(pending,callback)}
                sharedSession.clear()
                profiles=withContext(Dispatchers.IO){vault.update(account)}
                clearModels()
                message=if(account.planAllowed)tr("Signed in. ChatGPT plan access granted. Loading models automatically.","ログイン済み。モデルを自動取得します。")else tr("Signed in, but ChatGPT plan access was not granted.","ログイン済みですが、ChatGPTプランの利用が許可されていません。")
            }finally{pending.close();attempt=null}
        }
    }
    suspend fun freshAccount():ChatAccount{
        val account=profiles.active?:throw ChatAuthError("No active account.")
        if(!account.planAllowed)throw ChatAuthError("ChatGPT plan access was not granted.")
        if(account.expiresAt>System.currentTimeMillis()+60_000)return account
        val refreshed=withContext(Dispatchers.IO){ChatProtocol.refresh(account)}
        profiles=withContext(Dispatchers.IO){vault.update(refreshed)}
        if(!refreshed.planAllowed)throw ChatAuthError("ChatGPT plan permission is no longer available.")
        return refreshed
    }
    suspend fun refreshCatalog(){
        val account=freshAccount()
        val fetched=withContext(Dispatchers.IO){ChatProtocol.models(account)}
        if(fetched.isNotEmpty())cacheCatalog(account,fetched)
        message=if(fetched.isEmpty())tr("No selectable models were returned.","選択可能なモデルがありません。")else tr("Model catalog loaded.","モデル一覧を取得しました。")
    }
    LaunchedEffect(active?.clientId,active?.subject,active?.planAllowed,loaded,busy,asking){
        val account=active?:return@LaunchedEffect
        if(!loaded||!account.planAllowed||busy||asking)return@LaunchedEffect
        val key=catalogKey(account)
        if(initializedFor==key)return@LaunchedEffect
        initializedFor=key
        val timestamp=restoreCatalog(account)
        if(models.isEmpty()||System.currentTimeMillis()-timestamp>24*60*60*1000L)launchWork{refreshCatalog()}
    }
    LaunchedEffect(active?.subject,active?.planAllowed){active?.takeIf{it.planAllowed}?.let{sharedSession.refresh(context,it.subject)}}
    // A browser switch stops the Activity but does not dispose this composition. If the
    // user leaves the AI page, close the listener rather than leaving an OAuth port open.
    val latestAttempt by rememberUpdatedState(attempt)
    DisposableEffect(Unit){onDispose{latestAttempt?.close()}}
    LaunchedEffect(visible,attempt){if(!visible)attempt?.close()}
    if(active?.planAllowed==true){
        key(active.clientId,active.subject){
            AiWorkspace(visible,active.subject,state,models,selected,{selectModel(it)},busy,asking,{asking=it},
                loadModels={launchWork{
                    refreshCatalog()
                }},
                infer={model,input,instructions->
                    val account=freshAccount()
                    withContext(Dispatchers.IO){ChatProtocol.respond(account,model,input,instructions,modelPrefs.savedEffort(catalogKey(account),model))}
                },
                applyProposal=applyProposal,onAccountSettings={connectionExpanded=true},timer=timer,dayFocus=dayFocus,protectedIds=protectedIds,canUndo=canUndo,undo=undo,settingsOnly=settingsOnly,onOpenSettings=onOpenSettings,sharedSession=sharedSession)
        }
    }
    
    if(!visible)return
    val accountContent:@Composable ()->Unit={
        Column(Modifier.fillMaxWidth().padding(8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("ChatGPT connection","ChatGPT接続"),style=MaterialTheme.typography.titleLarge)
            Text(tr("Experimental · Use your eligible ChatGPT plan, subject to OpenAI authorization. No API key is requested.","実験機能・OpenAIの認証により対象のChatGPTプランを利用します。APIキーは不要です。"),style=MaterialTheme.typography.bodySmall)
            if(!loaded&&!error)CircularProgressIndicator(Modifier.size(24.dp))
            if(active!=null){
                Text(active.email.ifBlank{tr("ChatGPT account","ChatGPTアカウント")},style=MaterialTheme.typography.titleMedium)
                Text(if(active.planAllowed)tr("Plan permission granted","プラン利用許可済み")else if(active.signedIn)tr("Identity connected · plan permission unavailable","ログイン済み・プラン未許可")else tr("Signed out","ログアウト済み"),style=MaterialTheme.typography.bodyMedium)
            }
            if(profiles.accounts.isNotEmpty()){
                Box{
                    MotionOutlinedButton(onClick={accountMenu=true},enabled=!busy&&!asking&&loaded,modifier=Modifier.fillMaxWidth()){Text(tr("Switch account","アカウントを切り替え"));Icon(Icons.Default.ArrowDropDown,null)}
                    DropdownMenu(accountMenu,{accountMenu=false}){
                        profiles.accounts.forEach{account->
                            DropdownMenuItem(text={Text(account.email.ifBlank{tr("ChatGPT account","ChatGPTアカウント")}+" · "+account.clientId.takeLast(6))},onClick={
                                accountMenu=false;launchWork{sharedSession.clear();profiles=withContext(Dispatchers.IO){vault.select(account.clientId)};clearModels()}
                            })
                        }
                    }
                }
            }
            if(active?.planAllowed!=true){
                MotionButton(onClick={signIn(active)},enabled=loaded&&!busy&&!asking,modifier=Modifier.fillMaxWidth()){
                    Text(if(active?.signedIn==true)tr("Enable ChatGPT plan usage","ChatGPTプランの利用を許可")else tr("Continue with ChatGPT","ChatGPTで続行"))
                }
            }
            if(active!=null)MotionOutlinedButton(onClick={signIn(null)},enabled=loaded&&!busy&&!asking,modifier=Modifier.fillMaxWidth()){Text(tr("Add account","アカウントを追加"))}
            if(active?.planAllowed==true){
                MotionOutlinedButton(onClick={launchWork{
                    refreshCatalog()
                }},enabled=!busy&&!asking,modifier=Modifier.fillMaxWidth()){Text(tr("Refresh available models","利用可能なモデルを更新"))}
                if(models.isNotEmpty()){
                    Box{
                        MotionOutlinedButton(onClick={menu=true},enabled=!busy&&!asking,modifier=Modifier.fillMaxWidth()){
                            Text(models.find{it.slug==selected}?.name.orEmpty(),Modifier.weight(1f));Icon(Icons.Default.ArrowDropDown,null)
                        }
                        DropdownMenu(menu,{menu=false}){
                            models.forEach{model->DropdownMenuItem(text={Text(model.name)},onClick={selectModel(model.slug);menu=false})}
                        }
                    }
                    models.find { it.slug==selected }?.let { model ->
                        val catalog=catalogKey(active)
                        val key=effortKey(catalog,model.slug)
                        var effort by remember(key,model.efforts){mutableStateOf(modelPrefs.savedEffort(catalog,model.slug).orEmpty())}
                        var expanded by remember(key){mutableStateOf(false)}
                        Text(tr("Thinking effort","思考の深さ"),style=MaterialTheme.typography.titleMedium)
                        Box {
                            MotionOutlinedButton({expanded=true},Modifier.fillMaxWidth(),enabled=!busy&&!asking&&model.efforts.isNotEmpty()){
                                Text(effortLabel(effort),Modifier.weight(1f))
                                Icon(Icons.Default.ArrowDropDown,null)
                            }
                            DropdownMenu(expanded,{expanded=false}){
                                (listOf("")+model.efforts).forEach { value ->
                                    DropdownMenuItem(text={Text(effortLabel(value))},onClick={
                                        effort=value
                                        modelPrefs.edit().putString(key,value.ifEmpty { null }).apply()
                                        expanded=false
                                    })
                                }
                            }
                        }
                        Text(tr("Saved per model. Choose Model default if unsupported.","モデル別に保存されます。未対応の場合は既定値を選択してください。"),style=MaterialTheme.typography.bodySmall)
                    }
                    MotionButton(onClick={launchWork{
                        val account=freshAccount();val slug=selected?:throw ChatAuthError("Select a model.")
                        val response=withContext(Dispatchers.IO){ChatProtocol.test(account,slug,modelPrefs.savedEffort(catalogKey(account),slug))}
                        message=tr("Inference completed: ","推論完了：")+response
                    }},enabled=!busy&&!asking&&selected!=null,modifier=Modifier.fillMaxWidth()){Text(tr("Test AI connection","AI接続をテスト"))}
                    Text(tr("This test uses your ChatGPT allowance and sends no planner data.","このテストはChatGPTの利用枠を使用し、予定データを送信しません。"),style=MaterialTheme.typography.bodySmall)
                }
            }
            if(active?.signedIn==true)MotionTextButton(onClick={launchWork{
                val account=profiles.active?:return@launchWork
                val revoked=withContext(Dispatchers.IO){ChatProtocol.revoke(account)}
                sharedSession.clear()
                profiles=withContext(Dispatchers.IO){vault.update(account.copy(idToken="",accessToken="",refreshToken="",scopes="",expiresAt=0))}
                val key=catalogKey(account)
                modelPrefs.edit().remove(key).remove(key+":selected").remove(key+":timestamp").apply()
                clearModels()
                error=!revoked
                message=if(revoked)tr("Signed out.","ログアウトしました。")else tr("Signed out locally. Remote revocation was not confirmed; disconnect Secretary in ChatGPT settings.","端末からログアウトしました。リモートの取り消しを確認できません。ChatGPTの設定から接続を解除してください。")
            }},enabled=!busy&&!asking){Text(tr("Sign out","ログアウト"))}
            if(busy){
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if(attempt!=null)MotionTextButton(onClick={attempt?.close()}){Text(tr("Cancel sign-in","ログインをキャンセル"))}
            }
            if(message.isNotBlank())androidx.compose.foundation.text.selection.SelectionContainer{Text(message,color=if(error)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)}
            MotionOutlinedButton(onClick={launchWork{message=withContext(Dispatchers.IO){ChatProtocol.diagnose()}}},enabled=loaded&&!busy&&!asking,modifier=Modifier.fillMaxWidth()){Text(tr("Test network connection","ネットワーク接続をテスト"))}
            MotionTextButton(onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://chatgpt.com/settings/usage")))}){Text(tr("Manage ChatGPT usage","ChatGPTの使用量を管理"))}
        }
    }
    if(active?.planAllowed!=true && settingsOnly) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())){accountContent()}
    } else if(active?.planAllowed!=true) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("Secretary AI",Modifier.weight(1f).padding(start=8.dp),style=MaterialTheme.typography.titleLarge)
                MotionIconButton(onClick={connectionExpanded=true}){Icon(Icons.Outlined.AccountCircle,tr("ChatGPT connection","ChatGPT接続"))}
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=12.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Spacer(Modifier.height(18.dp))
                Prism()
                Spacer(Modifier.height(12.dp))
                Text(tr("How can I help?","何をお手伝いしましょうか？"),style=MaterialTheme.typography.headlineMedium,textAlign=TextAlign.Center)
                Spacer(Modifier.height(36.dp))
                for((icon,title,action) in listOf(
                    Triple(Icons.Outlined.Today,tr("Plan day","計画"),"plan"),
                    Triple(Icons.Outlined.AddTask,tr("Quick add","クイック追加"),"capture"),
                    Triple(Icons.Outlined.Alarm,sleepTitle(),"sleep")
                )){
                    Row(Modifier.fillMaxWidth().clickable{onLocalAction(action)}.heightIn(min=54.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
                        Icon(icon,null,Modifier.size(22.dp))
                        Text(title,style=MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
            Row(Modifier.fillMaxWidth().litInput(busy).clickable{connectionExpanded=true}.padding(horizontal=18.dp,vertical=16.dp),
                verticalAlignment=Alignment.CenterVertically){
                Text(tr("Connect ChatGPT to chat","ChatGPTに接続してチャット"),Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.Outlined.ArrowForward,null)
            }
        }
    }
    if(connectionExpanded)SecretaryPanel(onDismissRequest={connectionExpanded=false},title={Text(tr("AI connection","AI接続"))},text=accountContent,confirmButton={MotionTextButton(onClick={connectionExpanded=false}){Text(tr("Close","閉じる"))}})
}
