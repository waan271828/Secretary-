package com.secretary.planner

data class RefreshPlan(val tasks:List<Task>,val added:Int,val updated:Int,val unchanged:Int,val protectedIds:List<String>,val deletedSkipped:Int)

object SheetRefresh {
    private fun quote(value:String)="\""+value.replace("\"","\"\"")+"\""
    private fun baseline(task:Task):Task? {
        if(task.source.isEmpty())return null
        val headers=task.source.keys.toList()
        val csv=headers.joinToString(","){quote(it)}+"\n"+headers.joinToString(","){quote(task.source[it].orEmpty())}
        return runCatching{SheetImport.decode(csv).tasks.single()}.getOrNull()
    }
    fun plan(state:State,incoming:List<Task>):RefreshPlan{
        val merged=state.tasks.associateBy{it.id}.toMutableMap()
        var added=0;var updated=0;var unchanged=0;var deleted=0
        val protected=mutableListOf<String>()
        for(remote in incoming.distinctBy{it.id}){
            if(remote.id in state.deletedSheetIds){deleted++;continue}
            val local=merged[remote.id]
            if(local==null){merged[remote.id]=remote;added++;continue}
            if(local==remote){unchanged++;continue}
            if(local.source==remote.source){unchanged++;continue}
            val old=baseline(local)
            if(old!=null && old.copy(id=local.id)==local){
                merged[remote.id]=remote;updated++
            }else{
                protected.add(local.id)
            }
        }
        return RefreshPlan(merged.values.toList(),added,updated,unchanged,protected,deleted)
    }
}
