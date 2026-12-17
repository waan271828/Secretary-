package com.secretary.planner

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

internal object ObsidianMarkdown {
    private val checkbox=Regex("""^\s*(?:[-*+]\s+|\d+\.\s+)\[ ]\s+(.+?)\s*$""")
    private fun clean(value:String)=value.replace(Regex("[\\r\\n]+")," ").trim()
    private fun key(value:String)=clean(value).lowercase(Locale.ROOT)
    fun taskTitles(markdown:String,existing:List<Task>):List<String>{
        val known=existing.map{key(it.title)}.toMutableSet()
        var fence:Char?=null
        return buildList {
            for(line in markdown.lineSequence()){
                val trimmed=line.trimStart()
                if(trimmed.startsWith("```")||trimmed.startsWith("~~~")){
                    val marker=trimmed.first()
                    if(fence==null)fence=marker else if(fence==marker)fence=null
                    continue
                }
                if(fence!=null)continue
                val title=checkbox.matchEntire(line)?.groupValues?.get(1)?.let(::clean)?.take(300)?:continue
                if(title.isNotBlank()&&known.add(key(title)))add(title)
                if(size>=200)break
            }
        }
    }
    fun export(state:State,day:LocalDate,focus:Int,entries:List<ActivityEntry>):String=buildString{
        appendLine("# Secretary — $day")
        val stats=Analytics.build(state,day,1,entries,{focus},{false}).days.single()
        appendLine()
        appendLine("- Focus: ${stats.focus} min")
        appendLine("- Recovery: ${stats.recordedRest} min")
        appendLine("- Completed tasks: ${stats.completed}")
        appendLine()
        appendLine("## Agenda")
        val agenda=tasksOn(state.tasks,day).filterNot{it.reminder}
        if(agenda.isEmpty())appendLine("No scheduled tasks.")
        agenda.forEach{task->
            appendLine("- [${if(task.isDone(day)) "x" else " "}] ${clean(task.title)}")
            task.time?.let{appendLine("  - Time: $it")}
        }
        appendLine()
        appendLine("## Unscheduled")
        state.tasks.filter{it.isActionable()&&it.unscheduled&&!it.reminder&&!it.extra.archived&&!it.isDone(it.date)&&!it.isSkipped(it.date)}.forEach{appendLine("- [ ] ${clean(it.title)}")}
    }
}

@Composable internal fun HomeStatistics(stats:AnalyticsDay,open:()->Unit){
    ElevatedCard(onClick=open,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Icon(Icons.Outlined.Analytics,null,tint=MaterialTheme.colorScheme.primary)
                Text(tr("Today's statistics","今日の統計"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Icon(Icons.Outlined.ChevronRight,tr("Statistics","統計"))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(tr("Focus time","集中時間") to minutesLabel(stats.focus),tr("Rest time","休憩時間") to minutesLabel(stats.recordedRest),tr("Completed","完了") to stats.completed.toString()).forEach{(label,value)->
                    Column(Modifier.weight(1f)){
                        Text(value,style=MaterialTheme.typography.titleLarge)
                        Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable internal fun ObsidianPanel(state:State,day:LocalDate,focus:Int,records:List<ActivityEntry>,close:()->Unit,importTasks:(List<Task>)->Boolean){
    val context=LocalContext.current
    val prefs=remember{DeviceFeatures.prefs(context)}
    val scope=rememberCoroutineScope()
    var vault by remember{mutableStateOf(prefs.getString("obsidianVault","").orEmpty())}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var candidates by remember{mutableStateOf(emptyList<String>())}
    var selected by remember{mutableStateOf(emptySet<String>())}
    val latestState by rememberUpdatedState(state)
    val exportMarkdown=ObsidianMarkdown.export(state,day,focus,records)
    val currentMarkdown by rememberUpdatedState(exportMarkdown)
    val writer=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")){uri->
        if(uri!=null){
            val snapshot=currentMarkdown
            busy=true
            scope.launch{
                message=try{
                    withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri,"wt")?.use{it.write(snapshot.toByteArray(Charsets.UTF_8))}?:error("No output stream")}
                    tr("Markdown saved. Open the note in Obsidian.","Markdownを保存しました。Obsidianで開いてください。")
                }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){tr("Could not save Markdown.","Markdownを保存できませんでした。")}
                finally{busy=false}
            }
        }
    }
    val reader=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            busy=true
            scope.launch {
                message=try{
                    val contents=withContext(Dispatchers.IO){
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use{r->
                            val buffer=CharArray(8192);val out=StringBuilder()
                            while(true){val n=r.read(buffer);if(n<0)break;out.append(buffer,0,n);require(out.length<=1_000_000)}
                            out.toString()
                        }?:error("No input stream")
                    }
                    candidates=ObsidianMarkdown.taskTitles(contents,latestState.tasks)
                    selected=candidates.toSet()
                    if(candidates.isEmpty())tr("No new unchecked tasks found.","新しい未完了タスクがありません。")else tr("Review tasks before importing.","インポート前にタスクを確認してください。")
                }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){tr("Could not read Markdown (limit: 1 MB).","Markdownを読み込めませんでした（上限1 MB）。")}
                finally{busy=false}
            }
        }
    }
    SecretaryPanel(onDismissRequest=close,title={Text("Obsidian")},confirmButton={MotionTextButton(onClick=close){Text(tr("Done","完了"))}},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text(tr("Work with your vault using Markdown files. No plugin or account is required.","MarkdownファイルでVaultと連携します。プラグインやアカウントは不要です。"))
            OutlinedTextField(vault,{vault=it;prefs.edit().putString("obsidianVault",it.trim()).apply()},label={Text(tr("Vault name (optional)","Vault名（任意）"))},singleLine=true,modifier=Modifier.fillMaxWidth())
            MotionOutlinedButton(onClick={
                val uri=Uri.Builder().scheme("obsidian").authority("open").apply{if(vault.isNotBlank())appendQueryParameter("vault",vault.trim())}.build()
                message=try{context.startActivity(Intent(Intent.ACTION_VIEW,uri));""}catch(_:Exception){tr("Could not open Obsidian. Make sure it is installed.","Obsidianを開けませんでした。インストールを確認してください。")}
            },modifier=Modifier.fillMaxWidth()){Text(tr("Open Obsidian","Obsidianを開く"))}
            HorizontalDivider()
            Text(tr("Export today","今日をエクスポート"),style=MaterialTheme.typography.titleMedium)
            Text(tr("Save agenda, task checkboxes and statistics as a Markdown note. Choose your vault folder in the Android file picker. Personal check-in notes are not included.","予定、タスク、統計をMarkdownに保存します。Androidのファイル選択でVaultを選んでください。個人の振り返りメモは含まれません。"),style=MaterialTheme.typography.bodySmall)
            MotionButton(enabled=!busy,onClick={writer.launch("Secretary-$day.md")},modifier=Modifier.fillMaxWidth()){Text(tr("Save Markdown note","Markdownノートを保存"))}
            HorizontalDivider()
            Text(tr("Import tasks","タスクをインポート"),style=MaterialTheme.typography.titleMedium)
            Text(tr("Choose a Markdown note. Only unchecked checklist items are imported, into your inbox. Existing task titles are skipped.","Markdownノートを選択します。未完了項目のみ受信箱に追加し、既存のタスク名は除外します。"),style=MaterialTheme.typography.bodySmall)
            MotionOutlinedButton(enabled=!busy,onClick={reader.launch(arrayOf("text/*","application/octet-stream"))},modifier=Modifier.fillMaxWidth()){Text(tr("Choose Markdown file","Markdownファイルを選択"))}
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall)
            if(candidates.isNotEmpty()){
                Text(tr("Selected","選択済み")+" · "+selected.size+"/"+candidates.size)
                candidates.forEach{title->
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(title in selected,{checked->selected=if(checked)selected+title else selected-title});Text(title,Modifier.weight(1f))}
                }
                MotionButton(enabled=selected.isNotEmpty()&&!busy,onClick={
                    val existing=latestState.tasks.map{it.title.trim().lowercase(Locale.ROOT)}.toSet()
                    val tasks=candidates.filter{it in selected&&it.trim().lowercase(Locale.ROOT) !in existing}.map{Task(title=it,date=day,unscheduled=true,minutes=0)}
                    if(tasks.isNotEmpty()&&importTasks(tasks)){message=tr("Tasks imported","タスクをインポートしました")+" · "+tasks.size;candidates=emptyList();selected=emptySet()}
                    else message=tr("No tasks imported. Check for duplicates or saving errors.","追加できませんでした。重複や保存エラーを確認してください。")
                },modifier=Modifier.fillMaxWidth()){Text(tr("Import selected","選択項目をインポート"))}
            }
        }
    })
}
