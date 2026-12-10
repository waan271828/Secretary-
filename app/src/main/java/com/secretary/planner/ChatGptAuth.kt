package com.secretary.planner

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.math.BigInteger
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

private const val AUTH="https://auth.openai.com"
private const val RESOURCE="https://api.openai.com/v1"
private const val TOKEN_ENDPOINT="$AUTH/api/accounts/oauth/token"
private const val SCOPES="openid profile email offline_access resource.invoke chatgpt.tokens.use.direct"
private const val PLAN_SCOPE="chatgpt.tokens.use.direct"
internal class ChatAuthError(message:String):Exception(message)
internal fun b64url(bytes:ByteArray):String=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
private fun decode64(s:String)=Base64.getUrlDecoder().decode(s)
private fun sha256(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
internal fun pkceChallenge(verifier:String)=b64url(sha256(verifier.toByteArray(StandardCharsets.US_ASCII)))
private fun randomValue()=b64url(ByteArray(32).apply{SecureRandom().nextBytes(this)})
private fun same(a:String,b:String)=MessageDigest.isEqual(a.toByteArray(StandardCharsets.UTF_8),b.toByteArray(StandardCharsets.UTF_8))
private fun fail(message:String):Nothing=throw ChatAuthError(message)
private fun requireAuth(value:Boolean,message:String){if(!value)fail(message)}
private fun encode(s:String)=URLEncoder.encode(s,"UTF-8")
private fun form(values:Map<String,String>)=values.entries.joinToString("&"){encode(it.key)+"="+encode(it.value)}
private fun query(q:String):Map<String,String>{
    val result=linkedMapOf<String,String>()
    if(q.isBlank())return result
    for(pair in q.split("&")){
        val pieces=pair.split("=",limit=2)
        val key=URLDecoder.decode(pieces[0],"UTF-8")
        requireAuth(key !in result,"Duplicate callback parameter.")
        result[key]=URLDecoder.decode(pieces.getOrElse(1){""},"UTF-8")
    }
    return result
}
internal data class AuthCallback(val code:String,val clientId:String)
internal fun parseAuthCallback(target:String,expectedState:String,registeredClient:String?):AuthCallback{
    val uri=URI(target)
    requireAuth(!uri.isAbsolute&&uri.rawAuthority==null&&uri.path=="/auth/callback"&&uri.rawFragment==null,"Unexpected callback path.")
    val q=query(uri.rawQuery.orEmpty())
    requireAuth(same(q["state"].orEmpty(),expectedState),"Authorization state did not match.")
    if("error" in q)fail(if(q["error"]=="access_denied")"Authorization was declined." else "Authorization failed.")
    val code=q["code"].orEmpty()
    val issued=q["client_id"]?:registeredClient.orEmpty()
    requireAuth(code.isNotBlank()&&code.length<=8192,"Missing authorization code.")
    requireAuth(Regex("oaiapp_[A-Za-z0-9_-]{1,256}").matches(issued),"Missing or invalid issued client ID.")
    requireAuth(registeredClient==null||registeredClient==issued,"Client registration changed.")
    return AuthCallback(code,issued)
}

internal data class ChatAccount(
    val clientId:String,val subject:String,val email:String,val idToken:String,
    val accessToken:String,val refreshToken:String,val scopes:String,val expiresAt:Long
){
    val planAllowed:Boolean get()=PLAN_SCOPE in scopes.split(Regex("\\s+"))&&accessToken.isNotBlank()
    val signedIn:Boolean get()=idToken.isNotBlank()||accessToken.isNotBlank()
    fun json()=JSONObject().put("clientId",clientId).put("subject",subject).put("email",email)
        .put("idToken",idToken).put("accessToken",accessToken).put("refreshToken",refreshToken).put("scopes",scopes).put("expiresAt",expiresAt)
    companion object{
        fun from(o:JSONObject)=ChatAccount(o.getString("clientId"),o.getString("subject"),o.optString("email"),o.optString("idToken"),o.optString("accessToken"),o.optString("refreshToken"),o.optString("scopes"),o.optLong("expiresAt"))
    }
}
internal data class ChatModel(val slug:String,val name:String)
internal data class ChatProfiles(val accounts:List<ChatAccount>,val activeId:String?){
    val active:ChatAccount? get()=accounts.find{it.clientId==activeId}
}

// Android Keystore protects all account credentials. This store is separate from task backups.
internal class ChatVault(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("secretary-chatgpt-auth",Context.MODE_PRIVATE)
    private val alias="secretary-chatgpt-auth-v1"
    private fun key():SecretKey{
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    @Synchronized fun hostId():String{
        prefs.getString("host",null)?.let{return it}
        val id="urn:uuid:"+UUID.randomUUID()
        check(prefs.edit().putString("host",id).commit())
        return id
    }
    @Synchronized fun load():ChatProfiles{
        val saved=prefs.getString("vault",null)?:return ChatProfiles(emptyList(),null)
        val bytes=Base64.getDecoder().decode(saved)
        require(bytes.size>28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        val o=JSONObject(String(cipher.doFinal(bytes.copyOfRange(12,bytes.size)),StandardCharsets.UTF_8))
        val array=o.getJSONArray("accounts")
        return ChatProfiles((0 until array.length()).map{ChatAccount.from(array.getJSONObject(it))},o.optString("active").takeIf{it.isNotBlank()})
    }
    @Synchronized fun save(profiles:ChatProfiles){
        val o=JSONObject().put("accounts",JSONArray(profiles.accounts.map{it.json()})).put("active",profiles.activeId.orEmpty())
        val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key())
        val bytes=cipher.iv+cipher.doFinal(o.toString().toByteArray(StandardCharsets.UTF_8))
        check(prefs.edit().putString("vault",Base64.getEncoder().encodeToString(bytes)).commit())
    }
    @Synchronized fun update(account:ChatAccount,activate:Boolean=true):ChatProfiles{
        val old=load()
        val next=ChatProfiles(old.accounts.filterNot{it.clientId==account.clientId}+account,if(activate)account.clientId else old.activeId)
        save(next);return next
    }
    @Synchronized fun select(client:String):ChatProfiles{
        val old=load()
        require(old.accounts.any{it.clientId==client})
        return old.copy(activeId=client).also(::save)
    }
}

private fun boundedLine(reader:BufferedReader,max:Int=16384):String?{
    val s=StringBuilder()
    while(true){
        val v=reader.read()
        if(v<0)return if(s.isEmpty())null else s.toString()
        if(v==10)return s.toString().trimEnd('\r')
        if(s.length>=max)fail("Response line too large.")
        s.append(v.toChar())
    }
}
internal class LoginAttempt internal constructor(
    val server:ServerSocket,val state:String,val nonce:String,val verifier:String,
    val redirect:String,val previous:ChatAccount?,val url:Uri
):AutoCloseable{
    override fun close(){runCatching{server.close()}}
    fun await():AuthCallback{
        val deadline=System.currentTimeMillis()+180_000
        while(System.currentTimeMillis()<deadline){
            server.soTimeout=(deadline-System.currentTimeMillis()).coerceIn(1,5000).toInt()
            val socket=try{server.accept()}catch(e:java.net.SocketTimeoutException){continue}
            socket.use{s->
                s.soTimeout=4000
                val reader=s.getInputStream().bufferedReader(StandardCharsets.UTF_8)
                val line=boundedLine(reader).orEmpty()
                val parts=line.split(" ")
                var validHost=false
                var total=0
                while(true){
                    val header=boundedLine(reader,4096)?:break
                    if(header.isEmpty())break
                    total+=header.length
                    if(total>16384)fail("Callback headers too large.")
                    if(header.substringBefore(':').equals("Host",ignoreCase=true))
                        validHost=header.substringAfter(':').trim()=="127.0.0.1:"+server.localPort
                }
                fun reply(ok:Boolean){
                    val body=if(ok)"Authorization received. Return to Secretary to continue." else "This callback was not accepted. Return to Secretary."
                    val bytes=body.toByteArray(StandardCharsets.UTF_8)
                    val headers="HTTP/1.1 "+(if(ok)"200 OK" else "400 Bad Request")+"\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\nContent-Length: "+bytes.size+"\r\n\r\n"
                    runCatching{s.getOutputStream().apply{write(headers.toByteArray(StandardCharsets.US_ASCII));write(bytes);flush()}}
                }
                if(parts.size!=3||parts[0]!="GET"||!validHost){reply(false);return@use}
                val target=parts[1]
                // Ignore browser favicon requests and unsolicited requests. Only the pending state is accepted.
                val callbackUri=runCatching{URI(target)}.getOrNull()
                val callbackState=runCatching{query(callbackUri?.rawQuery.orEmpty())["state"]}.getOrNull()
                if(callbackUri?.path!="/auth/callback"||callbackState==null||!same(callbackState,state)){reply(false);return@use}
                try{
                    val callback=parseAuthCallback(target,state,previous?.clientId)
                    reply(true)
                    return callback
                }catch(e:Exception){reply(false);throw e}
            }
        }
        fail("Sign-in timed out. Please try again.")
    }
}

internal fun networkDiagnostic(stage:String,host:String,e:Exception):String {
    val cause=generateSequence<Throwable>(e){it.cause}.take(10).toList()
    val detail=when {
        cause.any{it is java.net.UnknownHostException}->"DNS resolution failed"
        cause.any{it is java.net.SocketTimeoutException}->"Connection timed out"
        cause.any{it is javax.net.ssl.SSLException}->"TLS verification or handshake failed"
        cause.any{it is java.net.ConnectException}->"Connection refused or unreachable"
        cause.any{it is java.io.IOException}->"Network I/O failed"
        e is ChatAuthError->e.message.orEmpty()
        else->e.javaClass.simpleName
    }
    return "$stage · $host: $detail"
}
internal object ChatProtocol{
    private inline fun <T> stage(name:String,host:String,block:()->T):T{
        try{return block()}catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){throw ChatAuthError(networkDiagnostic(name,host,e))}
    }
    // No credentials, account identifiers, or planner data are sent by these probes.
    // The HTTP response need not be successful: even 401 proves connectivity.
    fun diagnose():String{
        val report=mutableListOf<String>()
        for((host,path) in listOf("auth.openai.com" to "/.well-known/openid-configuration","api.openai.com" to "/v1/models")){
            try{
                val addresses=InetAddress.getAllByName(host)
                report.add("$host · DNS OK (${addresses.size} addresses)")
            }catch(e:Exception){report.add(networkDiagnostic("DNS",host,e))}
            try{
                val c=connect("https://"+host+path)
                try{
                    c.connectTimeout=8000;c.readTimeout=8000
                    report.add("$host · HTTPS ${c.responseCode}")
                }finally{c.disconnect()}
            }catch(e:Exception){report.add(networkDiagnostic("HTTPS",host,e))}
        }
        return report.joinToString("\n")
    }
    fun prepare(host:String,previous:ChatAccount?):LoginAttempt{
        val server=ServerSocket(0,4,InetAddress.getByName("127.0.0.1"))
        try{
            val redirect="http://127.0.0.1:"+server.localPort+"/auth/callback"
            val state=randomValue();val nonce=randomValue();val verifier=randomValue()
            val parameters=linkedMapOf("client_id" to (previous?.clientId?:"dynamic_agent_client"),"ext_agent_host_id" to host,
                "response_type" to "code","redirect_uri" to redirect,"scope" to SCOPES,"resource" to RESOURCE,
                "state" to state,"nonce" to nonce,"code_challenge_method" to "S256","code_challenge" to pkceChallenge(verifier))
            if(previous==null)parameters["agent_name_hint"]="Secretary"
            else{
                if(previous.idToken.isNotBlank())parameters["id_token_hint"]=previous.idToken
                if(previous.email.isNotBlank())parameters["login_hint"]=previous.email
            }
            return LoginAttempt(server,state,nonce,verifier,redirect,previous,Uri.parse("$AUTH/api/accounts/authorize?"+form(parameters)))
        }catch(e:Exception){server.close();throw e}
    }
    private fun connect(url:String,body:String?=null,token:String?=null,type:String="application/x-www-form-urlencoded",accept:String="application/json"):HttpsURLConnection{
        val u=URI(url)
        requireAuth(u.scheme=="https"&&u.host in setOf("auth.openai.com","api.openai.com")&&u.port==-1&&u.userInfo==null&&u.rawFragment==null,"Invalid service endpoint.")
        val c=URL(url).openConnection() as HttpsURLConnection
        c.instanceFollowRedirects=false;c.connectTimeout=15000;c.readTimeout=90000
        c.setRequestProperty("Accept",accept)
        if(token!=null)c.setRequestProperty("Authorization","Bearer "+token)
        if(body!=null){
            c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Content-Type",type)
            val bytes=body.toByteArray(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.size)
            try{c.outputStream.use{it.write(bytes)}}catch(e:Exception){c.disconnect();throw e}
        }
        return c
    }
    private fun readLimited(c:HttpsURLConnection,error:Boolean=false,max:Int=2*1024*1024):String{
        val stream=if(error)c.errorStream else c.inputStream
        if(stream==null)return ""
        return stream.use{input->
            val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;if(out.size()+n>max)fail("Service response too large.");out.write(buffer,0,n)}
            out.toString("UTF-8")
        }
    }
    private fun checkStatus(c:HttpsURLConnection){
        val status=c.responseCode
        if(status in 200..299)return
        val error=runCatching{JSONObject(readLimited(c,true,65536))}.getOrNull()
        val code=(error?.optJSONObject("error")?.optString("code")?:error?.optString("error").orEmpty()).takeIf{Regex("[a-zA-Z0-9_-]{1,80}").matches(it)}
        val id=(c.getHeaderField("x-request-id")?:c.getHeaderField("openai-request-id")).orEmpty().takeIf{Regex("[a-zA-Z0-9_-]{1,100}").matches(it)}
        fail("OpenAI HTTP $status"+(code?.let{" · $it"}?:"")+(id?.let{" · Request $it"}?:""))
    }
    private fun json(url:String,body:String?=null,token:String?=null):JSONObject{
        val c=connect(url,body,token)
        try{checkStatus(c);return JSONObject(readLimited(c))}finally{c.disconnect()}
    }
    private fun discovery():JSONObject{
        val d=stage("OpenID discovery","auth.openai.com"){json("$AUTH/.well-known/openid-configuration")}
        requireAuth(d.optString("issuer")==AUTH,"Unexpected OpenID issuer.")
        requireAuth(d.optString("token_endpoint")==TOKEN_ENDPOINT,"Unexpected token endpoint.")
        return d
    }
    private fun validatedIdentity(idToken:String,client:String,nonce:String,access:String):JSONObject{
        val d=discovery()
        val jwksUri=d.getString("jwks_uri")
        requireAuth(URI(jwksUri).host=="auth.openai.com","Unexpected signing-key host.")
        val keys=stage("Signing keys","auth.openai.com"){json(jwksUri)}
        return stage("Identity validation","auth.openai.com"){verifyIdentity(idToken,client,nonce,access,keys,System.currentTimeMillis()/1000)}
    }
    fun exchange(attempt:LoginAttempt,callback:AuthCallback):ChatAccount{
        val response=stage("Authorization code exchange","auth.openai.com"){json(TOKEN_ENDPOINT,form(linkedMapOf("grant_type" to "authorization_code","client_id" to callback.clientId,
            "code" to callback.code,"code_verifier" to attempt.verifier,"redirect_uri" to attempt.redirect,"resource" to RESOURCE)))}
        val id=response.optString("id_token");val access=response.optString("access_token")
        requireAuth(id.isNotBlank(),"Missing identity token.")
        val identity=validatedIdentity(id,callback.clientId,attempt.nonce,access)
        val subject=identity.getString("sub")
        requireAuth(attempt.previous==null||attempt.previous.subject==subject,"Account identity changed. Use Add account instead.")
        val granted=response.optString("scope")
        if(PLAN_SCOPE in granted.split(Regex("\\s+")))requireAuth(access.isNotBlank()&&response.optString("token_type").equals("Bearer",true),"Missing bearer access token.")
        return ChatAccount(callback.clientId,subject,identity.optString("email"),id,access,response.optString("refresh_token"),granted,
            System.currentTimeMillis()+response.optLong("expires_in",0).coerceIn(0,86400)*1000)
    }
    fun refresh(account:ChatAccount):ChatAccount{
        requireAuth(account.planAllowed&&account.refreshToken.isNotBlank(),"Sign in again to enable ChatGPT plan usage.")
        val result=stage("Token refresh","auth.openai.com"){json(TOKEN_ENDPOINT,form(mapOf("grant_type" to "refresh_token","client_id" to account.clientId,"refresh_token" to account.refreshToken,"resource" to RESOURCE)))}
        val access=result.optString("access_token")
        requireAuth(access.isNotBlank()&&result.optString("token_type").equals("Bearer",true),"Refresh returned no bearer token.")
        return account.copy(accessToken=access,refreshToken=result.optString("refresh_token").ifBlank{account.refreshToken},
            scopes=result.optString("scope").ifBlank{account.scopes},expiresAt=System.currentTimeMillis()+result.optLong("expires_in",0).coerceIn(0,86400)*1000)
    }
    fun revoke(account:ChatAccount):Boolean{
        if(account.refreshToken.isBlank())return true
        return runCatching{
            val endpoint=discovery().getString("revocation_endpoint")
            requireAuth(URI(endpoint).host=="auth.openai.com","Unexpected revocation endpoint.")
            val c=connect(endpoint,form(mapOf("token" to account.refreshToken,"token_type_hint" to "refresh_token","client_id" to account.clientId)))
            try{checkStatus(c);true}finally{c.disconnect()}
        }.getOrDefault(false)
    }
    fun models(account:ChatAccount):List<ChatModel>{
        requireAuth(account.planAllowed,"ChatGPT plan access was not granted.")
        val models=stage("Model discovery","api.openai.com"){json("$RESOURCE/models",token=account.accessToken).getJSONArray("models")}
        return (0 until models.length()).map{models.getJSONObject(it)}.filter{it.optString("visibility")=="list"}.mapNotNull{
            val slug=it.optString("slug");if(slug.isBlank())null else ChatModel(slug,it.optString("display_name").ifBlank{slug})
        }.distinctBy{it.slug}
    }
    fun test(account:ChatAccount,model:String):String=respond(account,model,JSONArray().put(JSONObject().put("role","user").put("content","Say exactly: Secretary connection successful.")))
    fun respond(account:ChatAccount,model:String,input:JSONArray,instructions:String?=null):String=stage("Inference","api.openai.com"){responseRequest(account,model,input,instructions)}
    private fun responseRequest(account:ChatAccount,model:String,input:JSONArray,instructions:String?):String{
        requireAuth(account.planAllowed,"ChatGPT plan access was not granted.")
        val body=JSONObject().put("model",model).put("store",false).put("stream",true)
            .put("input",input)
        if(instructions!=null)body.put("instructions",instructions)
        val c=connect("$RESOURCE/responses",body.toString(),account.accessToken,"application/json","text/event-stream")
        try{
            checkStatus(c)
            val reader=c.inputStream.bufferedReader(StandardCharsets.UTF_8)
            val result=StringBuilder()
            var completed=false;var count=0
            while(true){
                val line=boundedLine(reader,1024*1024)?:break
                if(!line.startsWith("data:"))continue
                val payload=line.substringAfter("data:").trim()
                if(payload=="[DONE]")break
                val event=JSONObject(payload)
                when(event.optString("type")){
                    "response.output_text.delta"->{result.append(event.optString("delta"));if(result.length>65536)fail("Test response too long.")}
                    "response.completed"->{completed=true;break}
                    "response.failed","response.incomplete","error"->{
                        val code=(event.optJSONObject("response")?.optJSONObject("error")?.optString("code")?:event.optString("code")).takeIf{Regex("[A-Za-z0-9_-]{1,80}").matches(it)}
                        fail("Inference did not complete"+(code?.let{" · $it"}?:"")+".")
                    }
                }
                if(++count>10000)fail("Too many stream events.")
            }
            requireAuth(completed,"Connection ended before inference completed.")
            requireAuth(result.isNotBlank(),"Inference completed without text.")
            return result.toString()
        }finally{c.disconnect()}
    }
}

// Fail closed on unsupported signing algorithms. Never trust an unverified identity claim.
internal fun verifyIdentity(jwt:String,client:String,nonce:String,access:String,jwks:JSONObject,now:Long):JSONObject{
    val parts=jwt.split('.')
    requireAuth(parts.size==3&&jwt.length<=65536,"Invalid identity token.")
    val header=JSONObject(String(decode64(parts[0]),StandardCharsets.UTF_8))
    requireAuth(header.optString("alg")=="RS256","Unsupported identity signature algorithm.")
    val kid=header.optString("kid")
    requireAuth(kid.isNotBlank(),"Missing signing key ID.")
    val keys=jwks.getJSONArray("keys")
    val candidates=(0 until keys.length()).map{keys.getJSONObject(it)}.filter{it.optString("kid")==kid&&it.optString("kty")=="RSA"&&it.optString("use","sig")=="sig"&&it.optString("alg","RS256")=="RS256"}
    requireAuth(candidates.size==1,"Identity signing key unavailable.")
    val key=candidates.single()
    val n=BigInteger(1,decode64(key.getString("n")));val e=BigInteger(1,decode64(key.getString("e")))
    requireAuth(n.bitLength()>=2048,"Signing key is too small.")
    val publicKey=KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n,e))
    val signature=Signature.getInstance("SHA256withRSA")
    signature.initVerify(publicKey);signature.update((parts[0]+"."+parts[1]).toByteArray(StandardCharsets.US_ASCII))
    requireAuth(signature.verify(decode64(parts[2])),"Identity signature verification failed.")
    val o=JSONObject(String(decode64(parts[1]),StandardCharsets.UTF_8))
    val audience=when(val a=o.opt("aud")){is String->listOf(a);is JSONArray->(0 until a.length()).map{a.getString(it)};else->emptyList()}
    requireAuth(o.optString("iss")==AUTH&&client in audience&&(audience.size==1||o.optString("azp")==client),"Identity issuer or audience did not match.")
    requireAuth(!o.has("azp")||o.optString("azp")==client,"Identity authorized party did not match.")
    requireAuth(o.has("exp")&&o.has("iat")&&o.optLong("exp")>now-5&&o.optLong("iat")<=now+5&&(!o.has("nbf")||o.optLong("nbf")<=now+5),"Identity token expired or not yet valid.")
    requireAuth(same(o.optString("nonce"),nonce)&&o.optString("sub").isNotBlank(),"Identity nonce or subject did not match.")
    if(o.has("at_hash")&&access.isNotBlank())requireAuth(same(o.getString("at_hash"),b64url(sha256(access.toByteArray(StandardCharsets.US_ASCII)).copyOfRange(0,16))),"Access token hash did not match.")
    return o
}
