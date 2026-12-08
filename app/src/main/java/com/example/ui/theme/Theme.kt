package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat

@Immutable
data class RouteSemanticColors(
    val canvasBackground: Color = MapCanvasBg,
    val border: Color = SlateBorder,
    val badgeText: Color = ElectricBlueLight,
    val routeNormal: Color = ElectricBlue,
    val routeWarn: Color = AmberWarm,
    val routeOver: Color = CoralRed,
    val startStop: Color = GoldStart,
    val endStop: Color = OrangeEnd,
    val midStop: Color = EmeraldSoft,
    val cutMark: Color = CoralRedSoft,
    val pinCrosshair: Color = CyanPin,
    val successText: Color = EmeraldSoft,
    val successContainer: Color = DeepEmeraldContainer,
    val amberAction: Color = AmberAccent,
    val violetAction: Color = VioletAction,
    val tealAction: Color = TealAction
)

val LocalRouteColors = staticCompositionLocalOf { RouteSemanticColors() }

private val CartographicDarkScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = DeepBlueContainer,
    onPrimaryContainer = ElectricBlueLight,
    secondary = EmeraldAccent,
    onSecondary = Color.White,
    secondaryContainer = DeepEmeraldContainer,
    onSecondaryContainer = EmeraldSoft,
    tertiary = AmberAccent,
    onTertiary = Color.White,
    tertiaryContainer = DeepAmberContainer,
    onTertiaryContainer = AmberWarm,
    background = ObsidianBg,
    onBackground = SlateText,
    surface = SlateSurface,
    onSurface = SlateText,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = SlateMuted,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = CoralRed,
    onError = Color.White,
    errorContainer = DeepRedContainer,
    onErrorContainer = CoralRedSoft
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun GpxRouteTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    CompositionLocalProvider(LocalRouteColors provides RouteSemanticColors()) {
        MaterialTheme(
            colorScheme = CartographicDarkScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
