package com.secretary.planner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.SharedPreferences
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource

/** Ordinary context preferences are persisted synchronously with each user edit.
 * Shared Sheets rows are never persisted or restored from an old approval. */
internal class AiContextSelection(initial:Set<AiScope>,history:Boolean,private val persist:(Set<AiScope>,Boolean)->Unit){
    var ordinary by mutableStateOf(initial-AiScope.SHARED_MEMORY);private set
    var includeHistory by mutableStateOf(history);private set
    fun replace(values:Set<AiScope>){
        val clean=values-AiScope.SHARED_MEMORY
        persist(clean,includeHistory)
        ordinary=clean
    }
    fun includeChatHistory(value:Boolean){
        persist(ordinary,value)
        includeHistory=value
    }
}
/** Shared account-scoped context lives above both the settings and chat screens. */
internal class AiSharedSession{
    private var subject by mutableStateOf<String?>(null)
    private var records by mutableStateOf<List<SharedMemoryRecord>?>(null)
    private val contexts=mutableMapOf<String,AiContextSelection>()
    private var generation=0
    var loadingSubject by mutableStateOf<String?>(null);private set
    var loadError by mutableStateOf<String?>(null);private set
    private var failedSubject:String?=null
    fun selection(id:String,prefs:SharedPreferences)=contexts.getOrPut(id){
        val key="scopes:"+id
        val values=prefs.getStringSet(key,setOf(AiScope.TODAY.name)).orEmpty().mapNotNull{runCatching{AiScope.valueOf(it)}.getOrNull()}.toSet()
        AiContextSelection(values,prefs.getBoolean("history:"+id,true)){scopes,history->
            prefs.edit().putStringSet(key,scopes.map{it.name}.toSet()).putBoolean("history:"+id,history).apply()
        }
    }
    fun approved(id:String)=id==subject&&records!=null
    fun rows(id:String)=if(approved(id))records else null
    fun approve(id:String,rows:List<SharedMemoryRecord>){subject=id;records=rows.toList()}
    fun clear(){generation++;subject=null;records=null;loadingSubject=null;loadError=null;failedSubject=null}
    private fun settings(c:Context)=c.getSharedPreferences("secretary-ai-context",Context.MODE_PRIVATE)
    fun autoEnabled(c:Context,id:String):Boolean{
        val connection=SheetsConnection(c)
        return connection.configured&&settings(c).getString("memoryAuto:"+id,null)==connection.endpoint
    }
    fun setAuto(c:Context,id:String,enabled:Boolean){
        val p=settings(c)
        if(enabled){val connection=SheetsConnection(c);if(connection.configured)p.edit().putString("memoryAuto:"+id,connection.endpoint).apply()}
        else{p.edit().remove("memoryAuto:"+id).apply();clear()}
    }
    fun failureFor(id:String)=loadError.takeIf{failedSubject==id}
    suspend fun refreshActive(c:Context){
        val account=try{withContext(Dispatchers.IO){ChatVault(c).load().active}}catch(e:CancellationException){throw e}catch(e:Exception){null}
        if(account?.planAllowed==true)refresh(c,account.subject,true)else clear()
    }
    suspend fun refresh(c:Context,id:String,force:Boolean=false){
        if(!autoEnabled(c,id)){if(force)clear();return}
        if(loadingSubject==id||(!force&&approved(id)))return
        val request=++generation
        subject=null;records=null;loadingSubject=id;loadError=null;failedSubject=null
        val endpoint=SheetsConnection(c).endpoint
        try{
            val result=withContext(Dispatchers.IO){SheetsConnection(c).fetchSharedMemory()}
            if(generation==request&&autoEnabled(c,id)&&SheetsConnection(c).endpoint==endpoint)approve(id,result)
        }catch(e:CancellationException){throw e}
        catch(e:Exception){if(generation==request){failedSubject=id;loadError=if(e is SheetsFailure)e.message.orEmpty()else "Could not refresh shared Sheets memory."}}
        finally{if(generation==request)loadingSubject=null}
    }
    fun effective(id:String,ordinary:Set<AiScope>)=(ordinary-AiScope.SHARED_MEMORY)+(if(approved(id))setOf(AiScope.SHARED_MEMORY)else emptySet())
}
@Composable internal fun SettingsLink(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit){
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().tonalSurface(RoundedCornerShape(20.dp)),shape=RoundedCornerShape(20.dp),color=androidx.compose.ui.graphics.Color.Transparent){
        Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(24.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun SettingToggle(title:String,subtitle:String,value:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        TouchSwitch(value,onChange)
    }
}
@Composable internal fun SettingsHub(close:()->Unit,open:(String)->Unit,connected:Boolean){
    SecretaryPanel(onDismissRequest=close,title={Text(tr("Settings","設定"))},confirmButton={MotionTextButton(onClick=close){Text(tr("Done","完了"))}},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)){
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Icon(painterResource(R.drawable.secretary_ribbon),null,Modifier.size(44.dp),tint=androidx.compose.ui.graphics.Color.Unspecified)
                Column{Text("Secretary",style=MaterialTheme.typography.headlineSmall);Text("v"+BuildConfig.VERSION_NAME,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            Text(tr("Personalize","カスタマイズ"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            MenuGroup{
                CompactMenuRow(Icons.Outlined.Palette,tr("Appearance & language","外観・言語"),tr("Theme, colors, icon and layout","テーマ・配色・アイコン・表示"),{open("appearance")})
                MenuDivider()
                CompactMenuRow(Icons.Outlined.CenterFocusStrong,tr("Planning & focus","計画・集中"),tr("Suggestions, briefing and timer","先回りの提案・概要通知・タイマー"),{open("planning")})
                MenuDivider()
                CompactMenuRow(Icons.Outlined.NotificationsNone,tr("Notifications & widgets","通知・ウィジェット"),tr("Reminders, alarms and home screen","タスク通知・アラーム・ホーム画面"),{open("notifications")})
            }
            MenuGroup {
                CompactMenuRow(Icons.Outlined.HelpOutline,tr("Startup guide","スタートガイド"),tr("Replay the introduction","使い方ガイドをもう一度見る"),{open("guide")})
            }
            Text(tr("Services & data","サービス・データ"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            MenuGroup{
                CompactMenuRow(Icons.Outlined.AutoAwesome,tr("Secretary AI","Secretary AI"),tr("Context, memory, account and models","共有データ・記憶・アカウント・モデル"),{open("ai")})
                MenuDivider()
                CompactMenuRow(Icons.Outlined.Description,"Obsidian",tr("Import and export Markdown","Markdownの入出力"),{open("obsidian")})
                MenuDivider()
                CompactMenuRow(Icons.Outlined.Sync,tr("Data & sync","データ・同期"),if(connected)tr("Sheets connected · backups","Sheets接続済み・バックアップ")else tr("Connect Sheets or restore backup","Sheets接続・バックアップ復元"),{open("data")})
            }
        }
    })
}
