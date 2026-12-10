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

private class SheetsFailure(message:String):Exception(message)

internal class SheetsConnection(context:Context){
    private val prefs=context.getSharedPreferences("secretary-sheets",Context.MODE_PRIVATE)
    private val alias="secretary-sheets-token"
    var endpoint by mutableStateOf(prefs.getString("endpoint","").orEmpty());private set
    var autoRefresh by mutableStateOf(prefs.getBoolean("auto",false));private set
    var busy by mutableStateOf(false)
    private var lastTime by mutableLongStateOf(prefs.getLong("last",0))
    private var added by mutableIntStateOf(prefs.getInt("added",0))
    private var updated by mutableIntStateOf(prefs.getInt("updated",0))
    private var conflicts by mutableIntStateOf(prefs.getInt("conflicts",0))
    private var invalid by mutableIntStateOf(prefs.getInt("invalid",0))
    private var failed by mutableStateOf(false)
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
    fun configure(url:String,token:String,auto:Boolean){
        require(validSheetsEndpoint(url))
        require(token.isNotBlank() || (configured&&url==endpoint))
        require(token.isBlank()||Regex("[A-Za-z0-9_-]{32,128}").matches(token))
        val edit=prefs.edit().putString("endpoint",url).putBoolean("auto",auto)
        if(token.isNotBlank())edit.putString("secret",encrypt(token))
        if(url!=endpoint)edit.remove("last").remove("added").remove("updated").remove("conflicts").remove("invalid")
        check(edit.commit())
        if(url!=endpoint){lastTime=0;added=0;updated=0;conflicts=0;invalid=0}
        endpoint=url;autoRefresh=auto;failed=false
    }
    fun disconnect(){
        prefs.edit().clear().commit()
        endpoint="";autoRefresh=false;lastTime=0;failed=false
    }
    fun status():String=when{
        busy->tr("Refreshing tasks…","タスクを更新中…")
        !configured->tr("Not connected","未接続")
        failed->tr("Refresh failed: ","更新失敗：")+diagnostic
        lastTime==0L->tr("Configured · not yet refreshed","設定済み・未更新")
        else->{
            val stamp=Instant.ofEpochMilli(lastTime).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
            tr("Last refresh: ","最終更新：")+stamp+"\n"+tr("New","新規")+": $added · "+tr("Updated","更新")+": $updated · "+tr("Conflicts kept","競合を保持")+": $conflicts · "+tr("Invalid","無効")+": $invalid"
        }
    }
    fun record(newCount:Int,updateCount:Int,conflictCount:Int,invalidCount:Int){
        added=newCount;updated=updateCount;conflicts=conflictCount;invalid=invalidCount
        lastTime=System.currentTimeMillis();failed=false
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
    }
    fun fetch():SheetImportResult{
        val url=endpoint
        require(validSheetsEndpoint(url))
        val token=try{decrypt()}catch(e:Exception){throw SheetsFailure("Stored token cannot be decrypted; enter it again")}
        val payload=JSONObject().put("action","pull").put("token",token).toString().toByteArray(Charsets.UTF_8)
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
                    if(result.optInt("version")!=1)throw SheetsFailure("Unsupported connector version")
                    return SheetImport.decode(result.getString("csv"))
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
    var reveal by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    val valid=validSheetsEndpoint(url.trim())&&(Regex("[A-Za-z0-9_-]{32,128}").matches(token.trim())||(token.isBlank()&&connection.configured&&url.trim()==connection.endpoint))
    AlertDialog(onDismissRequest=dismiss,title={Text("Google Sheets")},text={
        Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Read-only connection","読み取り専用接続"),style=MaterialTheme.typography.titleMedium)
            Text(connection.status(),style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(url,{url=it;error=false},label={Text(tr("Web app URL","ウェブアプリURL"))},placeholder={Text("https://script.google.com/macros/s/…/exec")},singleLine=true,modifier=Modifier.fillMaxWidth())
            OutlinedTextField(token,{token=it;error=false},label={Text(tr("Access token","アクセストークン"))},placeholder={Text(if(connection.configured)tr("Leave blank to keep token","空欄で現在のトークンを保持")else tr("Paste your private token","秘密トークンを貼り付け"))},singleLine=true,visualTransformation=if(reveal)VisualTransformation.None else PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(reveal,{reveal=it});Text(tr("Show token","トークンを表示"))}
            Row(verticalAlignment=Alignment.CenterVertically){Text(tr("Refresh on app launch","起動時に更新"),Modifier.weight(1f));Switch(auto,{auto=it})}
            Text(tr("New and unchanged local tasks are updated. Conflicting edits and local deletions stay on this device. Nothing is written to Google Sheets.","新規タスクと未編集のタスクを更新します。競合する変更やローカル削除は端末に保持されます。Google Sheetsへの書き込みはありません。"),style=MaterialTheme.typography.bodySmall)
            if(error)Text(tr("Could not save connection settings.","接続設定を保存できませんでした。"),color=MaterialTheme.colorScheme.error)
            if(connection.configured)TextButton(onClick={connection.disconnect();dismiss()},enabled=!connection.busy){Text(tr("Disconnect","接続を解除"))}
        }
    },confirmButton={TextButton(enabled=valid&&!connection.busy,onClick={runCatching{connection.configure(url.trim(),token.trim(),auto)}.onSuccess{refresh()}.onFailure{error=true}}){Text(tr("Save & refresh","保存して更新"))}},dismissButton={TextButton(onClick=dismiss){Text(tr("Close","閉じる"))}})
}
