package com.mochy.offline.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Sleek Black & Light Orange theme
val DashBg = Color(0xFF000000)
val DashSurface = Color(0xFF121214)
val DashSurfaceHigh = Color(0xFF1C1C20)
val DashAccent = Color(0xFFFFAB66)       // Light orange primary
val DashAccentBright = Color(0xFFFFC188) // Highlight orange
val DashAccentSoft = Color(0xFF331F10)   // Soft dark orange container
val DashText = Color(0xFFF5F5F7)
val DashTextMuted = Color(0xFF9898A2)
val DashTeal = Color(0xFF94E2D5)

// Keep aliases so existing files compile seamlessly while using the new palette
val MochyBg = DashBg
val MochySurface = DashSurface
val MochySurfaceHigh = DashSurfaceHigh
val MochyAccent = DashAccent
val MochyAccentSoft = DashAccentSoft
val MochyText = DashText
val MochyTextMuted = DashTextMuted
val MochyTeal = DashAccentBright

private val DashDarkColors = darkColorScheme(
    primary = DashAccent,
    onPrimary = Color(0xFF1F1004),
    primaryContainer = DashAccentSoft,
    onPrimaryContainer = DashAccentBright,
    secondary = DashAccentBright,
    onSecondary = Color(0xFF1F1004),
    background = DashBg,
    onBackground = DashText,
    surface = DashSurface,
    onSurface = DashText,
    surfaceVariant = DashSurfaceHigh,
    onSurfaceVariant = DashTextMuted
)

@Composable
fun MochyOfflineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DashDarkColors,
        content = content
    )
}
