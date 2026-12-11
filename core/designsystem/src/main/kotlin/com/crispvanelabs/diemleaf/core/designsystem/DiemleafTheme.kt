package com.crispvanelabs.diemleaf.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DiemleafLightColorScheme = lightColorScheme(
    primary = Color(0xFF1B6B4D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFA6F2CE),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4D6357),
    onSecondary = Color(0xFFFFFFFF),
    surface = Color(0xFFFBFDF9),
    onSurface = Color(0xFF191C1A),
)

private val DiemleafDarkColorScheme = darkColorScheme(
    primary = Color(0xFF8BD5B3),
    onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF005138),
    onPrimaryContainer = Color(0xFFA6F2CE),
    secondary = Color(0xFFB4CCBD),
    onSecondary = Color(0xFF1F352A),
    surface = Color(0xFF111412),
    onSurface = Color(0xFFE1E3DF),
)

@Composable
fun DiemleafTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DiemleafDarkColorScheme
        else -> DiemleafLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
