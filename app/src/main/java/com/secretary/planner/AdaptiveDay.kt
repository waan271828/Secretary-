package com.secretary.planner
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.work.*
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

internal class AdaptivePreferences(context:Context){
    private val p=context.getSharedPreferences("secretary-settings",Context.MODE_PRIVATE)
    var enabled by mutableStateOf(p.getBoolean("adaptiveEnabled",true));private set
    var autoMove by mutableStateOf(p.getBoolean("adaptiveAutoMove",false));private set
    var alerts by mutableStateOf(p.getBoolean("adaptiveAlerts",false));private set
    fun enable(v:Boolean){enabled=v;p.edit().putBoolean("adaptiveEnabled",v).apply()}
    fun move(v:Boolean){autoMove=v;p.edit().putBoolean("adaptiveAutoMove",v).apply()}
    fun notify(v:Boolean){alerts=v;p.edit().putBoolean("adaptiveAlerts",v).apply()}
    fun lastMoved(day:LocalDate)=p.getString("adaptiveMoveDay","")==day.toString()
    fun markMoved(day:LocalDate){p.edit().putString("adaptiveMoveDay",day.toString()).apply()}
}

@Composable internal fun AdaptiveCard(load:LoadEstimate,plan:AdaptivePlan,active:Boolean,onReview:()->Unit,onCheckin:()->Unit,onFocus:()->Unit){
    val label=when(load.level){
        LoadLevel.UNKNOWN->tr("Not enough data","データ不足")
        LoadLevel.LIGHT->tr("Light recorded load","記録負荷：低")
        LoadLevel.MODERATE->tr("Elevated recorded load","記録負荷：中")
        LoadLevel.HIGH->tr("High recorded load","記録負荷：高")
    }
    Surface(shape=RoundedCornerShape(24.dp),color=androidx.compose.ui.graphics.Color.Transparent,modifier=Modifier.fillMaxWidth().secretaryGlass(RoundedCornerShape(24.dp))){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(tr("Adaptive day","適応型の一日"),style=MaterialTheme.typography.titleMedium)
            Text(label,style=MaterialTheme.typography.titleSmall)
            Text(tr("Tracked work: ","記録作業：")+minutesLabel(load.worked)+" · "+tr("Reference budget: ","目安：")+minutesLabel(load.budget),style=MaterialTheme.typography.bodySmall)
            MotionProgress((load.worked.toFloat()/load.budget.coerceAtLeast(1)).coerceIn(0f,1f),modifier=Modifier.fillMaxWidth())
            if(load.reasons.isNotEmpty())Text(load.reasons.joinToString(" · "){when(it){
                "energy"->tr("Low energy","低い活力")
                "sleep"->tr("Short sleep","短い睡眠")
                "concentration"->tr("Low concentration","低い集中力")
                "motivation"->tr("Low motivation","意欲が低い")
                "stress"->tr("High stress","ストレスが高い")
                "budget"->tr("Work budget reached","作業の目安に到達")
                else->tr("Extended focus","長い集中")
            }},style=MaterialTheme.typography.bodySmall)
            Text(if(load.sampleDays>=5)tr("Based on recent recorded work days and check-in.","最近の作業記録と振り返りに基づく目安です。")else tr("Initial estimate; more logged days will personalize it.","初期推定です。記録が増えると個別化されます。"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(active)Text(tr("Active session protected. No automatic task moves now.","実行中のセッションを保護しています。自動移動は行いません。"),style=MaterialTheme.typography.bodySmall)
            else if(load.level==LoadLevel.HIGH)Text(tr("Consider recovery before more work.","次の作業の前に回復を検討しましょう。"),style=MaterialTheme.typography.bodyMedium)
            if(plan.moves.isNotEmpty())MotionTextButton(onClick=onReview,enabled=!active){Text(tr("Review ","確認：")+plan.moves.size+tr(" flexible task moves","件のタスク移動"))}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                MotionTextButton(onClick=onCheckin){Text(tr("Update check-in","振り返りを更新"))}
                if(!active&&plan.priorities.isNotEmpty())MotionTextButton(onClick=onFocus){Text(tr("Use priorities","優先事項を使用"))}
            }
        }
    }
}
@Composable internal fun AdaptiveMoveDialog(state:State,plan:AdaptivePlan,onClose:()->Unit,onApply:()->Unit){
    AlertDialog(onDismissRequest=onClose,title={Text(tr("Adjust the day","一日の調整"))},text={
        Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(tr("Only flexible unfinished tasks move. Fixed commitments and urgent work stay in place.","柔軟な未完了タスクのみ移動します。予定と緊急作業は維持します。"))
            plan.moves.forEach{(id,date)->Text((state.tasks.find{it.id==id}?.displayTitle()?:id)+" → "+date)}
        }
    },confirmButton={MotionButton(onClick=onApply){Text(tr("Apply adjustments","調整を適用"))}},dismissButton={MotionTextButton(onClick=onClose){Text(tr("Cancel","キャンセル"))}})
}

internal object AdaptiveAlerts{
    fun schedule(c:Context){
        val p=DeviceFeatures.prefs(c)
        val wm=WorkManager.getInstance(c)
        if(!p.getBoolean("adaptiveAlerts",false)||!p.getBoolean("adaptiveEnabled",true)){wm.cancelUniqueWork("secretary-adaptive-alerts");return}
        wm.enqueueUniquePeriodicWork("secretary-adaptive-alerts",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<AdaptiveAlertWorker>(30,TimeUnit.MINUTES).build())
    }
}
class AdaptiveAlertWorker(context:Context,params:WorkerParameters):Worker(context,params){
    override fun doWork():Result{
        val c=applicationContext
        val p=DeviceFeatures.prefs(c)
        val hour=LocalTime.now().hour
        if(!p.getBoolean("adaptiveAlerts",false)||!p.getBoolean("adaptiveEnabled",true)||!p.getBoolean("proactiveSuggestions",true)||!DeviceFeatures.allowed(c)||hour !in 8..20||AppPresence.active)return Result.success()
        val open=c.getSharedPreferences("secretary-open-focus",Context.MODE_PRIVATE)
        val timer=c.getSharedPreferences("secretary-focus",Context.MODE_PRIVATE)
        val phase=timer.getString("phase","FOCUS")
        val duration=when(phase){"SHORT"->timer.getInt("short",5);"LONG"->timer.getInt("long",15);else->timer.getInt("focus",25)}*60L
        if(open.getString("task","").orEmpty().isNotBlank()||timer.getLong("end",0)>0||timer.getLong("remaining",duration)!=duration)return Result.success()
        return try{
            val day=LocalDate.now()
            val state=Store(c).load()
            val records=ActivityLog(c).entries()
            val load=AdaptiveEngine.estimate(state,day,records,timer.getInt("minutes:"+day,0))
            val pending=state.tasks.count{it.suggestible()&&it.repeat==Repeat.NONE&&!it.isDone(it.date)&&DailyPlanner.deadline(it)?.let{d->d<=day.plusDays(1)}==true}
            val sent=c.getSharedPreferences("secretary-adaptive-alerts",Context.MODE_PRIVATE)
            val reasons=buildList{
                if(pending>0)add("deadline")
                if(load.level==LoadLevel.HIGH&&records.any{it.day==day&&it.kind.work})add("recovery")
                if(hour>=10&&state.checkins.none{it.date==day})add("checkin")
            }
            val reason=reasons.firstOrNull{sent.getString("sent:"+it,"")!=day.toString()}?:return Result.success()
            if(AppPresence.active)return Result.success()
            DeviceFeatures.adaptiveAlert(c,reason,pending)
            sent.edit().putString("sent:"+reason,day.toString()).apply()
            Result.success()
        }catch(e:Exception){Result.retry()}
    }
}
