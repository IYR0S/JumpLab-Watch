package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.jumplab.dsp.ReachMilestones
import com.jumplab.dsp.TrainingMode
import com.jumplab.sensor.SessionRunState
import com.jumplab.sensor.shortLabel
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette
import java.util.Locale

/**
 * Material 3 Expressive Home screen in Hebrew (RTL) with Espresso Brown on Warm Oat Cream.
 */
@Composable
fun HomeScreen(
    allTimeBestCm: Float,
    targetDunkCm: Float,
    activeRunState: SessionRunState,
    activeMode: TrainingMode,
    onStartMode: (TrainingMode) -> Unit,
    onResumeActive: () -> Unit,
    onOpenGuided: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCoachTips: () -> Unit,
    onOpenCalibrate: () -> Unit,
) {
    val reach = ReachMilestones.evaluate(allTimeBestCm)

    RotaryWatchListScaffold {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "ג׳אמפ-לאב",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                // Material 3 Tonal Status Pill
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(JumpLabPalette.SurfaceDark)
                        .border(1.dp, JumpLabPalette.OutlineVariant, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    val badgeText = if (allTimeBestCm > 0f) {
                        String.format(Locale.US, "שיא %.1f ס\"מ • %s", allTimeBestCm, reach.nextMilestoneSummary())
                    } else {
                        String.format(Locale.US, "גובה 1.73 • יעד %.0f ס\"מ", targetDunkCm)
                    }
                    Text(
                        text = badgeText,
                        color = JumpLabPalette.PrCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (activeRunState != SessionRunState.IDLE) {
            item {
                M3ModeCard(
                    title = "פעיל • ${activeMode.shortLabel()}",
                    subtitle = if (activeRunState == SessionRunState.PAUSED) "לחץ להמשך" else "מקליט 200Hz",
                    containerColor = JumpLabPalette.ZoneGreen,
                    titleColor = JumpLabPalette.OnAccent,
                    subtitleColor = JumpLabPalette.OnAccent.copy(alpha = 0.85f),
                    filled = true,
                    onClick = onResumeActive,
                )
            }
        }

        // Primary Filled M3 CTA: 4-Stage Guided Plyo Workout
        item {
            M3ModeCard(
                title = "אימון מודרך (4 שלבים)",
                subtitle = "חימום • טכניקה • פליאומטרי • קול",
                containerColor = JumpLabPalette.CourtOrange,
                titleColor = JumpLabPalette.OnAccent,
                subtitleColor = JumpLabPalette.OnAccent.copy(alpha = 0.85f),
                filled = true,
                onClick = onOpenGuided,
            )
        }

        item {
            M3ModeCard(
                title = "קפיצת CMJ",
                subtitle = "בדיקה נקייה • ידיים על מותניים",
                containerColor = JumpLabPalette.AccentTintCard,
                titleColor = JumpLabPalette.CourtOrange,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = { onStartMode(TrainingMode.CMJ_TEST) },
            )
        }

        // Filled Tonal M3 Cards with subtle 1dp OutlineVariant
        item {
            M3ModeCard(
                title = "דאנק / חופשי",
                subtitle = "ריצה ותנופת ידיים",
                containerColor = JumpLabPalette.AccentTintCard,
                titleColor = JumpLabPalette.CrispWhite,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = { onStartMode(TrainingMode.DUNK_FREE) },
            )
        }

        item {
            M3ModeCard(
                title = "היסטוריה ומרחק לסל",
                subtitle = "רשת • קרש • הטבעה (1.73 מ')",
                containerColor = JumpLabPalette.SurfaceDark,
                titleColor = JumpLabPalette.PrCyan,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = onOpenHistory,
            )
        }

        item {
            M3ModeCard(
                title = "טיפים לאימון",
                subtitle = "תנופה, הנפת ידיים וטכניקה",
                containerColor = JumpLabPalette.SurfaceDark,
                titleColor = JumpLabPalette.ZoneGreen,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = onOpenCoachTips,
            )
        }

        item {
            M3ModeCard(
                title = "תנועה צידית",
                subtitle = "חיתוכי הגנה וזריזות",
                containerColor = JumpLabPalette.SurfaceLow,
                titleColor = JumpLabPalette.CrispWhite,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = { onStartMode(TrainingMode.LATERAL) },
            )
        }

        item {
            M3ModeCard(
                title = "הקלטת 200Hz",
                subtitle = "שמירת CSV גולמי לכיול",
                containerColor = JumpLabPalette.SurfaceLow,
                titleColor = JumpLabPalette.ZoneYellow,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = { onStartMode(TrainingMode.RAW_LOGGER) },
            )
        }

        item {
            M3ModeCard(
                title = "כיול והגדרות",
                subtitle = "פקטורים וייצוא CSV",
                containerColor = JumpLabPalette.SurfaceLow,
                titleColor = JumpLabPalette.MutedSilver,
                subtitleColor = JumpLabPalette.DimGrey,
                onClick = onOpenCalibrate,
            )
        }
    }
}

@Composable
private fun M3ModeCard(
    title: String,
    subtitle: String,
    containerColor: Color,
    titleColor: Color,
    subtitleColor: Color,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    Chip(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = shape,
        border = if (filled) {
            ChipDefaults.chipBorder()
        } else {
            ChipDefaults.outlinedChipBorder(
                borderColor = JumpLabPalette.OutlineVariant,
                borderWidth = 1.dp,
            )
        },
        colors = ChipDefaults.chipColors(
            backgroundColor = containerColor,
            contentColor = titleColor,
        ),
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        secondaryLabel = {
            Text(
                text = subtitle,
                color = subtitleColor,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
