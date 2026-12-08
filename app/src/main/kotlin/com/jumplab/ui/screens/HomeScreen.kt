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
                    text = "ג׳אמפ-לאב",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                val prText = if (allTimeBestCm > 0f) {
                    String.format(Locale.US, "שיא %.1f / יעד %.0f ס\"מ", allTimeBestCm, targetDunkCm)
                } else {
                    String.format(Locale.US, "יעד דאנק %.0f ס\"מ", targetDunkCm)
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
                    title = "פעיל • ${activeMode.shortLabel()}",
                    subtitle = if (activeRunState == SessionRunState.PAUSED) "לחץ להמשך" else "מקליט 200Hz",
                    accent = JumpLabPalette.ZoneGreen,
                    background = JumpLabPalette.AccentTintCard,
                    onClick = onResumeActive,
                )
            }
        }

        item {
            ModeActionChip(
                title = "קפיצת CMJ",
                subtitle = "בדיקה נקייה • ידיים על מותניים",
                accent = JumpLabPalette.CourtOrange,
                onClick = { onStartMode(TrainingMode.CMJ_TEST) },
            )
        }

        item {
            ModeActionChip(
                title = "דאנק / חופשי",
                subtitle = "ריצה ותנופת ידיים",
                accent = JumpLabPalette.CourtOrangeBright,
                onClick = { onStartMode(TrainingMode.DUNK_FREE) },
            )
        }

        item {
            ModeActionChip(
                title = "תנועה צידית",
                subtitle = "חיתוכי הגנה וזריזות",
                accent = JumpLabPalette.PrCyan,
                onClick = { onStartMode(TrainingMode.LATERAL) },
            )
        }

        item {
            ModeActionChip(
                title = "הקלטת 200Hz",
                subtitle = "שמירת CSV גולמי לכיול",
                accent = JumpLabPalette.ZoneYellow,
                onClick = { onStartMode(TrainingMode.RAW_LOGGER) },
            )
        }

        item {
            ModeActionChip(
                title = "טיפים לאימון",
                subtitle = "תנופה, הנפת ידיים וטכניקה",
                accent = JumpLabPalette.ZoneGreen,
                onClick = onOpenCoachTips,
            )
        }

        item {
            ModeActionChip(
                title = "היסטוריה ושיאים",
                subtitle = "אימונים והתקדמות לדאנק",
                accent = JumpLabPalette.CrispWhite,
                onClick = onOpenHistory,
            )
        }

        item {
            ModeActionChip(
                title = "כיול והגדרות",
                subtitle = "פקטורים וייצוא CSV",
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
