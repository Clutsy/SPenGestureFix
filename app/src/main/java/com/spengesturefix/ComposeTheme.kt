package com.spengesturefix

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Wheel accent selected by the user. The dashboard reads it so section icons
 * and highlights can follow the same color as the Air Command wheel.
 */
val LocalWheelAccent = staticCompositionLocalOf { Color(0xFF29B6F6) }

/**
 * "Midnight ink" dark palette: deep blue-black surfaces with a sky-cyan
 * accent that matches the default wheel color. Every surface role is tuned
 * for separation without heavy shadows.
 */
private val SpenDarkColors = darkColorScheme(
    primary = Color(0xFF8BD5FF),
    onPrimary = Color(0xFF00344C),
    primaryContainer = Color(0xFF0E4A66),
    onPrimaryContainer = Color(0xFFCBE8FF),
    secondary = Color(0xFF7FDBC8),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF145247),
    onSecondaryContainer = Color(0xFF9CF2DE),
    tertiary = Color(0xFFFFC46B),
    onTertiary = Color(0xFF442B00),
    tertiaryContainer = Color(0xFF5F3E00),
    onTertiaryContainer = Color(0xFFFFE2B8),
    background = Color(0xFF070A0F),
    onBackground = Color(0xFFE3E8EF),
    surface = Color(0xFF0C1118),
    onSurface = Color(0xFFE3E8EF),
    surfaceVariant = Color(0xFF1A222D),
    onSurfaceVariant = Color(0xFFB9C4D2),
    surfaceContainerLowest = Color(0xFF080C12),
    surfaceContainerLow = Color(0xFF10161F),
    surfaceContainer = Color(0xFF141B25),
    surfaceContainerHigh = Color(0xFF1B2430),
    surfaceContainerHighest = Color(0xFF232E3C),
    outline = Color(0xFF8A96A8),
    outlineVariant = Color(0xFF2E3A4A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

/** Pure-black AMOLED variant: saves battery on the Note 3 OLED panel. */
private val SpenAmoledColors = SpenDarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF090C11),
    surfaceContainerLowest = Color(0xFF05070A),
    surfaceContainerLow = Color(0xFF0C1017),
    surfaceContainer = Color(0xFF11161E),
    surfaceContainerHigh = Color(0xFF171E28),
    surfaceContainerHighest = Color(0xFF1F2834),
    surfaceVariant = Color(0xFF1A222D)
)

private val SpenLightColors = lightColorScheme(
    primary = Color(0xFF00658C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC4E7FF),
    onPrimaryContainer = Color(0xFF001E2C),
    secondary = Color(0xFF1B6B5C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFA6F2E0),
    onSecondaryContainer = Color(0xFF00201B),
    tertiary = Color(0xFF795900),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDF9A),
    onTertiaryContainer = Color(0xFF261A00),
    background = Color(0xFFF7FAFD),
    onBackground = Color(0xFF171C22),
    surface = Color(0xFFF7FAFD),
    onSurface = Color(0xFF171C22),
    surfaceVariant = Color(0xFFDDE3EA),
    onSurfaceVariant = Color(0xFF414850),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFEBF0F5),
    surfaceContainerHigh = Color(0xFFE5EBF1),
    surfaceContainerHighest = Color(0xFFDFE6EC),
    outline = Color(0xFF717880),
    outlineVariant = Color(0xFFC0C7D0),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val SpenTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

private val SpenShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

/**
 * AMOLED is the historical default of this app, so the parameter defaults to
 * true and existing call sites keep compiling. MainActivity passes the real
 * persisted preference; activities that only render media keep pure black.
 */
@Composable
fun SpenFixTheme(
    amoled: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = when {
            amoled -> SpenAmoledColors
            else -> SpenDarkColors
        },
        typography = SpenTypography,
        shapes = SpenShapes,
        content = content
    )
}
