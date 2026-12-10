package com.secretary.planner

import java.util.UUID
import org.json.JSONObject

data class CollectionRecord(val id:String,val sourceName:String,val name:String="",val deleted:Boolean=false){
    fun json()=JSONObject().put("id",id).put("sourceName",sourceName).put("name",name).put("deleted",deleted)
    companion object{
        fun fromJson(o:JSONObject)=CollectionRecord(o.getString("id"),o.getString("sourceName"),o.optString("name"),o.optBoolean("deleted"))
    }
}
internal fun Task.collectionKey():String=source["ID списка (источник)"]?.takeIf{it.isNotBlank()}?:"legacy:"+listName()
internal fun CollectionRecord.displayName():String=name.ifBlank{referenceLabel(sourceName)}
internal fun CollectionRecord.sourceId():String=if(id.startsWith("legacy:"))"" else id
internal data class CollectionConflict(val id:String,val remote:CollectionRecord?)
internal object CollectionCatalog{
    fun visibleRecords(state:State):Map<String,CollectionRecord>{
        val inferred=state.tasks.filterNot{it.isActionable()}.associate{it.collectionKey() to CollectionRecord(it.collectionKey(),it.listName())}
        return inferred+state.collections.filterValues{it.sourceName !in setOf("タスク","宿題")}
    }
    fun validName(name:String):Boolean=name.isNotBlank()&&name.trim().length<=100&&name.trim() !in setOf("タスク","宿題")&&name.none{it.isISOControl()}
    fun create(name:String):CollectionRecord{
        require(validName(name))
        return CollectionRecord("list-"+UUID.randomUUID(),name.trim(),name.trim())
    }
    fun change(state:State,record:CollectionRecord):State{
        require(record.sourceName !in setOf("タスク","宿題"))
        return state.copy(collections=state.collections+(record.id to record),collectionPending=state.collectionPending+record.id)
    }
    fun merge(state:State,remote:Map<String,CollectionRecord>):Pair<State,List<CollectionConflict>>{
        val catalog=state.collections.toMutableMap()
        val base=state.collectionBase.toMutableMap()
        val pending=state.collectionPending.toMutableSet()
        val conflicts=mutableListOf<CollectionConflict>()
        for(id in remote.keys+pending.toSet()){
            val incoming=remote[id]
            if(id in pending){
                if(catalog[id]==incoming){pending.remove(id);if(incoming!=null)base[id]=incoming}
                else if(base[id]!=incoming)conflicts.add(CollectionConflict(id,incoming))
            }else if(incoming!=null){catalog[id]=incoming;base[id]=incoming}
        }
        return state.copy(collections=catalog,collectionBase=base,collectionPending=pending) to conflicts
    }
    fun acknowledge(state:State,sent:CollectionRecord,remote:CollectionRecord):State{
        val unchanged=state.collections[sent.id]==sent
        return state.copy(collections=if(unchanged)state.collections+(remote.id to remote)else state.collections,
            collectionBase=state.collectionBase+(remote.id to remote),
            collectionPending=if(unchanged)state.collectionPending-sent.id else state.collectionPending)
    }
    fun resolve(state:State,conflict:CollectionConflict,keepLocal:Boolean):State{
        val id=conflict.id
        val remote=conflict.remote
        val base=if(remote==null)state.collectionBase-id else state.collectionBase+(id to remote)
        if(keepLocal)return state.copy(collectionBase=base)
        val catalog=if(remote==null)state.collections-id else state.collections+(id to remote)
        return state.copy(collections=catalog,collectionBase=base,collectionPending=state.collectionPending-id)
    }
    fun preserveLastItem(before:State,after:State):State{
        val remaining=after.tasks.filterNot{it.isActionable()}.map{it.collectionKey()}.toSet()
        var result=after
        before.tasks.filterNot{it.isActionable()}.groupBy{it.collectionKey()}.forEach{(id,items)->
            if(id !in remaining&&id !in result.collections)
                result=change(result,CollectionRecord(id,items.first().listName()))
        }
        return result
    }
}
