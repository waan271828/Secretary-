package com.secretary.planner

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_AI_CHATS=10
internal const val AI_CHAT_TTL=10L*24*60*60*1000
internal const val MAX_AI_TURNS=40
internal data class PersonalProfile(val priorities:String="",val routines:String="",val constraints:String="",val preferences:String="",val memory:String=""){
    fun json()=JSONObject().put("priorities",priorities).put("routines",routines).put("constraints",constraints).put("preferences",preferences).put("memory",memory)
    companion object{
        fun from(o:JSONObject)=PersonalProfile(o.optString("priorities").take(1500),o.optString("routines").take(1500),o.optString("constraints").take(1500),o.optString("preferences").take(1500),o.optString("memory").take(3000))
    }
}
internal data class SavedAiChat(val id:String=UUID.randomUUID().toString(),val title:String="",val updated:Long=System.currentTimeMillis(),val turns:List<AiTurn> = emptyList(),val pending:String=""){
    fun append(turn:AiTurn,now:Long=System.currentTimeMillis()):SavedAiChat?{
        if(turns.size>=MAX_AI_TURNS)return null
        return copy(pending="",title=title.ifBlank{turn.question.trim().replace(Regex("\\s+")," ").take(70)},updated=now,turns=turns+AiTurn(turn.question.take(4000),turn.answer.take(12000)))
    }
    fun json()=JSONObject().put("id",id).put("title",title).put("updated",updated).put("pending",pending).put("turns",JSONArray(turns.map{JSONObject().put("question",it.question).put("answer",it.answer)}))
    companion object{
        fun from(o:JSONObject):SavedAiChat{
            val a=o.getJSONArray("turns");require(a.length()<=MAX_AI_TURNS)
            return SavedAiChat(o.getString("id"),o.optString("title").take(100),o.optLong("updated"),(0 until a.length()).map{val t=a.getJSONObject(it);AiTurn(t.getString("question").take(4000),t.getString("answer").take(12000))},o.optString("pending").take(4000))
        }
    }
}
internal data class AiMemory(val profile:PersonalProfile=PersonalProfile(),val chats:List<SavedAiChat> = emptyList(),val activeId:String?=null){
    val active:SavedAiChat? get()=chats.find{it.id==activeId}
    fun prune(now:Long=System.currentTimeMillis()):AiMemory{
        val retained=chats.filter{now-it.updated<AI_CHAT_TTL}.sortedByDescending{it.updated}.take(MAX_AI_CHATS)
        return copy(chats=retained,activeId=activeId?.takeIf{id->retained.any{it.id==id}})
    }
    fun newChat():AiMemory?{
        val now=System.currentTimeMillis();val chat=SavedAiChat(updated=now)
        val retained=prune(now).chats.take(MAX_AI_CHATS-1)
        return copy(chats=listOf(chat)+retained,activeId=chat.id)
    }
    fun open(id:String):AiMemory=copy(chats=chats.map{if(it.id==id)it.copy(updated=System.currentTimeMillis())else it},activeId=id)
    fun replace(chat:SavedAiChat):AiMemory=copy(chats=chats.map{if(it.id==chat.id)chat else it})
    fun delete(id:String):AiMemory=copy(chats=chats.filterNot{it.id==id},activeId=if(activeId==id)null else activeId)
    fun json()=JSONObject().put("version",1).put("profile",profile.json()).put("chats",JSONArray(chats.map{it.json()})).put("active",activeId.orEmpty())
    companion object{
        fun from(o:JSONObject):AiMemory{
            require(o.getInt("version")==1)
            val a=o.getJSONArray("chats");require(a.length()<=20)
            val chats=(0 until a.length()).map{SavedAiChat.from(a.getJSONObject(it))}
            require(chats.map{it.id}.distinct().size==chats.size)
            return AiMemory(PersonalProfile.from(o.getJSONObject("profile")),chats,o.optString("active").takeIf{id->chats.any{it.id==id}})
        }
    }
}
// Separate encrypted per-identity archive. No task backups or Sheets synchronization.
internal interface AiArchive {
    fun load():AiMemory
    fun save(expected:AiMemory,next:AiMemory):Boolean
}
internal class AiMemoryStore(context:Context,subject:String):AiArchive{
    private val identity=MessageDigest.getInstance("SHA-256").digest(subject.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
    private val file=AtomicFile(File(context.applicationContext.filesDir,"ai-memory-$identity.bin"))
    private fun key():SecretKey{
        val alias="secretary-ai-memory-v1"
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun loadUnlocked():AiMemory{
        if(!file.baseFile.exists()&&!File(file.baseFile.path+".bak").exists())return AiMemory()
        val bytes=file.readFully();require(bytes.size in 29..(24*1024*1024))
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        cipher.updateAAD(identity.toByteArray(Charsets.UTF_8))
        return AiMemory.from(JSONObject(String(cipher.doFinal(bytes.copyOfRange(12,bytes.size)),Charsets.UTF_8)))
    }
    override fun load():AiMemory=synchronized(lock){val old=loadUnlocked();val next=old.prune();if(old!=next)check(save(old,next));next}
    override fun save(expected:AiMemory,next:AiMemory):Boolean=synchronized(lock){
        if(loadUnlocked()!=expected)return@synchronized false
        val plain=next.json().toString().toByteArray(Charsets.UTF_8)
        require(plain.size<=20*1024*1024)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key());cipher.updateAAD(identity.toByteArray(Charsets.UTF_8))
        val bytes=cipher.iv+cipher.doFinal(plain)
        val out=file.startWrite()
        try{out.write(bytes);file.finishWrite(out);true}catch(e:Exception){file.failWrite(out);throw e}
    }
    companion object{private val lock=Any()}
}
