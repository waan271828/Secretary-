package com.secretary.planner

import android.content.Context
import org.json.JSONObject
import org.json.JSONArray

internal object PlannerBackup {
    // No auth tokens, sync credentials, chat data, biometric flags or running deadlines.
    private val settings=setOf("theme","accent","touchFeedback","dynamic","language","compactTasks","times","categories","hiddenCategories",
        "workingStart","workingEnd","quietStart","quietEnd","minimal","adaptiveEnabled","proactiveSuggestions","autoBreak")
    private fun allowed(group:String,k:String)=when(group){
        "settings"->k in settings || k.startsWith("preset:")
        "focus"->k in setOf("focus","short","long","cycle","count","defaultFocus") || listOf("minutes:","taskMinutes:","activity:").any{k.startsWith(it)}
        "day-focus"-> k.startsWith("enabled:") || k.startsWith("priorities:")
        else->false
    }
    private val groups=listOf("settings","focus","day-focus")
    fun export(c:Context,state:State):String {
        val data=JSONObject(Store.encode(state,false))
        val device=JSONObject()
        for(group in groups){
            val values=JSONObject()
            c.getSharedPreferences("secretary-$group",0).all.forEach{(k,v)->
                if(allowed(group,k))values.put(k,if(v is Set<*>) JSONArray(v.toList()) else v)
            }
            device.put(group,values)
        }
        return data.put("device",device).toString()
    }
    fun validate(data:JSONObject?):JSONObject? {
        if(data==null)return null
        for(group in groups){
            val o=data.getJSONObject(group)
            for(k in o.keys()){
                require(allowed(group,k))
                when {
                    k=="hiddenCategories" -> {
                        val values=o.getJSONArray(k)
                        require((0 until values.length()).all{values.get(it) is String})
                    }
                    k=="touchFeedback" -> require(FeedbackMode.entries.any{it.name==o.get(k)})
                    k.startsWith("activity:") -> ActivityEntry.from(JSONObject(o.getString(k)))
                    k in setOf("dynamic","compactTasks","minimal","adaptiveEnabled","proactiveSuggestions","autoBreak") || k.startsWith("enabled:") -> require(o.get(k) is Boolean)
                    k in setOf("theme","accent","language","times","categories") || k.startsWith("priorities:") -> require(o.get(k) is String)
                    else -> {
                        val n=o.get(k)
                        require(n is Int && n>=0)
                        when {
                            k=="cycle" -> require(n in 1..12)
                            k=="short" -> require(n in 1..60)
                            k=="long" -> require(n in 1..120)
                            k=="focus" || k=="defaultFocus" || k.startsWith("preset:") -> require(n in 1..180)
                        }
                        if(k in setOf("workingStart","workingEnd","quietStart","quietEnd"))require(n<=24)
                    }
                }
            }
        }
        return data
    }
    fun restore(c:Context,data:JSONObject) {
        validate(data)
        for(group in groups){
            val p=c.getSharedPreferences("secretary-$group",0)
            val out=p.edit()
            p.all.keys.filter{allowed(group,it)}.forEach { out.remove(it) }
            val o=data.getJSONObject(group)
            for(k in o.keys())when(val v=o.get(k)){
                is String -> out.putString(k,v)
                is Int -> out.putInt(k,v)
                is Boolean -> out.putBoolean(k,v)
                is JSONArray -> out.putStringSet(k,(0 until v.length()).map{v.getString(it)}.toSet())
            }
            if(group=="focus")out.remove("reviewTask").remove("reviewDay").remove("remaining").remove("end").remove("task").remove("phase")
            check(out.commit())
        }
    }
}
