package com.secretary.planner

import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.*
import org.json.JSONObject

internal val extraSaver=Saver<Extras,String>(save={it.json().toString()},restore={Extras.read(JSONObject(it))})
@Composable internal fun Strip(content:@Composable RowScope.()->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp),
        verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable internal fun ToolPanel(title:String,close:()->Unit,body:@Composable ColumnScope.()->Unit){
    SecretaryPanel(close,{Text(title)},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp),content=body)
    },confirmButton={MotionTextButton(onClick=close){Text(tr("Done","完了"))}})
}
@Composable internal fun Input(label:String,value:String,single:Boolean=true,set:(String)->Unit){
    OutlinedTextField(value,set,label={Text(label)},singleLine=single,modifier=Modifier.fillMaxWidth(),maxLines=if(single)1 else 8)
}
@Composable internal fun TaskExtras(x:Extras,task:Task?,examples:List<Task>,habit:Boolean,description:String,change:(Extras)->Unit){
    var expanded by rememberSaveable { mutableStateOf(false) }
    var datePicker by remember {mutableStateOf("")}
    val c=LocalContext.current
    val attach=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri->
        if(uri!=null)runCatching{
            c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            change(x.copy(links=(x.links+"\n"+uri).trim()))
        }.onFailure{Toast.makeText(c,"Could not retain file access",Toast.LENGTH_SHORT).show()}
    }
    val lines=x.checklist.lines().filter{it.isNotBlank()}
    if(lines.isNotEmpty()){
        Text("Checklist · ${lines.count{it.startsWith("[x] ")}}/${lines.size}",style=MaterialTheme.typography.titleMedium)
        lines.forEachIndexed { i,line->
            val done=line.startsWith("[x] ")
            val title=line.removePrefix("[x] ").removePrefix("[ ] ")
            Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(done,{ checked->
                    change(x.copy(checklist=lines.mapIndexed{j,l->if(i!=j)l else (if(checked)"[x] " else "[ ] ")+title}.joinToString("\n")))
                })
                Text(title)
            }
        }
    }
    Strip {
        MotionFilterChip(x.pinned,{change(x.copy(pinned=!x.pinned))},{Text("Pin")})
        MotionOutlinedButton({datePicker="due"}){Text(x.deadline.ifBlank{"Deadline"})}
        if(x.deadline.isNotBlank()) MotionTextButton({change(x.copy(deadline=""))}){Text("Clear deadline")}
        MotionFilterChip(expanded,{expanded=!expanded},{Text("Checklist, tags & more")})
    }
    if(expanded){
        Input("Checklist · one step per line",x.checklist,false){change(x.copy(checklist=it))}
        Input("Tags",x.tags){change(x.copy(tags=it))}
        Input("Routine name",x.routine){change(x.copy(routine=it))}
        Input("Waiting for",x.waiting){change(x.copy(waiting=it))}
        var menu by remember{mutableStateOf(false)}
        Box{
            MotionOutlinedButton({menu=true}){Text("Depends on · "+(examples.find{it.id==x.dependency}?.title?:if(x.dependency.isEmpty())"None" else "Missing task"))}
            DropdownMenu(menu,{menu=false}){
                DropdownMenuItem({Text("None")},{change(x.copy(dependency=""));menu=false})
                examples.filter{it.id!=task?.id&&it.repeat==Repeat.NONE&&it.extra.dependency.isEmpty()}.forEach{other->
                    DropdownMenuItem({Text(other.title)},{change(x.copy(dependency=other.id));menu=false})
                }
            }
        }
        Input("Links · one per line",x.links,false){change(x.copy(links=it))}
        MotionTextButton({attach.launch(arrayOf("*/*"))}){Text("Attach file or photo")}
        x.links.lines().filter{it.startsWith("https://")||it.startsWith("content://")}.forEach{link->
            MotionTextButton({runCatching{
                if(link.startsWith("content:"))require(c.contentResolver.persistedUriPermissions.any{it.uri==Uri.parse(link)&&it.isReadPermission})
                c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(link)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }.onFailure{Toast.makeText(c,"File unavailable on this device",Toast.LENGTH_SHORT).show()}}){Text(link.takeLast(52))}
        }
        NumberChoice("Travel or preparation on each side (min)",x.buffer,listOf(0,5,10,15,30,45,60)){change(x.copy(buffer=it))}
        Strip {
            MotionFilterChip(x.template,{change(x.copy(template=!x.template))},{Text("Use as template")})
            MotionFilterChip(x.review,{change(x.copy(review=!x.review))},{Text("Spaced review")})
        }
        if(x.review)Text("When you complete a one-off task, schedule the next review in 1, 3, 7 or 14 days.")
        if(description.isNotBlank())AiMarkdown(description)
    }
    if(habit){
        Input("Unit · pages, cards, minutes…",x.unit){change(x.copy(unit=it))}
        var target by rememberSaveable {mutableStateOf(x.target.toString())}
        Input("Daily target",target){
            target=it.filter(Char::isDigit).take(6)
            change(x.copy(target=target.toIntOrNull()?.coerceIn(1,100000)?:1))
        }
        NumberChoice("Weekly goal · days",x.weekly,(0..7).toList()){change(x.copy(weekly=it))}
        NumberChoice("Monthly goal · days",x.monthly,(0..31).toList()){change(x.copy(monthly=it))}
        Strip {
            MotionOutlinedButton({datePicker="vacation"}){Text("Vacation through "+x.vacation)}
            if(x.vacation.isNotBlank())MotionTextButton({change(x.copy(vacation=""))}){Text("Resume")}
        }
    }
    if(datePicker.isNotBlank())ScheduleDatePicker(LocalDate.now(),{datePicker=""}){
        change(if(datePicker=="due")x.copy(deadline=it.toString())else x.copy(vacation=it.toString(),vacationFrom=LocalDate.now().toString()));datePicker=""
    }
}

@Composable internal fun NumberChoice(label:String,value:Int,values:List<Int>,change:(Int)->Unit){
    Text("$label · $value",style=MaterialTheme.typography.labelLarge)
    Strip { values.forEach{ n->MotionFilterChip(value==n,{change(n)},{Text(n.toString())})} }
}

@Composable internal fun CapturePanel(day:LocalDate,tasks:List<Task>,close:()->Unit,save:(Task)->Unit,edit:(Task)->Unit){
    val c=LocalContext.current
    var text by rememberSaveable{mutableStateOf("")}
    var parse by rememberSaveable{mutableStateOf(true)}
    val speech=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){
        it.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let{result->text=result}
    }
    val focus=remember{FocusRequester()}
    ToolPanel(tr("Quick capture","クイック追加"),close){
        LaunchedEffect(Unit){focus.requestFocus()}
        OutlinedTextField(text,{text=it},label={Text(tr("Task, time, duration, #tag","タスク、時刻、所要時間、#タグ"))},modifier=Modifier.fillMaxWidth().floatingField().focusRequester(focus),
            placeholder={Text("Anki tomorrow 18:00 20m")})
        Strip {
            MotionFilterChip(parse,{parse=!parse},{Text(tr("Recognize dates","日付を認識"))})
            MotionOutlinedButton({runCatching{speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,appLanguage))}
                .onFailure{Toast.makeText(c,"Speech recognition unavailable",Toast.LENGTH_SHORT).show()}}){Text(tr("Voice","音声"))}
        }
        val t=remember(text,parse,day){if(parse)capture(text,LocalDateTime.now(),day)else text.trim().takeIf{it.isNotEmpty()}?.let{Task(title=it,date=day)}}
        if(t!=null){
            Text(t.title,style=MaterialTheme.typography.titleLarge)
            Text(listOfNotNull(t.date.toString(),t.time?.toString(),minutesLabel(t.minutes),t.repeat.label(),t.extra.tags.takeIf{it.isNotBlank()},if(t.priority==3)"High priority" else null).joinToString(" · "))
            Strip{
                MotionButton({save(t)}){Text(tr("Save","保存"))}
                MotionOutlinedButton({edit(t)}){Text(tr("Edit","編集"))}
                MotionOutlinedButton({save(t.copy(date=LocalDate.ofEpochDay(0),unscheduled=true,time=null,repeat=Repeat.NONE))},enabled=t.repeat==Repeat.NONE&&t.time==null){Text(tr("Inbox","受信箱"))}
            }
        }else if(text.isNotBlank())Text(tr("Check the date and time or turn off recognition.","日時を確認するか、日付の認識をオフにしてください。"))
        Text("Templates",style=MaterialTheme.typography.titleMedium)
        val presets=listOf(
            Task(title="Exam preparation",date=day,area=Area.STUDY,minutes=60).withExtra(Extras(checklist="Review lecture notes\nPractice problems\nTake a mock test\nCorrect mistakes",review=true)),
            Task(title="Japanese vocabulary",date=day,area=Area.JAPANESE,repeat=Repeat.DAILY,minutes=20,details=TaskDetails(habit=true,extra=Extras(routine="Morning",unit="cards",target=30))),
            Task(title="Japan application",date=day,area=Area.JAPAN).withExtra(Extras(checklist="Check requirements\nGather documents\nBook appointment\nSubmit application\nConfirm receipt")),
            Task(title="University lecture",date=day,area=Area.STUDY,repeat=Repeat.WEEKLY,minutes=90,time=LocalTime.of(9,0)),
            Task(title="Evening review",date=day,repeat=Repeat.DAILY,details=TaskDetails(habit=true,extra=Extras(routine="Evening",checklist="Review today\nPrepare tomorrow\nJournal")))
        )
        (tasks.filter{it.extra.template}+presets).forEach{task->
            MotionOutlinedButton({edit(task.fresh(day))},Modifier.fillMaxWidth()){Text(task.title)}
        }
    }
}
