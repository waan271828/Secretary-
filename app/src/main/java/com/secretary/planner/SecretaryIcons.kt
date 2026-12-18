package com.secretary.planner

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** A shared 24-unit grid, open counters and round terminals at every size.
 * Parse each drawing only when first needed and inherit the host's tint. */
internal object SecretaryIcons {
    private fun glyph(name: String, data: String, width: Float = 1.85f, mirror: Boolean = false) = lazy {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror)
            .addPath(pathData = PathParser().parsePathString(data).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
    }

    private const val RING = "M12 2.75 A9.25 9.25 0 1 1 12 21.25 A9.25 9.25 0 1 1 12 2.75 Z "
    private const val CLOCK = "M12 6.8 V12 L15.6 14.2"
    private const val FRAME = "M8 3 H16 Q21 3 21 8 V16 Q21 21 16 21 H8 Q3 21 3 16 V8 Q3 3 8 3 Z "
    private const val DATE = "M7.5 2.5 V6 M16.5 2.5 V6 M3 9 H21 M8 4 H16 Q21 4 21 9 V16 Q21 21 16 21 H8 Q3 21 3 16 V9 Q3 4 8 4 Z "
    private const val BELL = "M3 5 L6 2.5 M18 2.5 L21 5 M12 4.5 A8.5 8.5 0 1 1 12 21.5 A8.5 8.5 0 1 1 12 4.5 Z "
    private const val FOLDER = "M3 17 V7 Q3 4 6 4 H9 Q10 4 11 5 L12.5 6.5 H18 Q21 6.5 21 10 "
    private const val PERSON = "M12 6.5 A3 3 0 1 1 12 12.5 A3 3 0 1 1 12 6.5 Z M5.5 18.5 C6.5 14 17.5 14 18.5 18.5"
    private const val EYE = "M2 12 C6 3 18 3 22 12 C18 21 6 21 2 12 Z M12 9 A3 3 0 1 1 12 15 A3 3 0 1 1 12 9 Z "
    private const val BIN = "M3.5 6 H20.5 M9 6 V5 Q9 2.5 11.5 2.5 H12.5 Q15 2.5 15 5 V6 M5.5 6 L6.3 18 Q6.5 21 10 21 H14 Q17.5 21 17.7 18 L18.5 6 "

    val Home by glyph("Home", "M3.5 11 Q3.5 9 5 7.8 L10 3.8 Q12 2.2 14 3.8 L19 7.8 Q20.5 9 20.5 11 V17 Q20.5 21 16.5 21 H7.5 Q3.5 21 3.5 17 Z M9.5 16.8 H14.5")
    val DateRange by glyph("DateRange", DATE + "M7.5 13 H8 M12 13 H12.5 M16.5 13 H17 M7.5 17 H8 M12 17 H12.5")
    val CalendarToday by glyph("CalendarToday", DATE)
    val CalendarMonth by glyph("CalendarMonth", DATE + "M7 13 H17 M7 17 H12")
    val Today by glyph("Today", DATE + "M9 12.5 H10 Q11 12.5 11 13.5 V15 Q11 16 10 16 H8.5 Q7.5 16 7.5 15 V13.5 Q7.5 12.5 9 12.5 Z")
    val EventNote by glyph("EventNote", DATE + "M7 13 H15 M7 16.5 H12")
    val Timer by glyph("Timer", "M9.5 2.5 H14.5 M12 2.5 V5 M18 7 L20 5 M12 5.5 A8 8 0 1 1 12 21.5 A8 8 0 1 1 12 5.5 Z M12 13.5 L15.5 10")
    val AutoAwesome by glyph("AutoAwesome", "M10 5 C11.5 10.8 12.5 11.7 18 13 C12.5 14.4 11.5 15.3 10 21 C8.5 15.3 7.5 14.4 2 13 C7.5 11.7 8.5 10.8 10 5 Z M18.5 2 V7 M16 4.5 H21 M20 17.5 V20.5 M18.5 19 H21.5",1.7f)
    val MoreHoriz by glyph("MoreHoriz", "M5 12 H5.2 M11.9 12 H12.1 M18.8 12 H19",3.8f)
    val Alarm by glyph("Alarm", BELL + "M12 8.5 V13 L15 15")
    val AlarmAdd by glyph("AlarmAdd", BELL + "M9 13 H15 M12 10 V16")
    val Snooze by glyph("Snooze", BELL + "M9.5 10 H14.5 L9.5 16 H14.5")
    val Search by glyph("Search", "M10.5 3 A7.5 7.5 0 1 1 10.5 18 A7.5 7.5 0 1 1 10.5 3 Z M16 16 L21 21")
    val Settings by glyph("Settings", "M9 4 Q12 0 15 4 Q15.6 5.2 17 5 Q22 5 20.5 10 Q19.8 12 20.5 14 Q22 19 17 19 Q15.6 18.8 15 20 Q12 24 9 20 Q8.4 18.8 7 19 Q2 19 3.5 14 Q4.2 12 3.5 10 Q2 5 7 5 Q8.4 5.2 9 4 Z M12 8.5 A3.5 3.5 0 1 1 12 15.5 A3.5 3.5 0 1 1 12 8.5 Z")
    val Add by glyph("Add","M5 12 H19 M12 5 V19",2.1f)
    val Remove by glyph("Remove","M5 12 H19")
    val Close by glyph("Close","M5.5 5.5 L18.5 18.5 M18.5 5.5 L5.5 18.5")
    val Check by glyph("Check","M4.5 12.5 L9 17 Q9.5 17.5 10 17 L20 6.5",2f)
    val CheckCircle by glyph("CheckCircle", RING + "M7.5 12 L10.5 15 L16.5 9")
    val RadioButtonUnchecked by glyph("RadioButtonUnchecked", RING)
    val AddTask by glyph("AddTask","M12 3 A9 9 0 1 0 21 12 M8 12 L11 15 L15 11 M16 5 H22 M19 2 V8")
    val DoneAll by glyph("DoneAll","M2 12 L6 16 L15 7 M10 14 L13 17 L22 7")
    val ChevronLeft by glyph("ChevronLeft","M14.5 6.5 L9 12 L14.5 17.5",2f)
    val ChevronRight by glyph("ChevronRight","M9.5 6.5 L15 12 L9.5 17.5",2f,true)
    val ArrowBack by glyph("ArrowBack","M20 12 H4 M11 5 L4 12 L11 19",mirror=true)
    val ArrowForward by glyph("ArrowForward","M4 12 H20 M13 5 L20 12 L13 19",mirror=true)
    val ArrowDownward by glyph("ArrowDownward","M12 4 V20 M5 13 L12 20 L19 13")
    val ArrowUpward by glyph("ArrowUpward","M12 20 V4 M5 11 L12 4 L19 11")
    val KeyboardArrowUp by glyph("KeyboardArrowUp","M6 15 L12 9 L18 15")
    val KeyboardArrowDown by glyph("KeyboardArrowDown","M6 9 L12 15 L18 9")
    val ExpandMore get() = KeyboardArrowDown
    val ArrowDropDown by glyph("ArrowDropDown","M8 10 L12 14 L16 10",2.3f)
    val Menu by glyph("Menu","M3.5 9 H20.5 M3.5 15 H16")
    val DragHandle by glyph("DragHandle","M5 9.5 H19 M5 14.5 H19")
    val PlayArrow by glyph("PlayArrow","M6.5 6 Q6.5 3 9 4.5 L19 10.5 Q21.5 12 19 13.5 L9 19.5 Q6.5 21 6.5 18 Z")
    val SkipNext by glyph("SkipNext","M4.5 6.5 Q4.5 4 6.5 5.3 L14.5 10.7 Q16.5 12 14.5 13.3 L6.5 18.7 Q4.5 20 4.5 17.5 Z M19 5 V19")
    val PlayCircle by glyph("PlayCircle",RING + "M10 8 L16 12 L10 16 Z")
    val Schedule by glyph("Schedule",RING + CLOCK)
    val AccessTime get() = Schedule
    val Coffee by glyph("Coffee","M3 5 H16 V11 Q16 17 10 17 H9 Q3 17 3 11 Z M16 6 H18 Q21 6 21 9 Q21 12 18 12 H16 M3 20.5 H18")
    val Flag by glyph("Flag","M5 21 V5 Q8 2 13 4 Q17 6 20 4 V14 Q17 16 13 14 Q8 12 5 15")
    val BarChart by glyph("BarChart","M5 19 V12 M12 19 V5 M19 19 V9",3f)
    val TrendingUp by glyph("TrendingUp","M2.5 17 L9 10.5 L13 14.5 L21 6.5 M15 6.5 H21 V12.5")
    val List by glyph("List","M4 6 H4.5 M4 12 H4.5 M4 18 H4.5 M9 6 H20 M9 12 H20 M9 18 H20")
    val ListAlt by glyph("ListAlt",FRAME+"M7 8 H7.2 M11 8 H17 M7 12 H7.2 M11 12 H17 M7 16 H7.2 M11 16 H15")
    val Description by glyph("Description","M14 3 H8 Q4 3 4 7 V17 Q4 21 8 21 H16 Q20 21 20 17 V9 L14 3 V7 Q14 9 16 9 H20 M8 12 H15 M8 16 H13")
    val Folder by glyph("Folder", FOLDER + "V17 Q21 20 18 20 H6 Q3 20 3 17 Z")
    val FolderOpen by glyph("FolderOpen",FOLDER + "M3 17 L5 12 Q6 10 8 10 H20 Q23 10 22 13 L20 18 Q19 20 17 20 H6 Q3 20 3 17 Z")
    val Delete by glyph("Delete",BIN + "M10 10 V17 M14 10 V17")
    val DeleteOutline get() = Delete
    val Edit by glyph("Edit","M4 15 L15.5 3.5 Q17 2 19 4 L20 5 Q22 7 20.5 8.5 L9 20 L3 21 Z M13 6 L18 11")
    val Label by glyph("Label","M3 7 Q3 4 6 4 H13 Q15 4 16 5 L21 11 Q22 12 21 13 L16 19 Q15 20 13 20 H6 Q3 20 3 17 Z M8 12 H8.4")
    val History by glyph("History","M3 5 V10 H8 M3 10 A9 9 0 1 1 5 18 "+CLOCK)
    val Undo by glyph("Undo","M3 10 H13 Q21 10 21 18 M9 4 L3 10 L9 16",mirror=true)
    val Replay by glyph("Replay","M12 5 A8 8 0 1 1 4 13 M12 1.5 L8 5 L12 8.5 M8 5 H12")
    val Repeat by glyph("Repeat","M4 11 V9 Q4 6 7 6 H20 L16 2.5 M20 13 V15 Q20 18 17 18 H4 L8 21.5")
    val Sync by glyph("Sync","M3 10 A9 9 0 0 1 19 6 L20 8 M20 3 V8 H15 M21 14 A9 9 0 0 1 5 18 L4 16 M4 21 V16 H9")
    val CenterFocusStrong by glyph("CenterFocusStrong","M8 3 H6 Q3 3 3 6 V8 M16 3 H18 Q21 3 21 6 V8 M3 16 V18 Q3 21 6 21 H8 M21 16 V18 Q21 21 18 21 H16 M12 9 A3 3 0 1 1 12 15 A3 3 0 1 1 12 9 Z")
    val ChatBubbleOutline by glyph("ChatBubbleOutline","M3 9 Q3 3 9 3 H15 Q21 3 21 9 V13 Q21 19 15 19 H9 L4 21 Q3 21 3 20 Z M8 9 H16 M8 13 H13")
    val AccountCircle by glyph("AccountCircle",RING+PERSON)
    val PersonOutline by glyph("PersonOutline","M12 3 A4 4 0 1 1 12 11 A4 4 0 1 1 12 3 Z M4 20 Q4 14 12 14 Q20 14 20 20")
    val CloudDownload by glyph("CloudDownload","M6 17 A5 5 0 0 1 6 7 A6.5 6.5 0 0 1 18.5 8 A4.5 4.5 0 0 1 18 17 M12 11 V21 M8.5 17.5 L12 21 L15.5 17.5")
    val Link by glyph("Link","M9 12 H15 M9 7 H7 A5 5 0 1 0 7 17 H9 M15 7 H17 A5 5 0 1 1 17 17 H15")
    val HelpOutline by glyph("HelpOutline",RING+"M9 9 A3 3 0 1 1 14 11 Q12 12 12 13.7 M12 17 V17.2")
    val Warning by glyph("Warning","M10 4 Q12 1 14 4 L22 17 Q23.5 20 20 20 H4 Q0.5 20 2 17 Z M12 9 V13 M12 16.5 V16.7")
    val Lightbulb by glyph("Lightbulb","M9 17 C9 14 5.5 14 5.5 9 A6.5 6.5 0 1 1 18.5 9 C18.5 14 15 14 15 17 Z M10 21 H14")
    val Bolt by glyph("Bolt","M13 2 L4.5 13 H11 L10 22 L19.5 10 H13 Z")
    val FavoriteBorder by glyph("FavoriteBorder","M12 20 C8 17 2.5 13 2.5 8 A5 5 0 0 1 12 6 A5 5 0 0 1 21.5 8 C21.5 13 16 17 12 20 Z")
    val LocalFireDepartment by glyph("LocalFireDepartment","M10 2 C18 6 20 11 20 14 A8 7 0 0 1 4 14 Q4 10 8 7 Q8 11 10 11 Q12 8 10 2 Z M9 20 Q8 17 12 14 Q16 17 15 20")
    val NotificationsNone by glyph("NotificationsNone","M6 9 A6 6 0 0 1 18 9 C18 15 21 14 20 17 Q12 19 4 17 C3 14 6 15 6 9 Z M10 21 Q12 22.5 14 21")
    val Visibility by glyph("Visibility",EYE)
    val VisibilityOff by glyph("VisibilityOff","M3 3 L21 21 M6 7 Q4 8 2 12 Q7 21 16 17 M9 5 Q17 3 22 12 L19 15 M9 9 A3.5 3.5 0 0 0 15 15")
    val Palette by glyph("Palette","M12 3 A9 9 0 0 0 12 21 Q15 21 14 18 Q13 15 17 15 Q21 15 21 11 Q20 3 12 3 Z M7 11 H7.2 M10 7.5 H10.2 M15 8 H15.2 M8.5 15 H8.7")
    val Tune by glyph("Tune","M3 7 H6 M11 7 H21 M13 17 H3 M18 17 H21 M8.5 4.5 A2.5 2.5 0 1 1 8.5 9.5 A2.5 2.5 0 1 1 8.5 4.5 M15.5 14.5 A2.5 2.5 0 1 1 15.5 19.5 A2.5 2.5 0 1 1 15.5 14.5")
    val Widgets by glyph("Widgets","M3 6 Q3 3 6 3 H7 Q10 3 10 6 V7 Q10 10 7 10 H6 Q3 10 3 7 Z M14 6.5 A3.5 3.5 0 1 1 21 6.5 A3.5 3.5 0 1 1 14 6.5 M3 17.5 A3.5 3.5 0 1 1 10 17.5 A3.5 3.5 0 1 1 3 17.5 M14 17 Q14 14 17 14 H18 Q21 14 21 17 V18 Q21 21 18 21 H17 Q14 21 14 18 Z")
    val WbSunny by glyph("WbSunny","M12 7 A5 5 0 1 1 12 17 A5 5 0 1 1 12 7 M12 2 V3.5 M12 20.5 V22 M2 12 H3.5 M20.5 12 H22 M5 5 L6 6 M18 18 L19 19 M5 19 L6 18 M18 6 L19 5")
    val ScreenRotation by glyph("ScreenRotation","M3 14 Q3 20 10 21 M21 10 Q21 4 14 3 M4 8 L8 4 Q9 3 10 4 L20 14 Q21 15 20 16 L16 20 Q15 21 14 20 L4 10 Q3 9 4 8 Z")
}
