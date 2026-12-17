package com.secretary.planner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** An in-activity destination, not a full-screen Dialog. The scrolling body receives the
 * actual remaining height of the activity viewport after system bars and the header. */
@Composable internal fun PlannerScreen(
    onBack:()->Unit,
    title:@Composable ()->Unit,
    action:@Composable ()->Unit,
    content:@Composable ()->Unit
){
    BackHandler(onBack=onBack)
    Surface(Modifier.fillMaxSize().colorWash().secretaryArrival(),color=androidx.compose.ui.graphics.Color.Transparent){
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()){
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                MotionIconButton(onClick=onBack){Icon(Icons.Outlined.ArrowBack,tr("Back","戻る"))}
                Box(Modifier.weight(1f)){ProvideTextStyle(MaterialTheme.typography.titleLarge){title()}}
                action()
            }
            HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.45f))
            Box(Modifier.weight(1f).fillMaxWidth()){content()}
        }
    }
}
