package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.EmojiSupportMatch
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Pure Black & White Light/Dark colour schemes with crisp contrasting outlines for readability.
 * Only three semantic accents exist across the entire app:
 * - Blue (#007AFF / #0A84FF): Quick Add button
 * - Red (#D70015 / #FF453A): Trash / Delete / Confirm Deletion / Error
 * - Yellow (#FFC107): Pinned star symbol
 */
private val MacOsLightColorScheme = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF000000),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF000000),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF000000),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFF000000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF000000),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF000000),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF000000),
    error = Color(0xFFD70015),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFFFFF),
    onErrorContainer = Color(0xFFD70015),
)

private val MacOsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFFFFFFFF),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFFFFFFFF),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFFFFFFFF),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFFFFFFFF),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF000000),
    onSurfaceVariant = Color(0xFFFFFFFF),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF000000),
    surfaceContainerHighest = Color(0xFF000000),
    outline = Color(0xFFFFFFFF),
    outlineVariant = Color(0xFFFFFFFF),
    error = Color(0xFFFF453A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF000000),
    onErrorContainer = Color(0xFFFF453A),
)

object DiemleafButtonStyles {
    val MacOsBlueLight = Color(0xFF007AFF)
    val MacOsBlueDark = Color(0xFF0A84FF)
    val MacOsBlack = Color(0xFF000000)

    @Composable
    fun isLightTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

    /**
     * Crisp 1dp outline border: pure Black (#000000) in Light Mode, pure White (#FFFFFF) in Dark Mode.
     * Shared across Save, Delete, Send to Quick Add, Time Travel, Cancel, Back, and Tags.
     */
    @Composable
    fun crispOutlineBorder(width: Dp = 1.dp): BorderStroke {
        val strokeColor = if (isLightTheme()) Color.Black else Color.White
        return BorderStroke(width, strokeColor)
    }

    /**
     * Outlined / primary action button style (Save, Send to Quick Add, Time Travel, Cancel, Back):
     * - Light Mode: White (#FFFFFF) background + Black (#000000) text (paired with Black outline)
     * - Dark Mode: Dark surface background + White (#FFFFFF) text (paired with White outline)
     */
    @Composable
    fun outlinedActionColors(): ButtonColors {
        val light = isLightTheme()
        return ButtonDefaults.outlinedButtonColors(
            containerColor = if (light) Color.White else Color.Black,
            contentColor = if (light) Color.Black else Color.White,
            disabledContainerColor = if (light) Color.White else Color.Black,
            disabledContentColor = (if (light) Color.Black else Color.White).copy(alpha = 0.4f),
        )
    }

    @Composable
    fun outlinedDeleteColors(): ButtonColors {
        val light = isLightTheme()
        return ButtonDefaults.outlinedButtonColors(
            containerColor = if (light) Color.White else Color.Black,
            contentColor = MaterialTheme.colorScheme.error,
        )
    }

    /**
     * Selectable FilterChip & InputChip colours across the app:
     * - Light Mode: Unselected = White bg + Black text; Selected = Black bg + White text
     * - Dark Mode: Unselected = Dark bg + White text; Selected = White bg + Black text
     */
    @Composable
    fun tagFilterChipColors(): SelectableChipColors {
        val light = isLightTheme()
        val unselectedBg = if (light) Color.White else MacOsBlack
        val unselectedFg = if (light) Color.Black else Color.White
        val selectedBg = if (light) Color.Black else Color.White
        val selectedFg = if (light) Color.White else Color.Black
        return FilterChipDefaults.filterChipColors(
            containerColor = unselectedBg,
            labelColor = unselectedFg,
            iconColor = unselectedFg,
            selectedContainerColor = selectedBg,
            selectedLabelColor = selectedFg,
            selectedLeadingIconColor = selectedFg,
        )
    }

    @Composable
    fun tagInputChipColors(): SelectableChipColors {
        val light = isLightTheme()
        val unselectedBg = if (light) Color.White else MacOsBlack
        val unselectedFg = if (light) Color.Black else Color.White
        val selectedBg = if (light) Color.Black else Color.White
        val selectedFg = if (light) Color.White else Color.Black
        return InputChipDefaults.inputChipColors(
            containerColor = unselectedBg,
            labelColor = unselectedFg,
            leadingIconColor = unselectedFg,
            trailingIconColor = unselectedFg,
            selectedContainerColor = selectedBg,
            selectedLabelColor = selectedFg,
            selectedLeadingIconColor = selectedFg,
            selectedTrailingIconColor = selectedFg,
        )
    }

    /**
     * Inverted selectable button colors across Light and Dark modes:
     * - Light Mode + selected: Black (#000000) background, White (#FFFFFF) text/icon
     * - Light Mode + unselected: White (#FFFFFF) background, Black (#000000) text/icon
     * - Dark Mode + selected: White (#FFFFFF) background, Black (#000000) text/icon
     * - Dark Mode + unselected: Transparent/dark surface background, White (#FFFFFF) text/icon
     */
    @Composable
    fun selectableOutlinedButtonColors(selected: Boolean): ButtonColors {
        val light = isLightTheme()
        return when {
            light && selected -> ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Black,
                contentColor = Color.White,
            )
            light && !selected -> ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
            )
            !light && selected -> ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
            )
            else -> ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Black,
                contentColor = Color.White,
            )
        }
    }

    /**
     * Inverted selectable button border across Light and Dark modes:
     * - Light Mode + selected: White (#FFFFFF) outline (on Black background)
     * - Light Mode + unselected: Black (#000000) outline (on White background)
     * - Dark Mode + selected: Black (#000000) outline (on White background)
     * - Dark Mode + unselected: White (#FFFFFF) outline (on Dark background)
     */
    @Composable
    fun selectableOutlineBorder(selected: Boolean): BorderStroke {
        val light = isLightTheme()
        val strokeColor = when {
            light && selected -> Color.White
            light && !selected -> Color.Black
            !light && selected -> Color.Black
            else -> Color.White
        }
        return BorderStroke(width = if (selected) 1.5.dp else 1.dp, color = strokeColor)
    }

    @Composable
    fun primaryFilledColors(): ButtonColors = outlinedActionColors()
}

private fun TextStyle.asPlainTextNoEmoji(): TextStyle = copy(
    platformStyle = PlatformTextStyle(
        emojiSupportMatch = EmojiSupportMatch.None,
    ),
)

private val DiemleafPlainTypography: Typography = Typography().let { base ->
    Typography(
        displayLarge = base.displayLarge.asPlainTextNoEmoji(),
        displayMedium = base.displayMedium.asPlainTextNoEmoji(),
        displaySmall = base.displaySmall.asPlainTextNoEmoji(),
        headlineLarge = base.headlineLarge.asPlainTextNoEmoji(),
        headlineMedium = base.headlineMedium.asPlainTextNoEmoji(),
        headlineSmall = base.headlineSmall.asPlainTextNoEmoji(),
        titleLarge = base.titleLarge.asPlainTextNoEmoji(),
        titleMedium = base.titleMedium.asPlainTextNoEmoji(),
        titleSmall = base.titleSmall.asPlainTextNoEmoji(),
        bodyLarge = base.bodyLarge.asPlainTextNoEmoji(),
        bodyMedium = base.bodyMedium.asPlainTextNoEmoji(),
        bodySmall = base.bodySmall.asPlainTextNoEmoji(),
        labelLarge = base.labelLarge.asPlainTextNoEmoji(),
        labelMedium = base.labelMedium.asPlainTextNoEmoji(),
        labelSmall = base.labelSmall.asPlainTextNoEmoji(),
    )
}

@Composable
fun DiemleafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MacOsDarkColorScheme else MacOsLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DiemleafPlainTypography,
        content = content,
    )
}
