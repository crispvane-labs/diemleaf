package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
    val displayLabel = if (isActive) "✓ $label" else label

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
