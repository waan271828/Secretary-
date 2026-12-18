package com.secretary.planner

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
internal fun actionColors():ButtonColors {
    val p=MaterialTheme.colorScheme.spectrum() ?: return ButtonDefaults.buttonColors()
    return ButtonDefaults.buttonColors(containerColor=p.fill,contentColor=p.onFill)
}

// Keep native ripple, minimum touch targets, disabled states, keyboard input and semantics.
@Composable
internal fun MotionButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = actionColors(), contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Button(onClick, modifier.secretaryPress(source), enabled, colors = colors, contentPadding = contentPadding,
        interactionSource = source, content = content)
}

@Composable
internal fun MotionTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(), contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    TextButton(onClick, modifier.secretaryPress(source), enabled, colors = colors, contentPadding = contentPadding,
        interactionSource = source, content = content)
}

@Composable
internal fun MotionOutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(onClick, modifier.secretaryPress(source), enabled, border = null,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface), interactionSource = source, content = content)
}

@Composable
internal fun MotionIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(), content: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick, modifier.secretaryPress(source), enabled, colors = colors, interactionSource = source, content = content)
}

@Composable
internal fun MotionFilledIconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(), content: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    FilledIconButton(onClick, modifier.secretaryPress(source), enabled, colors = colors, interactionSource = source, content = content)
}

@Composable
internal fun MotionFilterChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, cue: Cue = Cue.Select, leadingIcon: (@Composable () -> Unit)? = null
) {
    val source = remember { MutableInteractionSource() }
    val feedback = rememberFeedback()
    val colors = MaterialTheme.colorScheme
    val p=colors.spectrum()
    FilterChip(selected, { onClick(); feedback.play(cue) }, label, modifier.secretaryPress(source),
        enabled = enabled, shape = CircleShape, border = null,
        colors = FilterChipDefaults.filterChipColors(containerColor = colors.surfaceContainerHigh,
            selectedContainerColor = p?.fill ?: colors.primary, selectedLabelColor = p?.onFill ?: colors.onPrimary,
            selectedLeadingIconColor = p?.onFill ?: colors.onPrimary),
        leadingIcon = leadingIcon, interactionSource = source)
}
