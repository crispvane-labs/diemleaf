package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * macOS-inspired Light & Dark colour schemes with pure Black (#000000) typography in Light Mode
 * and pure White (#FFFFFF) typography in Dark Mode (zero blue text font colour anywhere).
 */
private val MacOsLightColorScheme = lightColorScheme(
    primary = Color(0xFF000000),              // Pure Black for OutlinedButton/TextButton/Focused labels
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCDCE2),     // Elevated macOS Light button/pill container
    onPrimaryContainer = Color(0xFF000000),   // Pure Black text on primaryContainer
    secondary = Color(0xFF000000),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E0E6),   // macOS Light Pill Selection
    onSecondaryContainer = Color(0xFF000000), // Pure Black text
    tertiary = Color(0xFF000000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE5E5EA),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFFF5F5F7),           // macOS Light Window Background
    onBackground = Color(0xFF000000),         // Pure Black text
    surface = Color(0xFFF5F5F7),
    onSurface = Color(0xFF000000),            // Pure Black text
    surfaceVariant = Color(0xFFEBEBF0),
    onSurfaceVariant = Color(0xFF000000),     // Pure Black text
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),  // Elevated macOS Light Card
    surfaceContainer = Color(0xFFECECEF),     // macOS Light Chrome / Toolbar
    surfaceContainerHigh = Color(0xFFE2E2E8),
    surfaceContainerHighest = Color(0xFFD8D8DF),
    outline = Color(0xFF5A5A60),
    outlineVariant = Color(0xFFC7C7CC),
    error = Color(0xFFD70015),                // macOS Accessible Red
    onError = Color(0xFFFFFFFF),
)

private val MacOsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),              // Pure White for OutlinedButton/TextButton/Focused labels
    onPrimary = Color(0xFF1C1C1E),
    primaryContainer = Color(0xFF3A3A40),     // Elevated macOS Dark button/pill container
    onPrimaryContainer = Color(0xFFFFFFFF),   // Pure White text on primaryContainer
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF1C1C1E),
    secondaryContainer = Color(0xFF424248),   // macOS Dark Pill Selection
    onSecondaryContainer = Color(0xFFFFFFFF), // Pure White text
    tertiary = Color(0xFFFFFFFF),
    onTertiary = Color(0xFF1C1C1E),
    tertiaryContainer = Color(0xFF3A3A3E),
    onTertiaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF1C1C1E),           // macOS Dark Window Charcoal
    onBackground = Color(0xFFFFFFFF),         // Pure White text
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFFFFFFF),            // Pure White text
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFFFFFFF),     // Pure White text
    surfaceContainerLowest = Color(0xFF141416),
    surfaceContainerLow = Color(0xFF2C2C2E),  // Elevated macOS Dark Card
    surfaceContainer = Color(0xFF242426),     // macOS Dark Chrome / Toolbar
    surfaceContainerHigh = Color(0xFF36363A),
    surfaceContainerHighest = Color(0xFF44444A),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF48484A),
    error = Color(0xFFFF453A),                // macOS Dark System Red
    onError = Color(0xFFFFFFFF),
)

object DiemleafButtonStyles {
    /**
     * Filled button colours ensuring pure Black (#000000) text on elevated light containers in Light Mode
     * and pure White (#FFFFFF) text on elevated dark containers in Dark Mode.
     */
    @Composable
    fun primaryFilledColors(): ButtonColors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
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
        content = content,
    )
}
