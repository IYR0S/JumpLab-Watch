package com.jumplab.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import com.jumplab.dsp.LoadZone

/**
 * High-contrast outdoor-sunlight AMOLED color system for Galaxy Watch 7.
 * Pure `#000000` black background maximizes outdoor contrast ratio (>18:1) and saves battery.
 */
object JumpLabPalette {
    val PureBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF14161A)
    val SurfaceElevated = Color(0xFF1F2329)
    val CourtOrange = Color(0xFFFF7A00)
    val CourtOrangeBright = Color(0xFFFF9E40)
    val PrCyan = Color(0xFF00E5FF)
    val CrispWhite = Color(0xFFFFFFFF)
    val MutedSilver = Color(0xFFB0B8C4)
    val DimGrey = Color(0xFF5C6470)

    val ZoneGreen = Color(0xFF00E676)
    val ZoneYellow = Color(0xFFFFD600)
    val ZoneRed = Color(0xFFFF1744)
}

fun LoadZone.toColor(): Color = when (this) {
    LoadZone.GREEN -> JumpLabPalette.ZoneGreen
    LoadZone.YELLOW -> JumpLabPalette.ZoneYellow
    LoadZone.RED -> JumpLabPalette.ZoneRed
}

private val WearDarkColors = Colors(
    primary = JumpLabPalette.CourtOrange,
    primaryVariant = JumpLabPalette.CourtOrangeBright,
    secondary = JumpLabPalette.PrCyan,
    secondaryVariant = JumpLabPalette.ZoneGreen,
    background = JumpLabPalette.PureBlack,
    surface = JumpLabPalette.SurfaceDark,
    error = JumpLabPalette.ZoneRed,
    onPrimary = JumpLabPalette.PureBlack,
    onSecondary = JumpLabPalette.PureBlack,
    onBackground = JumpLabPalette.CrispWhite,
    onSurface = JumpLabPalette.CrispWhite,
    onSurfaceVariant = JumpLabPalette.MutedSilver,
    onError = JumpLabPalette.CrispWhite,
)

@Composable
fun JumpLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = WearDarkColors,
        content = content,
    )
}
