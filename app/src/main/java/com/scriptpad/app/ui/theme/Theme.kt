package com.scriptpad.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Warm editorial paper palette for Light mode; low-glare cinema slate for Dark mode.
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1F4E5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDE7F0),
    onPrimaryContainer = Color(0xFF07202A),
    secondary = Color(0xFF8C4A32),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBD0),
    onSecondaryContainer = Color(0xFF361004),
    tertiary = Color(0xFF2E6B5E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF1C1B18),
    surface = Color(0xFFFCFBF7),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFEBE7DE),
    onSurfaceVariant = Color(0xFF4B473F),
    outline = Color(0xFF7D776C),
    outlineVariant = Color(0xFFD5CFC3)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8ACCE0),
    onPrimary = Color(0xFF003544),
    primaryContainer = Color(0xFF164352),
    onPrimaryContainer = Color(0xFFCDE7F0),
    secondary = Color(0xFFFFB59D),
    onSecondary = Color(0xFF531F0C),
    secondaryContainer = Color(0xFF6F341E),
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = Color(0xFF8BD4C3),
    onTertiary = Color(0xFF00382F),
    background = Color(0xFF141517),
    onBackground = Color(0xFFEAE7E0),
    surface = Color(0xFF1B1D20),
    onSurface = Color(0xFFEAE7E0),
    surfaceVariant = Color(0xFF272A2F),
    onSurfaceVariant = Color(0xFFC4BFA9),
    outline = Color(0xFF8F8B7E),
    outlineVariant = Color(0xFF3A3E45)
)

val ScriptPadTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

val IndexCardColors = listOf(
    0xFF3D5A80L, // Slate Blue
    0xFF2A9D8FL, // Teal
    0xFFE76F51L, // Terracotta
    0xFFE9C46AL, // Ochre
    0xFF6D597AL, // Plum
    0xFF588157L  // Sage
)

@Composable
fun ScriptPadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ScriptPadTypography,
        content = content
    )
}
