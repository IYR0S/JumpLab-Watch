package com.jumplab.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import com.jumplab.dsp.LoadZone

/**
 * Warm **Espresso & Oat Cream** UI palette (WCAG AAA ~15:1 contrast):
 * - Canvas: Warm Oat Cream (`#FAF3E0`) — soft, glare-free outdoor cream background
 * - Cards: Soft Travertine (`#EFE4CE`) & Latte (`#E3D4B9`)
 * - Text & Numbers: Deep Espresso Brown (`#2B1D0C`) & Roasted Mocha (`#6B4C35`)
 * - Accents: Saddle Caramel (`#8B4513`) & Burnt Terracotta (`#B84A27`)
 */
object JumpLabPalette {
    // Background & Surfaces (Warm Cream Material 3 tonal ladder)
    val PureBlack = Color(0xFFFAF3E0)         // surface / Warm Oat Cream canvas
    val SurfaceLow = Color(0xFFF4EBD7)        // surfaceContainerLow
    val SurfaceDark = Color(0xFFEFE4CE)       // surfaceContainer (Soft Travertine)
    val SurfaceElevated = Color(0xFFE3D4B9)   // surfaceContainerHigh (Warm Latte)
    val OutlineVariant = Color(0xFFD6C3A5)    // M3 subtle 1dp card outline
    val AccentTintCard = Color(0xFFEADBC2)    // M3 secondaryContainer highlight
    val WarningTintCard = Color(0xFFF3DDD6)   // M3 errorContainer tint

    // Text & Browns (Espresso & Mocha family)
    val CrispWhite = Color(0xFF2B1D0C)        // Deep Espresso Brown primary text
    val MutedSilver = Color(0xFF6B4C35)       // Roasted Mocha secondary text
    val DimGrey = Color(0xFF8C6D53)           // Warm Taupe subtle labels

    // Accents
    val CourtOrange = Color(0xFF7A3E12)       // Rich Chestnut / Saddle Brown primary
    val CourtOrangeBright = Color(0xFF9C5221) // Warm Caramel Brown
    val PrCyan = Color(0xFFB84A27)            // Burnt Terracotta PR highlight
    val OnAccent = Color(0xFFFAF3E0)          // Cream text on dark brown buttons

    // Load Zones tuned for high readability on Warm Cream
    val ZoneGreen = Color(0xFF2E6F40)         // Deep Forest Sage
    val ZoneYellow = Color(0xFFB86B00)        // Warm Ochre Amber
    val ZoneRed = Color(0xFFB71C1C)           // Deep Terracotta Crimson
}

fun LoadZone.toColor(): Color = when (this) {
    LoadZone.GREEN -> JumpLabPalette.ZoneGreen
    LoadZone.YELLOW -> JumpLabPalette.ZoneYellow
    LoadZone.RED -> JumpLabPalette.ZoneRed
}

private val EspressoCreamColors = Colors(
    primary = JumpLabPalette.CourtOrange,
    primaryVariant = JumpLabPalette.CourtOrangeBright,
    secondary = JumpLabPalette.PrCyan,
    secondaryVariant = JumpLabPalette.ZoneGreen,
    background = JumpLabPalette.PureBlack,
    surface = JumpLabPalette.SurfaceDark,
    error = JumpLabPalette.ZoneRed,
    onPrimary = JumpLabPalette.OnAccent,
    onSecondary = JumpLabPalette.OnAccent,
    onBackground = JumpLabPalette.CrispWhite,
    onSurface = JumpLabPalette.CrispWhite,
    onSurfaceVariant = JumpLabPalette.MutedSilver,
    onError = JumpLabPalette.OnAccent,
)

@Composable
fun JumpLabTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colors = EspressoCreamColors,
            content = content,
        )
    }
}
