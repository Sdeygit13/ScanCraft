package com.suvam.scancraft.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Saffron,
    onPrimary = Color(0xFF1F1200),
    primaryContainer = SaffronContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = IndiaGreen,
    onSecondary = PureWhite,
    secondaryContainer = IndiaGreenContainer,
    onSecondaryContainer = OnIndiaGreenContainer,
    tertiary = NavyBlue,
    onTertiary = PureWhite,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = PureWhite,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF4B5565),
    outline = LightOutline
)

private val DarkColors = darkColorScheme(
    primary = Saffron,
    onPrimary = Color(0xFF281700),
    primaryContainer = Color(0xFF533000),
    onPrimaryContainer = Color(0xFFFFDDBA),
    secondary = Color(0xFF4CC940),
    onSecondary = Color(0xFF042600),
    secondaryContainer = Color(0xFF153D12),
    onSecondaryContainer = Color(0xFFCFF5CA),
    tertiary = Color(0xFF9EA8FF),
    onTertiary = Color(0xFF050B5E),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB4BDCB),
    outline = DarkOutline
)

@Composable
fun ScanCraftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ScanCraftTypography,
        content = content
    )
}
