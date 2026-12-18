package com.secretary.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

// Light and dark ink must work for small text. The much brighter spectrum is
// for lighting, previews and filled controls with their own contrasting label.
internal data class SecretaryPalette(
    val id:String, val light:Color, val dark:Color, val companionLight:Color, val companionDark:Color,
    val fill:Color, val glow:Color, val highlight:Color
) {
    val onFill = if (fill.luminance() > .179f) Color.Black else Color.White
}

private fun palette(id:String, light:Long, dark:Long, secondary:Long, secondaryDark:Long,
                    fill:Long, glow:Long, highlight:Long) =
    SecretaryPalette(id, Color(light), Color(dark), Color(secondary), Color(secondaryDark),
        Color(fill), Color(glow), Color(highlight))

// Keep the original keys so existing settings, backups and widgets stay in sync.
internal val secretaryPalettes = listOf(
    palette("blue",     0xFF1556CF,0xFFA5C8FF,0xFF793EC0,0xFFD1B5FF, 0xFF005BEE,0xFF673BFF,0xFF00C6FF),
    palette("violet",   0xFF7040D9,0xFFC7A2FF,0xFFAE1681,0xFFFF85DF, 0xFF9054FF,0xFFE044FF,0xFF49E6FF),
    palette("teal",     0xFF00746E,0xFF00F3D0,0xFF0066A0,0xFF26CFFF, 0xFF00E5C4,0xFF00ACEF,0xFF21FFE0),
    palette("rose",     0xFFBB4700,0xFFFF9126,0xFFCE3000,0xFFFFBA21, 0xFFFF7200,0xFFFF4100,0xFFFFB000),
    palette("sunrise",  0xFFC90063,0xFFFF64AD,0xFF9A5C00,0xFFFFD900, 0xFFFF3B95,0xFFFFD400,0xFFFF8D18),
    palette("graphite", 0xFF525962,0xFFE1E7EF,0xFF60656E,0xFFB3C0CA, 0xFFC2CBD4,0xFF748291,0xFFF9FCFF),
    palette("forest",   0xFF317509,0xFF98F646,0xFF006D42,0xFF29EE89, 0xFF8DEA22,0xFF00BC58,0xFFC9FF21),
    palette("lava",     0xFFCE1326,0xFFFF594E,0xFFAD4100,0xFFFF962E, 0xFFE50927,0xFFFF6100,0xFFFFBC26),
    palette("star",     0xFF3938CE,0xFF9899FF,0xFF8F5D00,0xFFFFDF51, 0xFF4537F5,0xFF8134FF,0xFFFFD745)
)
internal fun paletteName(id:String) = when(id) {
    "violet" -> tr("Aurora","オーロラ")
    "teal" -> tr("Turquoise","ターコイズ")
    "rose" -> tr("Sunset","夕焼け")
    "sunrise" -> tr("Sunrise","朝焼け")
    "graphite" -> tr("Silver","シルバー")
    "forest" -> tr("Forest","森林")
    "lava" -> tr("Lava","溶岩")
    "star" -> tr("Star","星空")
    else -> tr("Ocean","海")
}

// Read the scheme in this window (including previews and alarms). Wallpaper
// schemes keep the system's own colors and contrast settings.
internal fun ColorScheme.spectrum():SecretaryPalette? = secretaryPalettes.firstOrNull {
    (primary==it.light && tertiary==it.companionLight) || (primary==it.dark && tertiary==it.companionDark)
}

internal fun secretaryScheme(dark: Boolean, id: String): ColorScheme {
    val p = secretaryPalettes.firstOrNull { it.id == id } ?: secretaryPalettes.first()
    val accent = if (dark) p.dark else p.light
    val companion = if (dark) p.companionDark else p.companionLight
    val ink = if (dark) Color(0xFF10131B) else Color.White
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return expressiveScheme(base.copy(
        primary = accent, secondary = accent, tertiary = companion,
        onPrimary = ink, onSecondary = ink, onTertiary = ink,
        inversePrimary = if (dark) p.light else p.dark, surfaceTint = accent
    ), dark)
}

// Give wallpaper colors and manual palettes the same surface hierarchy. Keep system
// foregrounds on solid accents, including high-contrast Android palettes.
internal fun expressiveScheme(base: ColorScheme, dark: Boolean): ColorScheme {
    val paper = if (dark) Color(0xFF000000) else Color(0xFFFAFAFA)
    val ink = if (dark) Color(0xFFF2F1F6) else Color(0xFF191B23)
    val soft = if (dark) Color(0xFFC4C6D0) else Color(0xFF515461)
    fun tint(color: Color, strength: Float) = lerp(paper, color, strength)
    val back = paper
    val low = if (dark) Color(0xFF1B1B1E) else Color.White
    val high = if (dark) Color(0xFF27272B) else tint(ink,.055f)
    val accent = if (dark) lerp(low,base.primary,.18f) else tint(base.primary,.135f)
    return base.copy(
        background = back, onBackground = ink, surface = back, onSurface = ink,
        surfaceDim = tint(ink, if (dark) .01f else .105f), surfaceBright = if (dark) high else Color.White,
        surfaceContainerLowest = if (dark) paper else Color.White,
        surfaceContainerLow = low, surfaceContainer = if (dark) Color(0xFF212125) else tint(base.primary,.055f),
        surfaceContainerHigh = high, surfaceContainerHighest = if (dark) Color(0xFF343438) else tint(ink,.09f),
        surfaceVariant = high, onSurfaceVariant = soft,
        primaryContainer = accent, onPrimaryContainer = ink,
        secondaryContainer = if (dark) lerp(low,base.primary,.14f) else tint(base.primary,.105f), onSecondaryContainer = ink,
        tertiaryContainer = if (dark) lerp(low,base.tertiary,.18f) else tint(base.tertiary,.11f), onTertiaryContainer = ink,
        outline = if(dark)Color(0xFF92939A) else tint(ink,.56f), outlineVariant = if(dark)Color(0xFF414247) else tint(ink,.15f),
        inverseSurface = ink, inverseOnSurface = paper
    )
}

@Composable
internal fun Modifier.tonalSurface(
    shape: Shape = RoundedCornerShape(24.dp), highlighted: Boolean = false,
    base: Color = MaterialTheme.colorScheme.surfaceContainerLow
): Modifier {
    val colors = MaterialTheme.colorScheme
    return clip(shape).background(if (highlighted) colors.primaryContainer else base.copy(alpha=base.alpha*.89f))
}
