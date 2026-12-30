package com.safescan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SafeScanLightColors = lightColorScheme(
    primary = Color(0xFF2457D6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7EEFF),
    onPrimaryContainer = Color(0xFF10265F),
    secondary = Color(0xFF087F8C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7F4F4),
    onSecondaryContainer = Color(0xFF073B42),
    tertiary = Color(0xFF6750A4),
    background = Color(0xFFF5F7FC),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9EDF5),
    surfaceContainer = Color(0xFFEEF2F9),
    surfaceContainerLow = Color(0xFFF7F9FD),
    error = Color(0xFFBA1A1A),
    outline = Color(0xFF77839A)
)

private val SafeScanDarkColors = darkColorScheme(
    primary = Color(0xFF9DB5FF),
    onPrimary = Color(0xFF09245F),
    primaryContainer = Color(0xFF183878),
    onPrimaryContainer = Color(0xFFE2E9FF),
    secondary = Color(0xFF79D7DE),
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF07515A),
    onSecondaryContainer = Color(0xFFB9F1F3),
    tertiary = Color(0xFFD0BCFF),
    background = Color(0xFF0D1422),
    surface = Color(0xFF151E2E),
    surfaceVariant = Color(0xFF273247),
    surfaceContainer = Color(0xFF1B2638),
    surfaceContainerLow = Color(0xFF121C2B),
    error = Color(0xFFFFB4AB),
    outline = Color(0xFF8793A8)
)

@Composable
fun SafeScanTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) SafeScanDarkColors else SafeScanLightColors

    MaterialTheme(
        colorScheme = colors,
        typography = MaterialTheme.typography,
        content = content
    )
}
