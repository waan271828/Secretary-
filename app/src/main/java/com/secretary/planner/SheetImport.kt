package com.secretary.planner

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import org.json.JSONObject

data class SheetImportResult(val tasks: List<Task>,val rejected: List<String>,val deletedIds:Set<String> = emptySet())

object SheetImport {
    private val ruDate=DateTimeFormatter.ofPattern("d.M.uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT)
    private fun date(s:String):LocalDate? = s.trim().takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrElse { LocalDate.parse(s.trim(),ruDate) } }
    // Supports quoted commas, doubled quotes and multiline cells in Google Sheets CSV.
    fun parse(input:String):List<List<String>> {
        val rows=mutableListOf<List<String>>(); val row=mutableListOf<String>(); val cell=StringBuilder()
        var quoted=false; var i=0; val text=input.removePrefix("\uFEFF")
        fun field(){row.add(cell.toString());cell.setLength(0)}
        fun record(){field();rows.add(row.toList());row.clear()}
        while(i<text.length){
            val c=text[i++]
            if(quoted) {
                if(c=='"') { if(i<text.length && text[i]=='"'){cell.append('"');i++} else quoted=false }
                else cell.append(c)
            } else when(c) {
                '"' -> { require(cell.isEmpty()) { "Некорректный CSV" };quoted=true }
                ',' -> field()
                '\r' -> { if(i<text.length && text[i]=='\n')i++;record() }
                '\n' -> record()
                else -> cell.append(c)
            }
        }
        require(!quoted){"Незакрытая кавычка в CSV"}
        if(cell.isNotEmpty()||row.isNotEmpty())record()
        return rows
    }
    fun decode(csv:String):SheetImportResult {
        val rows=parse(csv);require(rows.isNotEmpty()){"Пустой файл"}
        val headers=rows.first().map { it.trim() }
        require(headers.toSet().containsAll(listOf("ID","Задача","Статус","Плановая дата","Повтор","Интервал","Дни недели (1–7)"))){"Выбери CSV листа «База задач»"}
        require(headers.size==headers.toSet().size){"Повторяющиеся заголовки"}
        val tasks=mutableListOf<Task>();val errors=mutableListOf<String>();val seen=mutableSetOf<String>();val deleted=mutableSetOf<String>()
        rows.drop(1).forEachIndexed { i,row ->
            val m=headers.mapIndexed { n,h -> h to (row.getOrNull(n)?:"") }.toMap()
            fun v(h:String)=m[h].orEmpty().trim()
            val id=v("ID");if(id.isEmpty() && row.all { it.isBlank() })return@forEachIndexed
            runCatching {
                require(id.isNotEmpty() && id !in seen){"Пустой или повторный ID"}
                val title=v("Задача");require(title.isNotBlank()){"Нет названия"}
                val date=date(v("Плановая дата"));val anchor=date?:LocalDate.of(1970,1,1)
                val repeat=when(v("Повтор").lowercase()) { "" ,"none" -> Repeat.NONE; "daily" -> Repeat.DAILY; "weekly" -> Repeat.WEEKLY; "monthly" -> Repeat.MONTHLY; "yearly" -> Repeat.YEARLY; else -> error("Неизвестное повторение") }
                require(date!=null || repeat==Repeat.NONE){"Повтор без даты"}
                val interval=v("Интервал").let { if(it.isEmpty())1 else it.toInt() };require(interval in 1..10000){"Некорректный интервал"}
                val days=v("Дни недели (1–7)").split(',', ';',' ').filter { it.isNotBlank() }.map { it.toInt() }.toSet();require(days.all { it in 1..7 }){"Некорректные дни недели"}
                val status=v("Статус").lowercase();if(status in listOf("удалено","deleted")){seen.add(id);deleted.add("sheet:"+id);return@forEachIndexed};require(status in listOf("открыто","выполнено","open","completed")){"Неизвестный статус"}
                val area=when(v("Сфера").lowercase()){ "университет","учёба","учеба"->Area.STUDY; "японский"->Area.JAPANESE; "проекты"->Area.PROJECT; "переезд","япония"->Area.JAPAN; "отдых"->Area.REST;else->Area.OTHER}
                val mins=v("Оценка, мин").let { if(it.isBlank())0 else it.toInt() };require(mins in 0..1440){"Некорректная оценка времени"}
                val priority=v("Приоритет").let { it.toIntOrNull()?.coerceIn(1,3) ?: 2 }
                val limit=v("Лимит повторов").takeIf { it.isNotEmpty() }?.toInt();require(limit==null||limit>0)
                val md=v("Тип повтора: день месяца").takeIf { it.isNotEmpty() }?.toInt();require(md==null||md==-1||md in 1..31)
                val mw=v("Тип повтора: неделя месяца").takeIf { it.isNotEmpty() }?.toInt();require(mw==null||mw==-1||mw in 1..5)
                val wd=v("Тип повтора: день недели").takeIf { it.isNotEmpty() }?.toInt();require(wd==null||wd in 1..7)
                require((mw==null)==(wd==null)){"Неполное правило недели месяца"}
                val end=date(v("Повтор до"))
                val time=v("Время").takeIf { it.isNotEmpty() }?.let(LocalTime::parse)
                val rule=runCatching{JSONObject(v("Правило JSON"))}.getOrNull()
                val history=rule?.optJSONObject("secretaryHistory")
                fun historyDates(key:String):Set<LocalDate> = history?.optJSONArray(key)?.let{a->(0 until a.length()).mapNotNull{runCatching{LocalDate.parse(a.getString(it))}.getOrNull()}.toSet()}?:emptySet()
                val historyCompleted = historyDates("completed")
                val completed = (if (repeat == Repeat.NONE) historyCompleted - anchor else historyCompleted) +
                    (if (status in setOf("выполнено", "completed")) setOf(anchor) else emptySet())
                val t=Task(id="sheet:"+id,title=title,english=v("English / заметки"),date=anchor,time=time,minutes=mins,area=area,repeat=repeat,priority=priority,completed=completed,skipped=historyDates("skipped"),unscheduled=date==null,interval=interval,weekdays=days,until=end,maxOccurrences=limit,monthDay=md,monthWeek=mw,monthWeekday=wd,source=m,reminder=rule?.optBoolean("secretaryReminder",title=="水分補給")?: (title=="水分補給"))
                seen.add(id);tasks.add(t)
            }.onFailure { errors.add("Строка ${i+2}: ${it.message ?: "Ошибка данных"}") }
        }
        return SheetImportResult(tasks,errors,deleted)
    }
}
