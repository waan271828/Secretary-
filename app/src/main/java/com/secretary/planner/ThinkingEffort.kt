package com.secretary.planner

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

private val levels=listOf("none","minimal","low","medium","high","xhigh","max")

internal fun modelEfforts(item:JSONObject):List<String> {
    val options=item.optJSONArray("supported_reasoning_levels")
        ?: item.optJSONArray("reasoning_efforts")
        ?: item.optJSONArray("efforts")
        ?: return listOf("low","medium","high")
    val advertised=(0 until options.length()).map { index ->
        options.optJSONObject(index)?.optString("effort") ?: options.optString(index)
    }
    return levels.filter { it in advertised }
}

internal fun effortLabel(value:String) = when(value) {
    "none" -> tr("None","なし")
    "minimal" -> tr("Minimal","最小")
    "low" -> tr("Low","低")
    "medium" -> tr("Medium","中")
    "high" -> tr("High","高")
    "xhigh" -> tr("Extra high","非常に高い")
    "max" -> tr("Maximum","最大")
    else -> tr("Model default","モデルの既定値")
}

internal fun effortKey(catalog:String,slug:String) = "$catalog:effort:$slug"

internal fun SharedPreferences.savedEffort(catalog:String,slug:String):String? {
    val value=getString(effortKey(catalog,slug),null) ?: return null
    val items=JSONArray(getString(catalog,"[]") ?: "[]")
    val item=(0 until items.length()).mapNotNull { items.optJSONObject(it) }
        .find { it.optString("slug")==slug } ?: return null
    return value.takeIf { it in modelEfforts(item) }
}

internal fun responseBody(model:String,input:JSONArray,instructions:String?,effort:String?):JSONObject {
    val body=JSONObject().put("model",model).put("store",false).put("stream",true).put("input",input)
    if(instructions!=null) body.put("instructions",instructions)
    if(effort!=null && effort in levels) body.put("reasoning",JSONObject().put("effort",effort))
    return body
}
