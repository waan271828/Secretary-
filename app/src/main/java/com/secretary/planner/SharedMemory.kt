package com.secretary.planner
import org.json.JSONArray
import org.json.JSONObject
internal data class SharedMemoryRecord(val category:String,val topic:String,val value:String){
    fun json()=JSONObject().put("category",category).put("topic",topic).put("value",value)
}
internal fun decodeSharedMemory(array:JSONArray):List<SharedMemoryRecord>{
    require(array.length()<=200)
    var total=0
    return (0 until array.length()).map{i->
        val o=array.getJSONObject(i)
        val category=o.getString("category")
        val topic=o.getString("topic")
        val value=o.getString("value")
        require(category.length<=80&&topic.length<=200&&value.length<=4000)
        total+=category.length+topic.length+value.length
        require(total<=60000)
        SharedMemoryRecord(category,topic,value)
    }
}
