package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

private val WallifyDarkColors = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF281B47),
    onPrimaryContainer = ElectricVioletSoft,
    secondary = LuminousCyan,
    onSecondary = Color(0xFF042026),
    secondaryContainer = Color(0xFF0F2D36),
    onSecondaryContainer = Color(0xFFA5F3FC),
    tertiary = ProGold,
    onTertiary = Color(0xFF261C03),
    background = ObsidianBg,
    onBackground = ObsidianOnBg,
    surface = ObsidianSurface,
    onSurface = ObsidianOnBg,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    surfaceContainerLowest = Color(0xFF07080B),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2D3243),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2330),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0505),
)

private val WallifyAmoledColors = WallifyDarkColors.copy(
    background = AmoledBg,
    surface = AmoledSurface,
    surfaceVariant = AmoledSurfaceHigh,
    surfaceContainerLowest = AmoledBg,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceHigh,
    surfaceContainerHigh = AmoledSurfaceHighest,
    surfaceContainerHighest = Color(0xFF202430),
    outline = AmoledOutline,
    outlineVariant = Color(0xFF141720),
)

private val WallifyLightColors = lightColorScheme(
    primary = ElectricVioletDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = LuminousCyanDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = ProGoldDeep,
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = DaylightOnBg,
    surface = DaylightSurface,
    onSurface = DaylightOnBg,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = DaylightOnSurfaceMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFCFCFF),
    surfaceContainer = DaylightSurfaceHigh,
    surfaceContainerHigh = DaylightSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD7DBEA),
    outline = DaylightOutline,
    outlineVariant = Color(0xFFE5E7F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

val WallifyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun WallifyTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        ThemeMode.DARK -> WallifyDarkColors
        ThemeMode.AMOLED -> WallifyAmoledColors
        ThemeMode.LIGHT -> WallifyLightColors
    }
    val useLightBars = themeMode == ThemeMode.LIGHT
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WallifyTypography,
        shapes = WallifyShapes,
        content = content,
    )
}
