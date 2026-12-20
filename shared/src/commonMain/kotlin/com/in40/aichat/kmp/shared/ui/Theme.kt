package com.in40.aichat.kmp.shared.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// VTB brand accent (aurora blue) per the brand book: #00AAFF, gradient
// #00AAFF → #00E0FF. Text on the accent stays the dark navy token #0A2540.
val Accent = Color(0xFF00AAFF)
val AccentLight = Color(0xFFE5F6FF)
val AccentDark = Color(0xFF4FC3FF)
val AccentContainerDark = Color(0xFF0A3A5C)
val OnAccentLight = Color(0xFF0A2540)
val SurfaceLight = Color(0xFFFDFCFF)
val SurfaceVariantLight = Color(0xFFE7E5F3)
val OnSurfaceLight = Color(0xFF1B1B1F)
val SurfaceDark = Color(0xFF121216)
val SurfaceVariantDark = Color(0xFF2A2A33)
val OnSurfaceDark = Color(0xFFE5E1E9)
val UserBubbleLight = Color(0xFFE5F6FF)
val UserBubbleDark = Color(0xFF103347)
val CodeBackgroundLight = Color(0xFFF3F2FA)

/** Цель сообщения: ИФТ-флоу (синий) / внешняя модель (зелёный). */
val BlueFlow = Color(0xFF1E88E5)
val GreenModel = Color(0xFF43A047)

private val LightScheme = lightColorScheme(
    primary = Accent,
    onPrimary = OnAccentLight,
    primaryContainer = AccentLight,
    onPrimaryContainer = OnAccentLight,
    secondary = Color(0xFF5A5D7E),
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Color(0xFF494854),
    outline = Color(0xFF7B7A88),
    outlineVariant = Color(0xFFCCCBD8),
    error = Color(0xFFBA1A1A),
)

private val DarkScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = OnAccentLight,
    primaryContainer = AccentContainerDark,
    onPrimaryContainer = Color(0xFFDFF4FF),
    secondary = Color(0xFFC3C4DD),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFFC7C5D0),
    outline = Color(0xFF95939F),
    outlineVariant = Color(0xFF494854),
    error = Color(0xFFFFB4AB),
)

/** Боевая палитра VTB (порт Theme.kt; статус-бар — платформенная мелочь, на iOS не нужен). */
@Composable
fun AiChatTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content,
    )
}
