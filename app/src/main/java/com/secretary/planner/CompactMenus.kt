package com.secretary.planner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable internal fun MenuGroup(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().tonalSurface(RoundedCornerShape(22.dp)).padding(vertical=4.dp),content=content)
}
@Composable internal fun MenuDivider(){
    HorizontalDivider(Modifier.padding(start=58.dp,end=14.dp),color=MaterialTheme.colorScheme.onSurface.copy(alpha=.08f))
}
@Composable internal fun CompactMenuRow(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit,enabled:Boolean=true){
    val interaction=remember{MutableInteractionSource()}
    Surface(onClick=onClick,enabled=enabled,interactionSource=interaction,modifier=Modifier.fillMaxWidth().secretaryPress(interaction),color=Color.Transparent){
        Row(Modifier.padding(horizontal=13.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha=.10f),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Icon(icon,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.primary.copy(alpha=if(enabled)1f else .4f))}
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                Text(title,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurface.copy(alpha=if(enabled)1f else .45f))
                if(subtitle.isNotBlank())Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun WorkspaceTile(icon:ImageVector,title:String,subtitle:String,onClick:()->Unit,modifier:Modifier=Modifier,alternate:Boolean=false){
    val interaction=remember{MutableInteractionSource()}
    Surface(onClick=onClick,interactionSource=interaction,modifier=modifier.secretaryPress(interaction),color=if(alternate)MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(26.dp)){
        Column(Modifier.padding(14.dp).heightIn(min=92.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Icon(icon,null,Modifier.size(27.dp),tint=if(alternate)MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(3.dp))
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
        }
    }
}
