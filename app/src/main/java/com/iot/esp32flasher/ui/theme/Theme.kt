package com.iot.esp32flasher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ConsoleBgLight = Color(0xFF0D141F)
val ConsoleBgDark = Color(0xFF080D13)
val ConsoleText = Color(0xFFDCE6F2)
val ConsoleSuccess = Color(0xFF4ADE80)
val ConsoleError = Color(0xFFF87171)
val ConsoleAccent = Color(0xFF38BDF8)

val StatusGreenDot = Color(0xFF10B981)
val StatusAmberDot = Color(0xFFF59E0B)
val StatusRedDot = Color(0xFFEF4444)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF052436),
    primaryContainer = Color(0xFF0C3C58),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E1F),
    secondaryContainer = Color(0xFF0A3828),
    onSecondaryContainer = Color(0xFF6EE7B7),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF41151C),
    onErrorContainer = Color(0xFFFCA5A5),
    background = Color(0xFF0E141B),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF0E141B),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A2533),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF0A0F14),
    surfaceContainerLow = Color(0xFF151E28),
    surfaceContainer = Color(0xFF18222E),
    surfaceContainerHigh = Color(0xFF1E2A38),
    surfaceContainerHighest = Color(0xFF253445),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1F2B38)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF075985),
    secondary = Color(0xFF15803D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCFCE7),
    onSecondaryContainer = Color(0xFF15803D),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFFB91C1C),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEBF1F7),
    onSurfaceVariant = Color(0xFF64748B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F8FC),
    surfaceContainer = Color(0xFFF0F5FA),
    surfaceContainerHigh = Color(0xFFEBF1F7),
    surfaceContainerHighest = Color(0xFFE2EAF2),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE6ECF2)
)

@Composable
fun ESP32FlasherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content
    )
}
