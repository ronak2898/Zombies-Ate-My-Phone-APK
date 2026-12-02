package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZampDarkColorScheme = darkColorScheme(
    primary = NeonMagenta,
    onPrimary = LilacInk,
    primaryContainer = NeonMagentaContainer,
    onPrimaryContainer = LilacInk,
    secondary = ToxicSlimeGreen,
    onSecondary = InkBlack,
    secondaryContainer = ToxicSlimeContainer,
    onSecondaryContainer = LilacInk,
    tertiary = BossArcanePurple,
    onTertiary = LilacInk,
    tertiaryContainer = BossArcaneContainer,
    onTertiaryContainer = LilacInk,
    background = DeepNightCanvas,
    onBackground = LilacInk,
    surface = ComicPanelViolet,
    onSurface = LilacInk,
    surfaceVariant = ElevatedCardViolet,
    onSurfaceVariant = MutedLilac,
    outline = ComicBorderPurple,
    error = DangerRed,
    onError = LilacInk
)

val ZampShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ZampTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZampDarkColorScheme,
        typography = ZampTypography,
        shapes = ZampShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    ZampTheme(content = content)
}
