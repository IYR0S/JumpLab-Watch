package com.jumplab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.jumplab.dsp.TrainingMode
import com.jumplab.sensor.SessionRunState
import com.jumplab.sensor.shortLabel
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette
import java.util.Locale

@Composable
fun HomeScreen(
    allTimeBestCm: Float,
    targetDunkCm: Float,
    activeRunState: SessionRunState,
    activeMode: TrainingMode,
    onStartMode: (TrainingMode) -> Unit,
    onResumeActive: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCoachTips: () -> Unit,
    onOpenCalibrate: () -> Unit,
) {
    RotaryWatchListScaffold {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "JUMPLAB",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    maxLines = 1,
                )
                val prText = if (allTimeBestCm > 0f) {
                    String.format(Locale.US, "PR %.1f / %.0f cm", allTimeBestCm, targetDunkCm)
                } else {
                    String.format(Locale.US, "GOAL %.0f cm", targetDunkCm)
                }
                Text(
                    text = prText,
                    color = JumpLabPalette.PrCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        if (activeRunState != SessionRunState.IDLE) {
            item {
                ModeActionChip(
                    title = "LIVE • ${activeMode.shortLabel()}",
                    subtitle = if (activeRunState == SessionRunState.PAUSED) "Tap to resume" else "Recording 200Hz",
                    accent = JumpLabPalette.ZoneGreen,
                    background = Color(0xFF0B2B1A),
                    onClick = onResumeActive,
                )
            }
        }

        item {
            ModeActionChip(
                title = "CMJ TEST",
                subtitle = "Strict hands-on-hips",
                accent = JumpLabPalette.CourtOrange,
                onClick = { onStartMode(TrainingMode.CMJ_TEST) },
            )
        }

        item {
            ModeActionChip(
                title = "DUNK / FREE",
                subtitle = "Approach + arm swing",
                accent = JumpLabPalette.CourtOrangeBright,
                onClick = { onStartMode(TrainingMode.DUNK_FREE) },
            )
        }

        item {
            ModeActionChip(
                title = "LATERAL",
                subtitle = "Perimeter COD cuts",
                accent = JumpLabPalette.PrCyan,
                onClick = { onStartMode(TrainingMode.LATERAL) },
            )
        }

        item {
            ModeActionChip(
                title = "RAW LOGGER",
                subtitle = "200Hz CSV capture",
                accent = JumpLabPalette.ZoneYellow,
                onClick = { onStartMode(TrainingMode.RAW_LOGGER) },
            )
        }

        item {
            ModeActionChip(
                title = "COACH TIPS",
                subtitle = "Momentum & arm swing",
                accent = JumpLabPalette.ZoneGreen,
                onClick = onOpenCoachTips,
            )
        }

        item {
            ModeActionChip(
                title = "HISTORY & PR",
                subtitle = "Sessions & dunk bar",
                accent = JumpLabPalette.CrispWhite,
                onClick = onOpenHistory,
            )
        }

        item {
            ModeActionChip(
                title = "CALIBRATE",
                subtitle = "Factors & CSV export",
                accent = JumpLabPalette.MutedSilver,
                onClick = onOpenCalibrate,
            )
        }
    }
}

@Composable
private fun ModeActionChip(
    title: String,
    subtitle: String,
    accent: Color,
    background: Color = JumpLabPalette.SurfaceDark,
    onClick: () -> Unit,
) {
    Chip(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ChipDefaults.chipColors(
            backgroundColor = background,
            contentColor = JumpLabPalette.CrispWhite,
        ),
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = title,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        secondaryLabel = {
            Text(
                text = subtitle,
                color = JumpLabPalette.MutedSilver,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
