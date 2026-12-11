package com.secretary.planner
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource

/** Shared memory approval stays in process, bound to a single signed-in identity. */
internal class AiSharedSession{
    private var subject:String?=null
    private var records:List<SharedMemoryRecord>?=null
    fun approved(id:String)=id==subject&&records!=null
    fun rows(id:String)=if(approved(id))records else null
    fun approve(id:String,rows:List<SharedMemoryRecord>){subject=id;records=rows.toList()}
    fun clear(){subject=null;records=null}
}
@Composable internal fun SettingsLink(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit){
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){
        Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            Icon(icon,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(24.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun SettingToggle(title:String,subtitle:String,value:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleMedium);Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        Switch(value,onChange)
    }
}
@Composable internal fun SettingsHub(close:()->Unit,open:(String)->Unit,connected:Boolean){
    SecretaryPanel(onDismissRequest=close,title={Text(tr("Settings","設定"))},confirmButton={TextButton(onClick=close){Text(tr("Done","完了"))}},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Icon(painterResource(R.drawable.secretary_icon_1),null,Modifier.size(54.dp),tint=androidx.compose.ui.graphics.Color.Unspecified)
                Column{Text("Secretary",style=MaterialTheme.typography.headlineSmall);Text("v0.23.0",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            Text(tr("Preferences","設定"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            SettingsLink(Icons.Outlined.Palette,tr("Appearance & language","外観・言語"),tr("Theme, colors, app icon, task layout","テーマ・配色・アイコン・表示"),{open("appearance")})
            SettingsLink(Icons.Outlined.CenterFocusStrong,tr("Planning & focus","計画・集中"),tr("Proactive suggestions, briefing and timer","先回りの提案・概要通知・タイマー"),{open("planning")})
            SettingsLink(Icons.Outlined.AutoAwesome,tr("Secretary AI","Secretary AI"),tr("Context, memory, account and models","共有データ・記憶・アカウント・モデル"),{open("ai")})
            SettingsLink(Icons.Outlined.NotificationsNone,tr("Notifications & widgets","通知・ウィジェット"),tr("Task reminders, alarms and home screen","タスク通知・アラーム・ホーム画面"),{open("notifications")})
            Text(tr("Storage","ストレージ"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            SettingsLink(Icons.Outlined.Sync,tr("Data & sync","データ・同期"),if(connected)tr("Sheets connected · backups & restore","Sheets接続済み・バックアップ")else tr("Connect Sheets, backup or restore","Sheets接続・バックアップ・復元"),{open("data")})
        }
    })
}
