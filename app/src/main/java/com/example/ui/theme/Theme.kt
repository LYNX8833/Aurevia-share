package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
    primaryContainer = ColorTokens.LightPrimaryContainer,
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
    outlineVariant = ColorTokens.LightOutlineVariant,
    error = AureviaError,
    onError = AureviaWhite
)

private object ColorTokens {
    val LightPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFD6E6FF)
    val LightOutlineVariant = androidx.compose.ui.graphics.Color(0xFFE2E8F0)
}

// Sharp, architectural corners — avoiding excessive rounded generic cards
val AureviaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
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
