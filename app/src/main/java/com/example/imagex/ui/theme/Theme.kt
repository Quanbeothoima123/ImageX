package com.example.imagex.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Premium dark palette optimized for photo viewing:
 * - Deep background for contrast
 * - Slightly lifted surfaces for cards
 * - Soft accent (primary) for highlights
 */
private val PremiumDarkColorScheme = darkColorScheme(
    primary = Color(0xFFB8A6FF),        // soft violet accent
    onPrimary = Color(0xFF1A102A),

    secondary = Color(0xFF9AD7FF),      // soft cyan accent
    onSecondary = Color(0xFF071521),

    tertiary = Color(0xFFFFB4D9),
    onTertiary = Color(0xFF2A0E1C),

    background = Color(0xFF0B0B10),     // deep near-black
    onBackground = Color(0xFFEAEAF2),

    surface = Color(0xFF12121A),        // base surface
    onSurface = Color(0xFFEAEAF2),

    surfaceVariant = Color(0xFF1B1B27), // used for pill / subtle areas
    onSurfaceVariant = Color(0xFFCFCFE6),

    outline = Color(0xFF2C2C3A),
    outlineVariant = Color(0xFF232332)
)

@Composable
fun ImageXTheme(
    // Force dark theme by default (best for photo contrast)
    darkTheme: Boolean = true,
    // Turn off dynamic color to keep consistent premium palette
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    // If later you want "follow system", just change default:
    // darkTheme: Boolean = isSystemInDarkTheme()
    // dynamicColor: Boolean = true

    val scheme = PremiumDarkColorScheme

    MaterialTheme(
        colorScheme = scheme,
        typography = Typography,
        content = content
    )
}
