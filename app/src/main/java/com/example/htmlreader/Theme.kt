package com.example.htmlreader

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 深绿配色：主线是「墨绿 + 泛绿纸白 + 暖棕点缀」。
 * 阅读器的气质应该安静、克制，所以大面积留给纸面底色，
 * 深绿只出现在主操作、进度、当前状态上，暖棕只用来点一下标注/提示。
 */
private val DeepGreenLight = lightColorScheme(
    primary = Color(0xFF14573F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC9E6D5),
    onPrimaryContainer = Color(0xFF06281C),
    secondary = Color(0xFF4E6E60),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E6DC),
    onSecondaryContainer = Color(0xFF12271F),
    tertiary = Color(0xFF8A6B3B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF0DFC0),
    onTertiaryContainer = Color(0xFF2C200D),
    background = Color(0xFFF1F5F0),
    onBackground = Color(0xFF14211A),
    surface = Color(0xFFF1F5F0),
    onSurface = Color(0xFF14211A),
    surfaceVariant = Color(0xFFDCE5DD),
    onSurfaceVariant = Color(0xFF52625A),
    outline = Color(0xFF74867B),
    outlineVariant = Color(0xFFC9D6CC),
    surfaceBright = Color(0xFFF1F5F0),
    surfaceDim = Color(0xFFD7E0D9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FBF7),
    surfaceContainer = Color(0xFFEBF1EB),
    surfaceContainerHigh = Color(0xFFE5EDE6),
    surfaceContainerHighest = Color(0xFFDDE7DF),
    inverseSurface = Color(0xFF2A3A31),
    inverseOnSurface = Color(0xFFEDF4EE),
    inversePrimary = Color(0xFF8FD6B2),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF14573F),
)

private val DeepGreenDark = darkColorScheme(
    primary = Color(0xFF8FD6B2),
    onPrimary = Color(0xFF003926),
    primaryContainer = Color(0xFF1A4C39),
    onPrimaryContainer = Color(0xFFC6EFD8),
    secondary = Color(0xFFB3CCC0),
    onSecondary = Color(0xFF1E342B),
    secondaryContainer = Color(0xFF2C463B),
    onSecondaryContainer = Color(0xFFD2E8DC),
    tertiary = Color(0xFFDCC08C),
    onTertiary = Color(0xFF3D2E12),
    tertiaryContainer = Color(0xFF55431F),
    onTertiaryContainer = Color(0xFFF8E3BC),
    background = Color(0xFF0C1410),
    onBackground = Color(0xFFDCE5DE),
    surface = Color(0xFF0C1410),
    onSurface = Color(0xFFDCE5DE),
    surfaceVariant = Color(0xFF3E4A43),
    onSurfaceVariant = Color(0xFFA9B8AE),
    outline = Color(0xFF85958B),
    outlineVariant = Color(0xFF2F3D35),
    surfaceBright = Color(0xFF22322A),
    surfaceDim = Color(0xFF0C1410),
    surfaceContainerLowest = Color(0xFF080F0C),
    surfaceContainerLow = Color(0xFF111B16),
    surfaceContainer = Color(0xFF15211B),
    surfaceContainerHigh = Color(0xFF1B2922),
    surfaceContainerHighest = Color(0xFF22322A),
    inverseSurface = Color(0xFFDCE5DE),
    inverseOnSurface = Color(0xFF17211B),
    inversePrimary = Color(0xFF14573F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF8FD6B2),
)

/** 标题收紧一点、字重层次拉开，比默认 Material 更有编辑感 */
private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
    ),
)

@Composable
fun HtmlReaderTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (dark) DeepGreenDark else DeepGreenLight,
        typography = AppTypography,
        content = content,
    )
}
