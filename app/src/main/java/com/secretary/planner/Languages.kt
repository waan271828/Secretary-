package com.secretary.planner

import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

internal val languageNames = linkedMapOf(
    "en" to "English", "ja" to "日本語", "ru" to "Русский",
    "zh-Hans" to "简体中文", "zh-Hant" to "繁體中文", "es" to "Español",
    "fr" to "Français", "pt" to "Português"
)

private val catalogs = ConcurrentHashMap<String,Map<String,String>>()

internal fun localized(language:String, en:String, ja:String):String {
    if (language=="ja") return ja
    if (language=="en" || language !in languageNames) return en
    val values = catalogs.computeIfAbsent(language) { code ->
        val input = Task::class.java.getResourceAsStream("/secretary-locales/$code.json")
            ?: return@computeIfAbsent emptyMap()
        val data = input.bufferedReader().use { JSONObject(it.readText()) }
        data.keys().asSequence().associateWith { data.getString(it) }
    }
    val key=en.trim()
    val label=values[key] ?: return en
    return en.takeWhile { it.isWhitespace() } + label + en.takeLastWhile { it.isWhitespace() }
}
