package com.example.htmlreader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 配色基调：深绿（品牌主色）+ iOS 式分层灰绿中性色 + 少量暖琥珀点缀。
 * 大面积留给干净的纸白与浅灰绿，深绿只出现在主操作、当前状态和进度上；
 * 浅色卡片纯白、边框发丝级；深色卡片亮度高于底色（符合暗色层级直觉）。
 */
private val DeepGreenLight = lightColorScheme(
    primary = Color(0xFF165C43),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCECE2),
    onPrimaryContainer = Color(0xFF0D3B2A),
    secondary = Color(0xFF566B60),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5EDE7),
    onSecondaryContainer = Color(0xFF1B2D24),
    tertiary = Color(0xFF9A7633),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6EAD0),
    onTertiaryContainer = Color(0xFF3A2A0C),
    background = Color(0xFFF2F5F1),
    onBackground = Color(0xFF15211A),
    surface = Color(0xFFF7F9F6),
    onSurface = Color(0xFF15211A),
    surfaceVariant = Color(0xFFE4EAE3),
    onSurfaceVariant = Color(0xFF637168),
    outline = Color(0xFF9AA79E),
    outlineVariant = Color(0xFFE1E7E0),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE2E8E1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9F6),
    surfaceContainer = Color(0xFFEDF1EC),
    surfaceContainerHigh = Color(0xFFE7ECE6),
    surfaceContainerHighest = Color(0xFFDDE5DD),
    inverseSurface = Color(0xFF24342B),
    inverseOnSurface = Color(0xFFF1F5F1),
    inversePrimary = Color(0xFF93D8B4),
    error = Color(0xFFB83B35),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE9E7),
    onErrorContainer = Color(0xFF5C1512),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF165C43),
)

private val DeepGreenDark = darkColorScheme(
    primary = Color(0xFF92D7B3),
    onPrimary = Color(0xFF053A26),
    primaryContainer = Color(0xFF1D4A38),
    onPrimaryContainer = Color(0xFFC8EFD9),
    secondary = Color(0xFFB3C9BD),
    onSecondary = Color(0xFF1E3329),
    secondaryContainer = Color(0xFF283E33),
    onSecondaryContainer = Color(0xFFD2E7DC),
    tertiary = Color(0xFFE0C288),
    onTertiary = Color(0xFF3E2E10),
    tertiaryContainer = Color(0xFF544220),
    onTertiaryContainer = Color(0xFFF7E3BD),
    background = Color(0xFF0C1410),
    onBackground = Color(0xFFE0E7E2),
    surface = Color(0xFF111B16),
    onSurface = Color(0xFFE0E7E2),
    surfaceVariant = Color(0xFF3A483F),
    onSurfaceVariant = Color(0xFFA2B2A7),
    outline = Color(0xFF7E8F84),
    outlineVariant = Color(0xFF223129),
    surfaceBright = Color(0xFF22322A),
    surfaceDim = Color(0xFF0C1410),
    surfaceContainerLowest = Color(0xFF17231D),
    surfaceContainerLow = Color(0xFF141F19),
    surfaceContainer = Color(0xFF0F1914),
    surfaceContainerHigh = Color(0xFF1E2D25),
    surfaceContainerHighest = Color(0xFF283930),
    inverseSurface = Color(0xFFDDE6DF),
    inverseOnSurface = Color(0xFF18241D),
    inversePrimary = Color(0xFF165C43),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
    surfaceTint = Color(0xFF92D7B3),
)

/** iOS 式字体层级：大标题收紧、列表标题 17sp 半粗、说明文字克制的次级灰 */
private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 34.sp,
        lineHeight = 41.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 31.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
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
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HtmlReaderTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (dark) DeepGreenDark else DeepGreenLight,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/** 干净的圆角细进度条：不用 M3 LinearProgressIndicator，避免尾部多一颗端点圆点 */
@Composable
internal fun SlimProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 3.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(trackColor),
    ) {
        val p = progress.coerceIn(0f, 1f)
        if (p > 0.002f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(p)
                    .height(height)
                    .background(color),
            )
        }
    }
}
