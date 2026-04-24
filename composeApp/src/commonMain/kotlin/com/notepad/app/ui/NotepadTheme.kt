package com.notepad.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.notepad.app.core.ThemeMode

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5F8B),
    onPrimary = Color(0xFFF7FBFF),
    secondary = Color(0xFF49667A),
    background = Color(0xFFF5F3EE),
    surface = Color(0xFFFBFAF7),
    surfaceVariant = Color(0xFFE8E2D8),
    onSurface = Color(0xFF1F2328),
    onSurfaceVariant = Color(0xFF56606B),
    outline = Color(0xFFD5CCC0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FC5EF),
    onPrimary = Color(0xFF10324B),
    secondary = Color(0xFFABC5D8),
    background = Color(0xFF171A1E),
    surface = Color(0xFF1C2025),
    surfaceVariant = Color(0xFF262C33),
    onSurface = Color(0xFFE8E6E3),
    onSurfaceVariant = Color(0xFFAAB4BE),
    outline = Color(0xFF36404A),
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun NotepadTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = when (themeMode) {
            ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) DarkColors else LightColors
            ThemeMode.DARK -> DarkColors
            ThemeMode.LIGHT -> LightColors
        },
        typography = AppTypography,
        content = content,
    )
}
