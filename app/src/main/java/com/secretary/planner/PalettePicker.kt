package com.secretary.planner

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal fun silverBand() = listOf(Color(0xff596574),Color(0xffbfcad5),Color.White,
    Color(0xffa0aab6),Color(0xff667383),Color(0xffd9e2e9),Color.White,Color(0xff83909f))

private fun SecretaryPalette.sample() = when(id) {
    "graphite" -> silverBand()
    "sunrise" -> listOf(fill,fill,highlight,glow,glow)
    "star" -> listOf(Color(0xff121249),fill,glow)
    "lava" -> listOf(Color(0xff870025),fill,glow,highlight)
    else -> listOf(glow,fill,highlight)
}

@Composable
internal fun PalettePicker(selected:String?, choose:(String)->Unit) {
    val c=MaterialTheme.colorScheme
    val feedback=rememberFeedback()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth=88.dp*LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns=((maxWidth+8.dp)/(cellWidth+8.dp)).toInt().coerceIn(1,3)
        Column(Modifier.selectableGroup(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            secretaryPalettes.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        val active=p.id==selected
                        val source=remember { MutableInteractionSource() }
                        val edge by animateColorAsState(if(active)c.primary else Color.Transparent,tone(),label="Selected palette")
                        val shape=RoundedCornerShape(19.dp)
                        val brush=remember(p) { Brush.linearGradient(p.sample()) }
                        Column(Modifier.weight(1f).secretaryPress(source).clip(shape)
                            .background(c.surfaceContainerLow).border(2.dp,edge,shape)
                            .selectable(active,interactionSource=source,indication=null,role=Role.RadioButton){
                                if(!active) { choose(p.id); feedback.play(Cue.Select) }
                            }.padding(5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(33.dp).clip(RoundedCornerShape(14.dp))
                                .background(brush),contentAlignment=Alignment.Center) {
                                if(p.id=="star") Canvas(Modifier.fillMaxSize()){
                                    drawStar(Offset(size.width*.21f,size.height*.44f),5.dp.toPx(),p.highlight)
                                    drawStar(Offset(size.width*.75f,size.height*.63f),3.dp.toPx(),Color.White)
                                }
                                if(active) Icon(SecretaryIcons.Check,tr("Selected","選択済み"),
                                    Modifier.size(23.dp).background(Color(0xe0101218),CircleShape).padding(3.dp),tint=Color.White)
                            }
                            Text(paletteName(p.id),Modifier.padding(top=4.dp,bottom=1.dp),
                                style=MaterialTheme.typography.labelLarge,textAlign=TextAlign.Center,
                                color=if(active)c.primary else c.onSurface)
                        }
                    }
                    repeat(columns-row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStar(at:Offset,r:Float,color:Color){
    val h=Offset(r*.8f,0f)
    val v=Offset(0f,r)
    drawLine(color,at-h,at+h,r*.26f,StrokeCap.Round)
    drawLine(color,at-v,at+v,r*.26f,StrokeCap.Round)
    drawCircle(color,r*.34f,at)
}
