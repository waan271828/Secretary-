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

internal data class SecretaryPalette(
    val id: String, val light: Color, val dark: Color, val companionLight: Color, val companionDark: Color
)
internal val secretaryPalettes = listOf(
    SecretaryPalette("blue", Color(0xFF1556CF), Color(0xFFA5C8FF), Color(0xFF793EC0), Color(0xFFD1B5FF)),
    SecretaryPalette("violet", Color(0xFF6834BD), Color(0xFFD0BCFF), Color(0xFFAC3468), Color(0xFFFFAEDA)),
    SecretaryPalette("teal", Color(0xFF006B61), Color(0xFF75E2CB), Color(0xFF205BAA), Color(0xFF94CCFF)),
    SecretaryPalette("rose", Color(0xFFAF3159), Color(0xFFFFB1C5), Color(0xFF984810), Color(0xFFFFC191)),
    SecretaryPalette("graphite", Color(0xFF414B5C), Color(0xFFCCD5E8), Color(0xFF585378), Color(0xFFC9C5EE))
)
internal fun paletteName(id: String) = when(id) {
    "blue" -> "Ocean"
    "rose" -> "Sunset"
    "violet" -> "Aurora"
    "teal" -> "Lagoon"
    else -> "Silver"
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
    val paper = if (dark) Color(0xFF111216) else Color(0xFFFAFAFD)
    val ink = if (dark) Color(0xFFF2F1F6) else Color(0xFF191B23)
    val soft = if (dark) Color(0xFFC4C6D0) else Color(0xFF515461)
    fun tint(color: Color, strength: Float) = lerp(paper, color, strength)
    val back = tint(base.primary, if (dark) .018f else .024f)
    val low = if (dark) tint(ink, .055f) else Color.White
    val high = tint(ink, if (dark) .10f else .065f)
    val accent = tint(base.primary, if (dark) .23f else .135f)
    return base.copy(
        background = back, onBackground = ink, surface = back, onSurface = ink,
        surfaceDim = tint(ink, if (dark) .01f else .105f), surfaceBright = if (dark) high else Color.White,
        surfaceContainerLowest = if (dark) paper else Color.White,
        surfaceContainerLow = low, surfaceContainer = if (dark) tint(ink,.075f) else tint(base.primary,.055f),
        surfaceContainerHigh = high, surfaceContainerHighest = tint(ink, if (dark) .135f else .09f),
        surfaceVariant = high, onSurfaceVariant = soft,
        primaryContainer = accent, onPrimaryContainer = ink,
        secondaryContainer = tint(base.primary, if (dark) .18f else .105f), onSecondaryContainer = ink,
        tertiaryContainer = tint(base.tertiary, if (dark) .22f else .11f), onTertiaryContainer = ink,
        outline = tint(ink,.56f), outlineVariant = tint(ink, if (dark) .22f else .15f),
        inverseSurface = ink, inverseOnSurface = paper
    )
}

@Composable
internal fun Modifier.tonalSurface(
    shape: Shape = RoundedCornerShape(24.dp), highlighted: Boolean = false,
    base: Color = MaterialTheme.colorScheme.surfaceContainerLow
): Modifier {
    val colors = MaterialTheme.colorScheme
    return clip(shape).background(if (highlighted) colors.primaryContainer else base)
}

/** Cached radial brushes paint a quiet backdrop and a stronger wash on the featured item. */
@Composable
internal fun Modifier.colorWash(featured: Boolean = false): Modifier {
    val c = MaterialTheme.colorScheme
    val dark = c.background.luminance() < .35f
    val base = if (featured) c.surfaceContainerLow else c.background
    return drawWithCache {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val radius = if (featured) w else minOf(w, h, 520.dp.toPx())
        val intensity = if (featured) (if (dark) .26f else .21f) else if (dark) .092f else .085f
        fun wash(color: Color, x: Float, y: Float, r: Float) = Brush.radialGradient(
            listOf(color.copy(alpha = intensity), color.copy(alpha = 0f)), Offset(w * x, y), radius * r
        )
        val first = wash(c.primary, if (featured) .89f else .14f, if (featured) 0f else -radius * .1f, .88f)
        val second = wash(c.tertiary, if (featured) 1.02f else .93f, if (featured) h else 0f, .64f)
        onDrawBehind {
            drawRect(base)
            drawRect(first)
            drawRect(second)
        }
    }
}
