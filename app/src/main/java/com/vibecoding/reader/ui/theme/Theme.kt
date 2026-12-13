package com.vibecoding.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D5FD6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4EEFC),
    onPrimaryContainer = Color(0xFF0E357D),
    secondary = Color(0xFF4F5D6E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6EBF2),
    onSecondaryContainer = Color(0xFF1E2936),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1C1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFEAECEF),
    onSurfaceVariant = Color(0xFF595D66),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F5F7),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECEEF2),
    surfaceContainerHighest = Color(0xFFE2E5EB),
    outline = Color(0xFF8A909B),
    outlineVariant = Color(0xFFD8DCE3)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7AAEFF),
    onPrimary = Color(0xFF071E42),
    primaryContainer = Color(0xFF1C355E),
    onPrimaryContainer = Color(0xFFD9E7FF),
    secondary = Color(0xFF9EB0C4),
    onSecondary = Color(0xFF14212E),
    secondaryContainer = Color(0xFF253240),
    onSecondaryContainer = Color(0xFFD8E3F0),
    background = Color(0xFF121417),
    onBackground = Color(0xFFECEDF0),
    surface = Color(0xFF1C1F24),
    onSurface = Color(0xFFECEDF0),
    surfaceVariant = Color(0xFF262A31),
    onSurfaceVariant = Color(0xFF9FA5B0),
    surfaceContainerLowest = Color(0xFF0E1013),
    surfaceContainerLow = Color(0xFF15181C),
    surfaceContainer = Color(0xFF1C1F24),
    surfaceContainerHigh = Color(0xFF252930),
    surfaceContainerHighest = Color(0xFF2E333C),
    outline = Color(0xFF6E7480),
    outlineVariant = Color(0xFF323740)
)

private val ReaderTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Normal
    )
)

@Composable
fun ReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ReaderTypography,
        content = content
    )
}
