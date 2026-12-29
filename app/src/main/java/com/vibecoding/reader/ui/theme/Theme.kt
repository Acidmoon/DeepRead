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
    // Kami token：羊皮纸底、象牙白纸面、暖灰阶、唯一强调色墨蓝
    primary = Color(0xFF1B365D),
    onPrimary = Color(0xFFFAF9F5),
    primaryContainer = Color(0xFFE4ECF5),
    onPrimaryContainer = Color(0xFF12233B),
    secondary = Color(0xFF504E49),
    onSecondary = Color(0xFFFAF9F5),
    secondaryContainer = Color(0xFFE8E6DC),
    onSecondaryContainer = Color(0xFF23221F),
    background = Color(0xFFF5F4ED),
    onBackground = Color(0xFF141413),
    surface = Color(0xFFFAF9F5),
    onSurface = Color(0xFF141413),
    surfaceVariant = Color(0xFFE8E6DC),
    onSurfaceVariant = Color(0xFF504E49),
    surfaceContainerLowest = Color(0xFFFAF9F5),
    surfaceContainerLow = Color(0xFFF5F4ED),
    surfaceContainer = Color(0xFFFAF9F5),
    surfaceContainerHigh = Color(0xFFEFEDE4),
    surfaceContainerHighest = Color(0xFFE8E6DC),
    outline = Color(0xFF8A877C),
    outlineVariant = Color(0xFFDDD9CB),
    error = Color(0xFF8B4513),
    onError = Color(0xFFFFF8F1),
    errorContainer = Color(0xFFF0E0D8),
    onErrorContainer = Color(0xFF5E2C0C)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBFE6),
    onPrimary = Color(0xFF10233A),
    primaryContainer = Color(0xFF23384F),
    onPrimaryContainer = Color(0xFFDCE8F5),
    secondary = Color(0xFFB9B4A6),
    onSecondary = Color(0xFF1A1A18),
    secondaryContainer = Color(0xFF2A2A27),
    onSecondaryContainer = Color(0xFFE3E1D8),
    background = Color(0xFF141413),
    onBackground = Color(0xFFEDEBE3),
    surface = Color(0xFF1F1F1D),
    onSurface = Color(0xFFEDEBE3),
    surfaceVariant = Color(0xFF2A2A27),
    onSurfaceVariant = Color(0xFFB5B1A4),
    surfaceContainerLowest = Color(0xFF0F0F0E),
    surfaceContainerLow = Color(0xFF1A1A18),
    surfaceContainer = Color(0xFF1F1F1D),
    surfaceContainerHigh = Color(0xFF262624),
    surfaceContainerHighest = Color(0xFF30302E),
    outline = Color(0xFF7C786C),
    outlineVariant = Color(0xFF3A3936),
    error = Color(0xFFD9A57E),
    onError = Color(0xFF3A1F0C),
    errorContainer = Color(0xFF4A2A14),
    onErrorContainer = Color(0xFFF0D8C4)
)

private val ReaderTypography = Typography(
    // 五档字号：22 / 17 / 16 / 14 / 12，最小 12sp（Kami 屏幕下限）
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
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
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
        fontSize = 12.sp,
        lineHeight = 16.sp,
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
