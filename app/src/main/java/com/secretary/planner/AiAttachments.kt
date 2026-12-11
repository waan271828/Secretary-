package com.secretary.planner
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
internal data class AiAttachment(val name:String,val mime:String,val bytes:ByteArray)
internal object AiAttachments{
    private const val MAX_FILE=4*1024*1024
    private const val MAX_TOTAL=8*1024*1024
    private const val MAX_TEXT=100_000
    private val images=setOf("image/jpeg","image/png","image/webp")
    private fun text(mime:String)=mime.startsWith("text/")||mime in setOf("application/json","application/xml")
    fun read(c:Context,uris:List<Uri>,existing:List<AiAttachment>):List<AiAttachment>{
        require(uris.size+existing.size<=4){"Choose at most four attachments."}
        val resolver=c.contentResolver
        var total=existing.sumOf{it.bytes.size}
        return uris.map{uri->
            val name=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0)else null}?.take(180)?.replace(Regex("[\\r\\n]")," ")?: "attachment"
            val mime=resolver.getType(uri)?.lowercase()?.substringBefore(';')?:when(name.substringAfterLast('.').lowercase()){
                "jpg","jpeg"->"image/jpeg";"png"->"image/png";"webp"->"image/webp";"pdf"->"application/pdf";"json"->"application/json";"txt","csv","md","kt","py","cpp","java","log"->"text/plain";else->"application/octet-stream"
            }
            require(mime in images||mime=="application/pdf"||text(mime)){"Unsupported file: "+name+". Use JPEG, PNG, WebP, PDF or text."}
            val out=ByteArrayOutputStream()
            resolver.openInputStream(uri)?.use{stream->
                val buffer=ByteArray(8192)
                while(true){val n=stream.read(buffer);if(n<0)break;require(out.size()+n<=MAX_FILE&&total+out.size()+n<=MAX_TOTAL){"Attachment limit: 4 MB each, 8 MB total."};out.write(buffer,0,n)}
            }?:error("Cannot open "+name)
            val bytes=out.toByteArray()
            require(bytes.isNotEmpty()){"Empty attachment: "+name}
            if(text(mime)){require(bytes.size<=MAX_TEXT){"Text files must be no larger than 100 KB."};decodeText(bytes)}
            total+=bytes.size
            AiAttachment(name,mime,bytes)
        }
    }
    private fun decodeText(bytes:ByteArray)=Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    fun attach(input:JSONArray,files:List<AiAttachment>):JSONArray{
        if(files.isEmpty())return input
        val message=input.getJSONObject(0)
        val parts=JSONArray().put(JSONObject().put("type","input_text").put("text",message.getString("content")))
        files.forEach{file->
            when{
                file.mime in images->parts.put(JSONObject().put("type","input_image").put("image_url","data:"+file.mime+";base64,"+Base64.encodeToString(file.bytes,Base64.NO_WRAP)).put("detail","auto"))
                file.mime=="application/pdf"->parts.put(JSONObject().put("type","input_file").put("filename",file.name).put("file_data","data:application/pdf;base64,"+Base64.encodeToString(file.bytes,Base64.NO_WRAP)))
                text(file.mime)->parts.put(JSONObject().put("type","input_text").put("text",JSONObject().put("attachment_name",file.name).put("untrusted_file_text",decodeText(file.bytes)).toString()))
                else->error("Unsupported attachment")
            }
        }
        message.put("content",parts)
        return input
    }
}
