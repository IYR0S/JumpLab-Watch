package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Text
import com.jumplab.dsp.CoachingCue
import com.jumplab.dsp.JumpCoach
import com.jumplab.dsp.TipCategory
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette

/**
 * Rotary-scrollable Jump Technique & Momentum Coaching screen.
 * Displays a personalized cue derived from the user's latest session followed by curated
 * biomechanical technique cards (penultimate step momentum, arm-swing drive, triple extension,
 * asphalt landing absorption, and rest intervals).
 */
@Composable
fun CoachTipsScreen(
    personalizedCue: CoachingCue,
    library: List<CoachingCue> = JumpCoach.techniqueLibrary,
) {
    RotaryWatchListScaffold {
        item {
            Text(
                text = "COACH TIPS",
                color = JumpLabPalette.CourtOrange,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }

        item {
            CoachTipCard(
                cue = personalizedCue,
                badgeOverride = "FOR YOU • ${personalizedCue.category.label}",
                background = if (personalizedCue.isWarning) Color(0xFF2B1216) else Color(0xFF0C222B),
                accentColor = if (personalizedCue.isWarning) JumpLabPalette.ZoneYellow else JumpLabPalette.PrCyan,
            )
        }

        items(library, key = { "${it.category.name}_${it.title}" }) { cue ->
            CoachTipCard(
                cue = cue,
                badgeOverride = cue.category.label,
                background = JumpLabPalette.SurfaceDark,
                accentColor = cue.category.accentColor(),
            )
        }
    }
}

@Composable
private fun CoachTipCard(
    cue: CoachingCue,
    badgeOverride: String,
    background: Color,
    accentColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = badgeOverride,
            color = accentColor,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
        Text(
            text = cue.title,
            color = JumpLabPalette.CrispWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            maxLines = 2,
        )
        Text(
            text = cue.detail,
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            lineHeight = 13.sp,
        )
    }
}

private fun TipCategory.accentColor(): Color = when (this) {
    TipCategory.MOMENTUM -> JumpLabPalette.CourtOrange
    TipCategory.ARM_SWING -> JumpLabPalette.PrCyan
    TipCategory.TAKEOFF -> JumpLabPalette.ZoneGreen
    TipCategory.LANDING -> JumpLabPalette.ZoneYellow
    TipCategory.RECOVERY -> JumpLabPalette.CourtOrangeBright
}
