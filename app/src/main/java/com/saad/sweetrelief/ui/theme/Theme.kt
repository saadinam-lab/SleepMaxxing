package com.saad.sweetrelief.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SleepMaxxingDarkColorScheme = darkColorScheme(
    primary = JddGold,
    onPrimary = ObsidianBg,
    primaryContainer = JddGoldTint,
    onPrimaryContainer = JddGoldBright,
    secondary = JddGoldBright,
    onSecondary = ObsidianBg,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = InkPrimary,
    tertiary = JddGoldDeep,
    onTertiary = InkPrimary,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = CharcoalSurface,
    onSurface = InkPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = InkSecondary,
    outline = HairlineDivider,
    error = JddCrimson,
    onError = InkPrimary
)

@Composable
fun SleepMaxxingTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SleepMaxxingDarkColorScheme,
        typography = SleepMaxxingTypography,
        content = content
    )
}
