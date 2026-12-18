package com.secretary.planner

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.net.URL
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun validSheetsEndpoint(value:String):Boolean = runCatching {
    val u=URI(value)
    u.scheme=="https" && u.host=="script.google.com" && u.port==-1 && u.userInfo==null &&
        u.rawQuery==null && u.rawFragment==null && Regex("/macros/s/[A-Za-z0-9_-]+/exec").matches(u.path)
}.getOrDefault(false)

internal class SheetsFailure(message:String):Exception(message)

internal class SheetsConnection(context:Context){
    private val prefs=context.getSharedPreferences("secretary-sheets",Context.MODE_PRIVATE)
    private val alias="secretary-sheets-token"
    var endpoint by mutableStateOf(prefs.getString("endpoint","").orEmpty());private set
    var autoRefresh by mutableStateOf(prefs.getBoolean("auto",false));private set
    var twoWay by mutableStateOf(prefs.getBoolean("twoWay",false));private set
    var pendingCount by mutableIntStateOf(0)
    var protocol by mutableIntStateOf(1);private set
    var busy by mutableStateOf(false)
    private var lastTime by mutableLongStateOf(prefs.getLong("last",0))
    private var added by mutableIntStateOf(prefs.getInt("added",0))
    private var updated by mutableIntStateOf(prefs.getInt("updated",0))
    private var conflicts by mutableIntStateOf(prefs.getInt("conflicts",0))
    private var invalid by mutableIntStateOf(prefs.getInt("invalid",0))
    private var failed by mutableStateOf(false)
    var failureCount by mutableIntStateOf(0);private set
    private var diagnostic by mutableStateOf("")
    val configured:Boolean get()=validSheetsEndpoint(endpoint)&&prefs.contains("secret")
    private fun key():SecretKey {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (ks.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun encrypt(token:String):String{
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key())
        return Base64.encodeToString(cipher.iv+cipher.doFinal(token.toByteArray(Charsets.UTF_8)),Base64.NO_WRAP)
    }
    private fun decrypt():String{
        val bytes=Base64.decode(requireNotNull(prefs.getString("secret",null)),Base64.NO_WRAP)
        require(bytes.size>28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        return cipher.doFinal(bytes.copyOfRange(12,bytes.size)).toString(Charsets.UTF_8)
    }
    fun configure(url:String,token:String,auto:Boolean,write:Boolean){
        require(validSheetsEndpoint(url))
        require(pendingCount==0 || endpoint.isEmpty() || url==endpoint)
        require(token.isNotBlank() || (configured&&url==endpoint))
        require(token.isBlank()||Regex("[A-Za-z0-9_-]{32,128}").matches(token))
        val edit=prefs.edit().putString("endpoint",url).putBoolean("auto",auto).putBoolean("twoWay",write)
        if(token.isNotBlank())edit.putString("secret",encrypt(token))
        if(url!=endpoint)edit.remove("last").remove("added").remove("updated").remove("conflicts").remove("invalid")
        check(edit.commit())
        if(url!=endpoint){lastTime=0;added=0;updated=0;conflicts=0;invalid=0}
        endpoint=url;autoRefresh=auto;twoWay=write;failed=false;failureCount=0
    }
    fun disconnect(){
        require(pendingCount==0)
        check(prefs.edit().clear().commit())
        endpoint="";autoRefresh=false;twoWay=false;lastTime=0;failed=false;failureCount=0
    }
    fun status():String=when{
        busy->tr("Synchronizing…","同期中…")
        !configured->tr("Not connected","未接続")
        failed->tr("Sync failed: ","同期失敗：")+diagnostic+"\n"+tr("Pending changes: ","未同期の変更：")+pendingCount
        lastTime==0L->tr("Configured · not yet refreshed","設定済み・未更新")
        else->{
            val stamp=Instant.ofEpochMilli(lastTime).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            tr("Last sync: ","最終同期：")+stamp+" · "+tr("Pending","未同期")+": $pendingCount"+"\n"+tr("New","新規")+": $added · "+tr("Updated","更新")+": $updated · "+tr("Conflicts kept","競合を保持")+": $conflicts · "+tr("Invalid","無効")+": $invalid"
        }
    }
    fun record(newCount:Int,updateCount:Int,conflictCount:Int,invalidCount:Int){
        added=newCount;updated=updateCount;conflicts=conflictCount;invalid=invalidCount
        lastTime=System.currentTimeMillis();failed=false;failureCount=0
        prefs.edit().putLong("last",lastTime).putInt("added",added).putInt("updated",updated).putInt("conflicts",conflicts).putInt("invalid",invalid).apply()
    }
    fun fail(error:Exception){
        diagnostic=when(error){
            is SheetsFailure -> error.message.orEmpty()
            is java.net.UnknownHostException -> "DNS: Google endpoint not reachable"
            is java.net.SocketTimeoutException -> "Network timeout"
            is javax.net.ssl.SSLException -> "TLS connection failed"
            is java.io.IOException -> "Network I/O failed"
            is org.json.JSONException -> "Response is not valid JSON"
            else -> "Local processing failed: "+error.javaClass.simpleName
        }
        failed=true
        failureCount=(failureCount+1).coerceAtMost(4)
    }
    data class Pull(val data:SheetImportResult,val protocol:Int,val catalog:Map<String,CollectionRecord>?)
    data class CollectionPush(val conflict:Boolean,val record:CollectionRecord?)
    data class Push(val conflict:Boolean,val data:SheetImportResult?)
    fun fetch():Pull{
        val result=request(JSONObject().put("action","pull"))
        val version=result.optInt("version")
        if(version !in 1..2)throw SheetsFailure("Unsupported connector version")
        val catalog=result.optJSONArray("catalog")?.let{a->(0 until a.length()).map{CollectionRecord.fromJson(a.getJSONObject(it))}.associateBy{it.id}}
        return Pull(SheetImport.decode(result.getString("csv")),version,catalog)
    }
    fun push(write:TwoWaySync.Write):Push{
        val result=request(TwoWaySync.payload(write))
        if(result.optInt("version")!=2)throw SheetsFailure("Update Apps Script to enable two-way sync")
        return Push(result.optBoolean("conflict"),result.optString("csv").takeIf{it.isNotBlank()}?.let{SheetImport.decode(it)})
    }
    fun pushCollection(record:CollectionRecord,expected:CollectionRecord?):CollectionPush{
        val response=request(JSONObject().put("action","listPush").put("record",record.json()).put("expected",expected?.json()?:JSONObject.NULL))
        return CollectionPush(response.optBoolean("conflict"),response.optJSONObject("record")?.let{CollectionRecord.fromJson(it)})
    }
    fun fetchSharedMemory():List<SharedMemoryRecord>{
        val result=request(JSONObject().put("action","memoryPull"))
        val array=result.optJSONArray("memory")?:throw SheetsFailure("Update Apps Script to support shared memory")
        return decodeSharedMemory(array)
    }
    private fun request(body:JSONObject):JSONObject{
        val url=endpoint
        require(validSheetsEndpoint(url))
        val token=try{decrypt()}catch(e:Exception){throw SheetsFailure("Stored token cannot be decrypted; enter it again")}
        val payload=body.put("token",token).toString().toByteArray(Charsets.UTF_8)
        var current=URL(url);var post=true
        repeat(4){
            val c=current.openConnection() as HttpsURLConnection
            try{
                c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=30000
                c.setRequestProperty("Accept","application/json")
                if(post){c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.setFixedLengthStreamingMode(payload.size);c.outputStream.use{it.write(payload)}}
                val code=c.responseCode
                if(code in listOf(301,302,303)){
                    val next=URL(current,requireNotNull(c.getHeaderField("Location")))
                    if(next.protocol!="https"||next.host!="script.googleusercontent.com"||next.userInfo!=null||next.port!=-1)throw SheetsFailure("Unexpected redirect; verify deployment access is Anyone")
                    current=next;post=false
                }else{
                    if(code!=200)throw SheetsFailure("HTTP $code · check deployment URL and access")
                    val data=c.inputStream.use{input->
                        val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
                        while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=12*1024*1024);out.write(buffer,0,n)}
                        out.toString("UTF-8")
                    }
                    val result=JSONObject(data)
                    if(!result.optBoolean("ok"))throw SheetsFailure(if(result.optString("error")=="Unable to read task sheet")"Apps Script cannot read sheet; check authorization and spreadsheet ID" else "Apps Script rejected request; check SECRETARY_TOKEN and script properties")
                    return result
                }
            }finally{c.disconnect()}
        }
        throw SheetsFailure("Too many redirects")
    }
}

@Composable internal fun SheetsConnectionDialog(connection:SheetsConnection,dismiss:()->Unit,refresh:()->Unit){
    var url by remember{mutableStateOf(connection.endpoint)}
    var token by remember{mutableStateOf("")}
    var auto by remember{mutableStateOf(connection.autoRefresh)}
    var write by remember{mutableStateOf(connection.twoWay)}
    var reveal by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    val valid=validSheetsEndpoint(url.trim())&&(Regex("[A-Za-z0-9_-]{32,128}").matches(token.trim())||(token.isBlank()&&connection.configured&&url.trim()==connection.endpoint))
    AlertDialog(onDismissRequest=dismiss,title={Text("Google Sheets")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Sync connection","同期接続"),style=MaterialTheme.typography.titleMedium)
            Text(tr("Pending changes: ","未同期の変更：")+connection.pendingCount)
            Text(connection.status(),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(url,{url=it;error=false},label={Text(tr("Web app URL","ウェブアプリURL"))},placeholder={Text("https://script.google.com/macros/s/…/exec")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(token,{token=it;error=false},label={Text(tr("Access token","アクセストークン"))},placeholder={Text(if(connection.configured)tr("Leave blank to keep token","空欄で現在のトークンを保持")else tr("Paste your private token","秘密トークンを貼り付け"))},singleLine=true,visualTransformation=if(reveal)VisualTransformation.None else PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(reveal,{reveal=it});Text(tr("Show token","トークンを表示"))}
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Auto-sync while open","使用中に自動同期"),Modifier.weight(1f));TouchSwitch(auto,{auto=it})}
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Two-way sync","双方向同期"),Modifier.weight(1f));TouchSwitch(write,{write=it})}
            Text(tr("Requires the v2 Apps Script connector. When enabled, queued task changes are written to Sheets; conflicts stay pending. Turning this off keeps changes local.","v2 Apps Scriptが必要です。有効にすると未同期の変更を書き込み、競合は保留します。"),style=MaterialTheme.typography.bodySmall)
            if(error)Text(tr("Could not save settings. Resolve pending changes before switching endpoints.","接続設定を保存できません。接続先を変更する前に未同期の変更を解決してください。"),color=MaterialTheme.colorScheme.error)
            if(connection.configured)MotionTextButton(onClick={
                runCatching { connection.disconnect() }.onSuccess { dismiss() }.onFailure { error=true }
            },enabled=!connection.busy&&connection.pendingCount==0){Text(tr("Disconnect","接続を解除"))}
        }
    },confirmButton={MotionTextButton(enabled=valid&&!connection.busy,onClick={runCatching{connection.configure(url.trim(),token.trim(),auto,write)}.onSuccess{refresh()}.onFailure{error=true}}){Text(tr("Save & refresh","保存して更新"))}},dismissButton={MotionTextButton(onClick=dismiss){Text(tr("Close","閉じる"))}})
}
