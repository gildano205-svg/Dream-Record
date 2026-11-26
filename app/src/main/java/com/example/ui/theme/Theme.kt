package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val AntssoyLightColorScheme = lightColorScheme(
    primary = RosePrimary,
    onPrimary = RoseOnPrimary,
    primaryContainer = RosePrimaryContainer,
    onPrimaryContainer = RoseOnPrimaryContainer,
    secondary = MauveSecondary,
    onSecondary = MauveOnSecondary,
    secondaryContainer = RoseSandContainer,
    onSecondaryContainer = RoseSandOnContainer,
    tertiary = CaramelTertiary,
    onTertiary = CaramelOnTertiary,
    tertiaryContainer = CaramelContainer,
    onTertiaryContainer = CaramelOnContainer,
    background = BeigeBackground,
    onBackground = EspressoOnSurface,
    surface = BeigeSurface,
    onSurface = EspressoOnSurface,
    surfaceVariant = BeigeSurfaceContainerHigh,
    onSurfaceVariant = TaupeOnSurfaceVariant,
    surfaceContainerLowest = BeigeSurfaceContainerLowest,
    surfaceContainerLow = BeigeSurfaceContainerLow,
    surfaceContainer = BeigeSurfaceContainer,
    surfaceContainerHigh = BeigeSurfaceContainerHigh,
    surfaceContainerHighest = BeigeSurfaceContainerHighest,
    outline = SandOutline,
    outlineVariant = SandOutlineVariant
)

private val AntssoyDarkColorScheme = darkColorScheme(
    primary = DarkRosePrimary,
    onPrimary = DarkRoseOnPrimary,
    primaryContainer = DarkRoseContainer,
    onPrimaryContainer = DarkRoseOnContainer,
    secondary = DarkMauveSecondary,
    onSecondary = DarkMauveOnSecondary,
    secondaryContainer = DarkRoseSandContainer,
    onSecondaryContainer = DarkRoseSandOnContainer,
    tertiary = DarkCaramelTertiary,
    onTertiary = DarkCaramelOnTertiary,
    background = DarkEspressoBackground,
    onBackground = DarkBeigeOnSurface,
    surface = DarkEspressoSurface,
    onSurface = DarkBeigeOnSurface,
    surfaceVariant = DarkEspressoContainerHigh,
    onSurfaceVariant = DarkTaupeOnSurfaceVariant,
    surfaceContainerLow = DarkEspressoContainerLow,
    surfaceContainer = DarkEspressoContainer,
    surfaceContainerHigh = DarkEspressoContainerHigh,
    surfaceContainerHighest = DarkEspressoContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val AntssoyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AntssoyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AntssoyDarkColorScheme else AntssoyLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AntssoyTypography,
        shapes = AntssoyShapes,
        content = content
    )
}
