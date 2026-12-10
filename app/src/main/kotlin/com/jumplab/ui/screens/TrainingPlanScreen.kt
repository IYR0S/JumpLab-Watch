package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Text
import com.jumplab.dsp.ScienceProgram
import com.jumplab.dsp.ScienceTrainingPrograms
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette

/**
 * Science-Based 3-Day Vertical Jump Fitness Program picker (Espresso on Cream, Hebrew RTL).
 * Structured around 48h CNS & tendon recovery:
 * - Day 1: Power & SSC Plyometrics
 * - Day 2: Lower-Body Force & Eccentric Achilles Armor
 * - Day 3: Approach Speed & Single-Leg Stiffness
 */
@Composable
fun TrainingPlanScreen(
    onStartProgram: (String) -> Unit,
) {
    RotaryWatchListScaffold {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "תוכנית כושר מדעית",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(
                    text = "3 אימונים בשבוע • 48 ש׳ התאוששות",
                    color = JumpLabPalette.MutedSilver,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        items(ScienceTrainingPrograms.weeklyPrograms, key = { it.id }) { program ->
            ScienceProgramCard(
                program = program,
                onClick = { onStartProgram(program.id) },
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(JumpLabPalette.SurfaceLow)
                    .border(1.dp, JumpLabPalette.OutlineVariant, RoundedCornerShape(18.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "עקרון מדעי (1.73 מ׳ / 59 ק״ג)",
                    color = JumpLabPalette.PrCyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "יחס כוח-למשקל גבוה + מנוחת 75-90 שנ׳ בין סטים + שריון גידים לאספלט.",
                    color = JumpLabPalette.MutedSilver,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun ScienceProgramCard(
    program: ScienceProgram,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(JumpLabPalette.SurfaceDark)
            .border(1.dp, JumpLabPalette.OutlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(JumpLabPalette.CourtOrange)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = program.dayBadge,
                    color = JumpLabPalette.OnAccent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }
            Text(
                text = "${program.durationMin} דק׳ • התחל ▶",
                color = JumpLabPalette.PrCyan,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }

        Text(
            text = program.title,
            color = JumpLabPalette.CrispWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = program.subtitle,
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = program.scienceBasis,
            color = JumpLabPalette.DimGrey,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
