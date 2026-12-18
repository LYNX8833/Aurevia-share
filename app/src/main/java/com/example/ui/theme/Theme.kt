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
import com.example.domain.model.AppearanceMode

private val AureviaDarkColorScheme = darkColorScheme(
    primary = AureviaElectricBlue,
    onPrimary = AureviaWhite,
    primaryContainer = AureviaElectricBlueMuted,
    onPrimaryContainer = AureviaElectricBlueBright,
    secondary = AureviaElectricBlueBright,
    onSecondary = AureviaBlack,
    secondaryContainer = AureviaNavyElevated,
    onSecondaryContainer = AureviaWhite,
    tertiary = AureviaSuccess,
    onTertiary = AureviaBlack,
    background = AureviaDeepNavy,
    onBackground = AureviaWhite,
    surface = AureviaNavySurface,
    onSurface = AureviaWhite,
    surfaceVariant = AureviaNavyContainer,
    onSurfaceVariant = AureviaSlateMuted,
    outline = AureviaBorderDark,
    outlineVariant = AureviaGraphite,
    error = AureviaError,
    onError = AureviaWhite
)

private val AureviaLightColorScheme = lightColorScheme(
    primary = AureviaElectricBlueDeep,
    onPrimary = AureviaWhite,
    primaryContainer = Color(0xFFD8E7FF),
    onPrimaryContainer = AureviaDeepNavy,
    secondary = AureviaElectricBlue,
    onSecondary = AureviaWhite,
    secondaryContainer = AureviaIceContainer,
    onSecondaryContainer = AureviaDeepNavy,
    tertiary = AureviaSuccess,
    onTertiary = AureviaWhite,
    background = AureviaIceBackground,
    onBackground = AureviaBlack,
    surface = AureviaIceSurface,
    onSurface = AureviaBlack,
    surfaceVariant = AureviaIceContainer,
    onSurfaceVariant = AureviaGraphiteLight,
    outline = AureviaBorderLight,
    outlineVariant = Color(0xFFE2E8F0),
    error = AureviaError,
    onError = AureviaWhite
)

val AureviaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AureviaShareTheme(
    appearanceMode: AppearanceMode = AppearanceMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearanceMode) {
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) AureviaDarkColorScheme else AureviaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AureviaTypography,
        shapes = AureviaShapes,
        content = content
    )
}
