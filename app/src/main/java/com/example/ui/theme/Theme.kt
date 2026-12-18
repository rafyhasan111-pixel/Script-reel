package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = ElectricCoral,
    onPrimary = Color(0xFF140603),
    primaryContainer = ElectricCoralDark,
    onPrimaryContainer = ElectricCoralSoft,
    secondary = StudioCyan,
    onSecondary = Color(0xFF031922),
    secondaryContainer = StudioCyanDark,
    onSecondaryContainer = StudioCyanSoft,
    tertiary = StudioAmber,
    onTertiary = Color(0xFF211402),
    tertiaryContainer = StudioAmberDark,
    onTertiaryContainer = StudioAmberSoft,
    background = ObsidianBg,
    onBackground = CrispLightText,
    surface = ObsidianSurface,
    onSurface = CrispLightText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    outline = StudioOutline,
    outlineVariant = Color(0xFF1F2739),
    error = StudioError,
    onError = Color(0xFF1B0207),
)

private val StudioLightColorScheme = lightColorScheme(
    primary = DeepCoral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD1),
    onPrimaryContainer = Color(0xFF3E0A00),
    secondary = DeepCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F1FF),
    onSecondaryContainer = Color(0xFF001E2E),
    tertiary = DeepAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF381A00),
    background = LightStudioBg,
    onBackground = DeepInk,
    surface = LightStudioSurface,
    onSurface = DeepInk,
    surfaceVariant = LightStudioSurfaceVariant,
    onSurfaceVariant = MutedInk,
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
)

val ScriptReelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ScriptReelTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ScriptReelTypography,
        shapes = ScriptReelShapes,
        content = content,
    )
}
