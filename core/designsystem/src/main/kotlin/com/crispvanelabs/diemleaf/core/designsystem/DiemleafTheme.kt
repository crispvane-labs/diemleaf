package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * macOS-inspired Light & Dark colour schemes calibrated for crisp contrast (WCAG 2.2 AA).
 */
private val MacOsLightColorScheme = lightColorScheme(
    primary = Color(0xFF0066D6),              // macOS System Blue (AA contrast with white)
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E9FF),
    onPrimaryContainer = Color(0xFF001D3D),
    secondary = Color(0xFF5E5CE6),            // macOS System Indigo
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5E5EA),   // macOS Light Pill Selection
    onSecondaryContainer = Color(0xFF1D1D1F),
    background = Color(0xFFF5F5F7),           // macOS Window Background
    onBackground = Color(0xFF1D1D1F),
    surface = Color(0xFFF5F5F7),
    onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFEBEBF0),
    onSurfaceVariant = Color(0xFF6E6E73),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),  // Elevated macOS Light Card
    surfaceContainer = Color(0xFFECECEF),     // macOS Light Chrome / Toolbar
    surfaceContainerHigh = Color(0xFFE5E5EA),
    outline = Color(0xFFC7C7CC),
    outlineVariant = Color(0xFFD2D2D7),
    error = Color(0xFFD70015),                // macOS Accessible Red
    onError = Color(0xFFFFFFFF),
)

private val MacOsDarkColorScheme = darkColorScheme(
    primary = Color(0xFF0A84FF),              // macOS Dark System Blue
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF003A75),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = Color(0xFF5E5CE6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF3A3A3C),   // macOS Dark Pill Selection
    onSecondaryContainer = Color(0xFFF5F5F7),
    background = Color(0xFF1C1C1E),           // macOS Dark Window Charcoal
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989D),
    surfaceContainerLowest = Color(0xFF141416),
    surfaceContainerLow = Color(0xFF2C2C2E),  // Elevated macOS Dark Card
    surfaceContainer = Color(0xFF242426),     // macOS Dark Chrome / Toolbar
    surfaceContainerHigh = Color(0xFF3A3A3C),
    outline = Color(0xFF48484A),
    outlineVariant = Color(0xFF38383A),
    error = Color(0xFFFF453A),                // macOS Dark System Red
    onError = Color(0xFF1C1C1E),
)

@Composable
fun DiemleafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MacOsDarkColorScheme else MacOsLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
