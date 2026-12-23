package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Shared dynamic tap/selected button used across all parts of Diemleaf:
 * - Dark mode when tapped or selected: `✓ ` prefix + White (#FFFFFF) background + Black (#000000) text/outline
 * - Light mode when tapped or selected: `✓ ` prefix + Black (#000000) background + White (#FFFFFF) text/outline
 * - Dynamically adjusts whenever the user toggles Light or Dark mode.
 */
@Composable
fun DiemleafTapOutlinedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    textStyle: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed
    val colors = if (isDestructive && !isActive) {
        DiemleafButtonStyles.outlinedDeleteColors()
    } else {
        DiemleafButtonStyles.selectableOutlinedButtonColors(isActive)
    }
    val border = DiemleafButtonStyles.selectableOutlineBorder(isActive)
    val displayLabel = if (isActive && !label.startsWith("✓")) "✓ $label" else label

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = colors,
        border = border,
        shape = shape,
        contentPadding = contentPadding,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = displayLabel,
            style = textStyle,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = if (trailingIcon != null) Modifier.weight(1f) else Modifier,
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(6.dp))
            trailingIcon()
        }
    }
}

/**
 * Custom-content variant of [DiemleafTapOutlinedButton] for buttons containing icons, counts,
 * or multi-part rows. Switches immediately on press/selection:
 * - Light mode tapped/selected: Black (#000000) background + White (#FFFFFF) text/icon
 * - Dark mode tapped/selected: White (#FFFFFF) background + Black (#000000) text/icon
 */
@Composable
fun DiemleafTapOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    showActiveTick: Boolean = true,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.(isActive: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed
    val colors = if (isDestructive && !isActive) {
        DiemleafButtonStyles.outlinedDeleteColors()
    } else {
        DiemleafButtonStyles.selectableOutlinedButtonColors(isActive)
    }
    val border = DiemleafButtonStyles.selectableOutlineBorder(isActive)

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = colors,
        border = border,
        shape = shape,
        contentPadding = contentPadding,
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        if (isActive && showActiveTick) {
            Text(
                text = "✓ ",
                fontWeight = FontWeight.Bold,
            )
        }
        content(isActive)
    }
}

/**
 * Tap-inverted IconButton across all screens:
 * - Light mode when tapped: Black (#000000) container + White (#FFFFFF) icon
 * - Dark mode when tapped: White (#FFFFFF) container + Black (#000000) icon
 */
@Composable
fun DiemleafTapIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable (isPressed: Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val light = DiemleafButtonStyles.isLightTheme()
    val containerColor = when {
        isPressed && light -> Color.Black
        isPressed && !light -> Color.White
        else -> Color.Transparent
    }
    val contentColor = when {
        isPressed && light -> Color.White
        isPressed && !light -> Color.Black
        else -> MaterialTheme.colorScheme.onSurface
    }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = modifier,
    ) {
        content(isPressed)
    }
}

/**
 * Tap-inverted FilterChip:
 * - Light mode when tapped or selected: Black (#000000) background + White (#FFFFFF) text/icon
 * - Dark mode when tapped or selected: White (#FFFFFF) background + Black (#000000) text/icon
 */
@Composable
fun DiemleafTapFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable (isActive: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed
    val light = DiemleafButtonStyles.isLightTheme()
    val activeBg = if (light) Color.Black else Color.White
    val activeFg = if (light) Color.White else Color.Black
    val idleBg = if (light) Color.White else Color.Black
    val idleFg = if (light) Color.Black else Color.White
    val bg = if (isActive) activeBg else idleBg
    val fg = if (isActive) activeFg else idleFg

    FilterChip(
        selected = isActive,
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = bg,
            labelColor = fg,
            iconColor = fg,
            selectedContainerColor = bg,
            selectedLabelColor = fg,
            selectedLeadingIconColor = fg,
            selectedTrailingIconColor = fg,
        ),
        border = DiemleafButtonStyles.selectableOutlineBorder(isActive),
        label = { label(isActive) },
        leadingIcon = leadingIcon,
        modifier = modifier,
    )
}

/**
 * Tap-inverted AssistChip:
 * - Light mode when tapped: Black (#000000) background + White (#FFFFFF) text/icon
 * - Dark mode when tapped: White (#FFFFFF) background + Black (#000000) text/icon
 */
@Composable
fun DiemleafTapAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val light = DiemleafButtonStyles.isLightTheme()
    val bg = when {
        isPressed && light -> Color.Black
        isPressed && !light -> Color.White
        light -> Color.White
        else -> Color.Black
    }
    val fg = when {
        isPressed && light -> Color.White
        isPressed && !light -> Color.Black
        light -> Color.Black
        else -> Color.White
    }

    AssistChip(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = bg,
            labelColor = fg,
            leadingIconContentColor = fg,
            trailingIconContentColor = fg,
        ),
        border = DiemleafButtonStyles.selectableOutlineBorder(isPressed),
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPressed) {
                    Text(
                        text = "✓ ",
                        fontWeight = FontWeight.Bold,
                    )
                }
                label()
            }
        },
        leadingIcon = leadingIcon,
        modifier = modifier,
    )
}

/**
 * Tap-inverted InputChip:
 * - Light mode when tapped or selected: Black (#000000) background + White (#FFFFFF) text/icon
 * - Dark mode when tapped or selected: White (#FFFFFF) background + Black (#000000) text/icon
 */
@Composable
fun DiemleafTapInputChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed
    val light = DiemleafButtonStyles.isLightTheme()
    val bg = when {
        isActive && light -> Color.Black
        isActive && !light -> Color.White
        light -> Color.White
        else -> Color.Black
    }
    val fg = when {
        isActive && light -> Color.White
        isActive && !light -> Color.Black
        light -> Color.Black
        else -> Color.White
    }

    InputChip(
        selected = isActive,
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        colors = InputChipDefaults.inputChipColors(
            containerColor = bg,
            labelColor = fg,
            leadingIconColor = fg,
            trailingIconColor = fg,
            selectedContainerColor = bg,
            selectedLabelColor = fg,
            selectedLeadingIconColor = fg,
            selectedTrailingIconColor = fg,
        ),
        border = DiemleafButtonStyles.selectableOutlineBorder(isActive),
        label = label,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        modifier = modifier,
    )
}
