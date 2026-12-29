package com.moyan.calligraphy.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyan.calligraphy.model.AppThemeMode

/**
 * OpenUI-inspired neutral ink-and-canvas design system derived from `thesysdev/openui`
 * (`IntelligentUITheme` + `@openuidev/react-components` neutral swatches & semantic tints),
 * harmonised with MoYan's vermilion seal emblem.
 */
@Immutable
data class OpenTokens(
    val canvas: Color,
    val page: Color,
    val ink: Color,
    val onInk: Color,
    val muted: Color,
    val faint: Color,
    val surface: Color,
    val surfaceStrong: Color,
    val border: Color,
    val borderStrong: Color,
    val glass: Color,
    val sealRed: Color,
    val sealSoft: Color,
    val brand: Color,
    val brandSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val teal: Color,
    val tealSoft: Color
)

private val OpenLightTokens = OpenTokens(
    canvas = Color(0xFFFDFDFD),       // neutral-25
    page = Color(0xFFF5F5F5),         // neutral-100
    ink = Color(0xFF0D0D0D),          // neutral-1000
    onInk = Color(0xFFFDFDFD),
    muted = Color(0x990D0D0D),        // ink @ 60%
    faint = Color(0x5C0D0D0D),        // ink @ 36%
    surface = Color(0x0A0D0D0D),      // ink @ 4%
    surfaceStrong = Color(0x140D0D0D),// ink @ 8%
    border = Color(0x140D0D0D),       // 1dp crisp hairline
    borderStrong = Color(0x210D0D0D), // interactive outline
    glass = Color(0xECFDFDFD),        // frosted studio pill
    sealRed = Color(0xFFC82829),      // classic vermilion seal
    sealSoft = Color(0x1AC82829),
    brand = Color(0xFF0285FF),
    brandSoft = Color(0x1F0285FF),
    success = Color(0xFF146C3B),
    successSoft = Color(0x1F00A67D),
    warning = Color(0xFF9A5B13),
    warningSoft = Color(0x29F4A340),
    danger = Color(0xFFC82829),
    dangerSoft = Color(0x1FDC2626),
    teal = Color(0xFF0E7490),
    tealSoft = Color(0x1F4B9CA6)
)

private val OpenDarkTokens = OpenTokens(
    canvas = Color(0xFF171719),       // neutral-900
    page = Color(0xFF0F0F11),         // neutral-950
    ink = Color(0xFFFAFAFA),          // neutral-50
    onInk = Color(0xFF0D0D0D),
    muted = Color(0x99FAFAFA),        // ink @ 60%
    faint = Color(0x5CFAFAFA),        // ink @ 36%
    surface = Color(0x0DFAFAFA),      // ink @ 5%
    surfaceStrong = Color(0x1AFAFAFA),// ink @ 10%
    border = Color(0x17FAFAFA),       // 1dp crisp hairline
    borderStrong = Color(0x26FAFAFA), // interactive outline
    glass = Color(0xE8171719),
    sealRed = Color(0xFFD6453D),
    sealSoft = Color(0x24D6453D),
    brand = Color(0xFF4DA3FF),
    brandSoft = Color(0x240285FF),
    success = Color(0xFF4ADE80),
    successSoft = Color(0x2200A67D),
    warning = Color(0xFFFACC15),
    warningSoft = Color(0x26F4A340),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0x22EF4444),
    teal = Color(0xFF5EEAD4),
    tealSoft = Color(0x224B9CA6)
)

private val OpenLightScheme = lightColorScheme(
    primary = Color(0xFF0D0D0D),
    onPrimary = Color(0xFFFCFCFC),
    primaryContainer = Color(0xFFEDEDEF),
    onPrimaryContainer = Color(0xFF0D0D0D),
    secondary = Color(0xFF0285FF),
    onSecondary = Color.White,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF0D0D0D),
    surface = Color(0xFFFDFDFD),
    surfaceVariant = Color(0xFFF3F3F5),
    onSurface = Color(0xFF0D0D0D),
    onSurfaceVariant = Color(0xFF66666B),
    outline = Color(0xFFA3A3AA),
    outlineVariant = Color(0xFFE6E6EA),
    error = Color(0xFFC82829),
    onError = Color.White
)

private val OpenDarkScheme = darkColorScheme(
    primary = Color(0xFFFAFAFA),
    onPrimary = Color(0xFF121214),
    primaryContainer = Color(0xFF2B2B30),
    onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFF4DA3FF),
    onSecondary = Color(0xFF0B1929),
    background = Color(0xFF0F0F11),
    onBackground = Color(0xFFFAFAFA),
    surface = Color(0xFF171719),
    surfaceVariant = Color(0xFF232327),
    onSurface = Color(0xFFFAFAFA),
    onSurfaceVariant = Color(0xFFA0A0A8),
    outline = Color(0xFF5A5A63),
    outlineVariant = Color(0xFF2C2C32),
    error = Color(0xFFF87171),
    onError = Color(0xFF24090C)
)

val LocalOpenDark = staticCompositionLocalOf { false }
val LocalOpenTokens = staticCompositionLocalOf { OpenLightTokens }

val Open: OpenTokens
    @Composable @ReadOnlyComposable get() = LocalOpenTokens.current

val IsOpenDark: Boolean
    @Composable @ReadOnlyComposable get() = LocalOpenDark.current

// OpenUI optical typography weights (440 / 560 / 640) & tabular numerals
val OpenNormal = FontWeight(440)
val OpenMedium = FontWeight(560)
val OpenSemiBold = FontWeight(640)
val TnumStyle = TextStyle(fontFeatureSettings = "tnum")

// OpenUI radii scale
val RadiusSm = RoundedCornerShape(6.dp)
val RadiusMd = RoundedCornerShape(10.dp)
val RadiusLg = RoundedCornerShape(12.dp)
val RadiusXl = RoundedCornerShape(14.dp)
val RadiusCard = RoundedCornerShape(16.dp)
val RadiusDialog = RoundedCornerShape(20.dp)
val PillShape = CircleShape

@Composable
fun Modifier.openCard(
    shape: Shape = RadiusCard,
    soft: Boolean = false
): Modifier {
    val t = Open
    return if (soft) {
        this.clip(shape).background(t.surface, shape)
    } else {
        this.clip(shape).background(t.canvas, shape).border(1.dp, t.border, shape)
    }
}

private val OpenTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = OpenSemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = OpenSemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.25).sp,
        fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = OpenNormal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.12).sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = OpenMedium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun MoYanTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val tokens = if (dark) OpenDarkTokens else OpenLightTokens
    val scheme = if (dark) OpenDarkScheme else OpenLightScheme

    CompositionLocalProvider(
        LocalOpenDark provides dark,
        LocalOpenTokens provides tokens
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = OpenTypography,
            content = content
        )
    }
}
