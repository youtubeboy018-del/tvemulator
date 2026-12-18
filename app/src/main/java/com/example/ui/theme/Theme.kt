package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FireKeyDarkColorScheme = darkColorScheme(
    primary = BlazeOrange,
    onPrimary = TextPrimary,
    primaryContainer = BlazeOrangeContainer,
    onPrimaryContainer = BlazeOrangeGlow,
    secondary = ElectricCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = EmeraldActive,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldActive,
    error = CrimsonAlert,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonAlert,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = GunmetalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = GunmetalElevated,
    outline = HairlineBorder,
    outlineVariant = TextMuted
)

val FireKeyShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun FireKeyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FireKeyDarkColorScheme,
        typography = FireKeyTypography,
        shapes = FireKeyShapes,
        content = content
    )
}
