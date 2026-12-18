package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RoyalDarkColorScheme = darkColorScheme(
    primary = RoyalGold,
    onPrimary = OnRoyalGold,
    primaryContainer = SurfaceHighlight,
    onPrimaryContainer = RoyalGold,
    secondary = ArcadeCyan,
    onSecondary = OnArcadeCyan,
    secondaryContainer = SurfaceElevated,
    onSecondaryContainer = ArcadeCyan,
    tertiary = EmeraldAccent,
    onTertiary = MidnightBg,
    background = MidnightBg,
    onBackground = TextPrimary,
    surface = SurfaceNavy,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = CrimsonAccent,
    onError = TextPrimary
)

private val RoyalLightColorScheme = lightColorScheme(
    primary = RoyalGoldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF451A03),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = IvoryElevated,
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = IvoryBg,
    onBackground = LightTextPrimary,
    surface = IvorySurface,
    onSurface = LightTextPrimary,
    surfaceVariant = IvoryElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = IvoryBorder,
    error = Color(0xFFE11D48),
    onError = Color.White
)

@Immutable
data class ArcadeExtendedColors(
    val isDark: Boolean = true,
    val glassSurface: Color = Color(0xCC11182C),
    val glassBorder: Color = Color(0x66F5B841),
    val stageTop: Color = Color(0xFF060914),
    val stageBottom: Color = Color(0xFF090F22)
)

val LocalArcadeExtendedColors = staticCompositionLocalOf { ArcadeExtendedColors() }

val ArcadeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RoyalArcadeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RoyalDarkColorScheme else RoyalLightColorScheme
    val ext = if (darkTheme) {
        ArcadeExtendedColors(
            isDark = true,
            glassSurface = Color(0xCC11182C),
            glassBorder = Color(0x55F5B841),
            stageTop = Color(0xFF050812),
            stageBottom = Color(0xFF0B1226)
        )
    } else {
        ArcadeExtendedColors(
            isDark = false,
            glassSurface = Color(0xE6FFFFFF),
            glassBorder = Color(0x66C8820B),
            stageTop = Color(0xFFF6F2E9),
            stageBottom = Color(0xFFE8E1D1)
        )
    }

    CompositionLocalProvider(LocalArcadeExtendedColors provides ext) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ArcadeTypography,
            shapes = ArcadeShapes,
            content = content
        )
    }
}
