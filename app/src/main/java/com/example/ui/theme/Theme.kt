package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val HueLensLightColors = lightColorScheme(
    primary = InkNavy,
    onPrimary = Color.White,
    primaryContainer = InkNavyContainer,
    onPrimaryContainer = OnInkNavyContainer,
    secondary = PigmentCoral,
    onSecondary = OnPigmentCoral,
    secondaryContainer = PigmentCoralContainer,
    onSecondaryContainer = OnPigmentCoralContainer,
    tertiary = StudioTeal,
    onTertiary = OnStudioTeal,
    tertiaryContainer = StudioTealContainer,
    onTertiaryContainer = OnStudioTealContainer,
    background = CanvasCream,
    onBackground = InkOnCanvas,
    surface = CanvasSurface,
    onSurface = InkOnCanvas,
    surfaceVariant = CanvasSurfaceMuted,
    onSurfaceVariant = InkMutedOnCanvas,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F0E7),
    surfaceContainer = CanvasSurfaceMuted,
    surfaceContainerHigh = CanvasSurfaceHighest,
    surfaceContainerHighest = Color(0xFFDCD4C2),
    outline = CanvasOutline,
    outlineVariant = Color(0xFFE4DDD0),
    error = ErrorCrimson,
    onError = Color.White
)

private val HueLensDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceMuted,
    onSurfaceVariant = DarkMutedText,
    surfaceContainerLowest = Color(0xFF0C101C),
    surfaceContainerLow = Color(0xFF151C30),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceMuted,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = Color(0xFF28314D),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

val HueLensShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HueLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) HueLensDarkColors else HueLensLightColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HueLensTypography,
        shapes = HueLensShapes,
        content = content
    )
}
