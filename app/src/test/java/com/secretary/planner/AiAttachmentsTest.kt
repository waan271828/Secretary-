package com.secretary.planner
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class AiAttachmentsTest{
    @Test fun textFilesAreSeparateUntrustedInputParts(){
        val input=JSONArray().put(JSONObject().put("role","user").put("content","request"))
        val file=AiAttachment("notes.txt","text/plain","example text".toByteArray())
        val output=AiAttachments.attach(input,listOf(file))
        val content=output.getJSONObject(0).getJSONArray("content")
        assertEquals("request",content.getJSONObject(0).getString("text"))
        val attachment=JSONObject(content.getJSONObject(1).getString("text"))
        assertEquals("notes.txt",attachment.getString("attachment_name"))
        assertEquals("example text",attachment.getString("untrusted_file_text"))
    }
    @Test fun noAttachmentsPreservesExistingPayload(){
        val input=JSONArray().put(JSONObject().put("role","user").put("content","request"))
        assertSame(input,AiAttachments.attach(input,emptyList()))
    }
}
