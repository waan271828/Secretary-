package com.secretary.planner

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/** Render common chat Markdown without HTML execution or network requests. */
internal fun formatAiMarkdown(raw:String):AnnotatedString=buildAnnotatedString{
    val inline=Regex("""(\*\*[^*\n]+\*\*|__[^_\n]+__|`[^`\n]+`|\*[^*\n]+\*|_[^_\n]+_)""")
    val heading=Regex("""^(#{1,6})\s+(.+)$""")
    var fenced=false
    fun AnnotatedString.Builder.appendInline(line:String){
        var pos=0
        for(match in inline.findAll(line)){
            append(line.substring(pos,match.range.first))
            val token=match.value
            when{
                token.startsWith("**")||token.startsWith("__")->withStyle(SpanStyle(fontWeight=FontWeight.Bold)){append(token.substring(2,token.length-2))}
                token.startsWith("`")->withStyle(SpanStyle(fontFamily=FontFamily.Monospace)){append(token.substring(1,token.length-1))}
                else->withStyle(SpanStyle(fontStyle=FontStyle.Italic)){append(token.substring(1,token.length-1))}
            }
            pos=match.range.last+1
        }
        append(line.substring(pos))
    }
    raw.lines().forEachIndexed{i,line->
        if(line.trimStart().startsWith("```")){fenced=!fenced;return@forEachIndexed}
        if(i>0&&length>0)append("\n")
        if(fenced){withStyle(SpanStyle(fontFamily=FontFamily.Monospace)){append(line)}}
        else{
            val h=heading.matchEntire(line)
            if(h!=null)withStyle(SpanStyle(fontWeight=FontWeight.Bold,fontSize=if(h.groupValues[1].length<=2)20.sp else 17.sp)){appendInline(h.groupValues[2])}
            else appendInline(line.replace(Regex("""^(\s*)[-*+]\s+"""),"$1• "))
        }
    }
}

@Composable internal fun AiMarkdown(raw:String){
    val formatted=remember(raw){formatAiMarkdown(raw)}
    Text(formatted,style=MaterialTheme.typography.bodyLarge)
}
