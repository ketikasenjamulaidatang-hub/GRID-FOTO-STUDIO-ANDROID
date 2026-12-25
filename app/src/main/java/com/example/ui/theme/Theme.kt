package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = FiberBluePrimary,
    onPrimary = OnFiberBlue,
    primaryContainer = BlueprintIceContainer,
    onPrimaryContainer = OnBlueprintIce,
    secondary = SignalTealSecondary,
    onSecondary = OnSignalTeal,
    secondaryContainer = SignalTealContainer,
    onSecondaryContainer = OnSignalTealContainer,
    tertiary = AmberMarkerTertiary,
    onTertiary = OnAmberMarker,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = ErrorCrimson,
    onError = OnFiberBlue,
    errorContainer = ErrorSoftContainer,
    onErrorContainer = OnErrorSoftContainer,
    background = PaperBackground,
    onBackground = InkOnSurface,
    surface = CrispSurface,
    onSurface = InkOnSurface,
    surfaceVariant = SurfaceMuted,
    onSurfaceVariant = SlateOnSurfaceVariant,
    outline = HairlineOutline,
    outlineVariant = SoftHairline,
)

private val DarkColorScheme = darkColorScheme(
    primary = FiberBlueDarkPrimary,
    onPrimary = OnFiberBlueDark,
    primaryContainer = BlueprintDarkContainer,
    onPrimaryContainer = OnBlueprintDark,
    secondary = SignalTealDark,
    onSecondary = OnSignalTealDark,
    secondaryContainer = SignalTealDarkContainer,
    onSecondaryContainer = OnSignalTealDarkContainer,
    tertiary = AmberDark,
    onTertiary = OnAmberDark,
    tertiaryContainer = AmberDarkContainer,
    onTertiaryContainer = OnAmberDarkContainer,
    background = NightBackground,
    onBackground = NightInk,
    surface = NightSurface,
    onSurface = NightInk,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightMuted,
    outline = NightOutline,
    outlineVariant = NightSurfaceVariant,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun FotoTiangTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
