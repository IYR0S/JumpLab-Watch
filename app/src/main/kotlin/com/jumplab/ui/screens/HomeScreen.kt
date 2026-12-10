package com.jumplab.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

private enum class WorkoutIconGlyph {
    CMJ_JUMP,
    DUNK_RIM,
    GUIDED_PLYO,
    FITNESS_PLAN,
    LATERAL_CUT,
    RAW_WAVE,
}

/**
 * Samsung Health-style Exercise Picker layout on Galaxy Watch 7 (2-column circular icon grid +
 * rounded pill utility tiles), styled in our Warm Oat Cream & Espresso Brown palette (Hebrew RTL).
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
    onOpenTrainingPlan: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCoachTips: () -> Unit,
    onOpenCalibrate: () -> Unit,
) {
    val reach = ReachMilestones.evaluate(allTimeBestCm)

    RotaryWatchListScaffold {
        // --- Samsung Health-style Compact Header + Reach Pill ---
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "אימונים",
                    color = JumpLabPalette.CrispWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(JumpLabPalette.SurfaceDark)
                        .border(1.dp, JumpLabPalette.OutlineVariant, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    val badgeText = if (allTimeBestCm > 0f) {
                        String.format(Locale.US, "שיא %.1f ס\"מ • %s", allTimeBestCm, reach.nextMilestoneSummary())
                    } else {
                        String.format(Locale.US, "1.73 מ׳ • יעד %.0f ס\"מ", targetDunkCm)
                    }
                    Text(
                        text = badgeText,
                        color = JumpLabPalette.PrCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (activeRunState != SessionRunState.IDLE) {
            item {
                UtilityPillCard(
                    title = "חזור לאימון • ${activeMode.shortLabel()}",
                    subtitle = if (activeRunState == SessionRunState.PAUSED) "מושהה" else "מקליט 200Hz",
                    containerColor = JumpLabPalette.ZoneGreen,
                    titleColor = JumpLabPalette.OnAccent,
                    subtitleColor = JumpLabPalette.OnAccent.copy(alpha = 0.85f),
                    filled = true,
                    onClick = onResumeActive,
                )
            }
        }

        // --- Row 1: Primary Jump Modes (Samsung Health Circular Icon Tiles) ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SamsungHealthWorkoutTile(
                    label = "דאנק / חופשי",
                    glyph = WorkoutIconGlyph.DUNK_RIM,
                    circleColor = JumpLabPalette.CourtOrange,
                    iconColor = JumpLabPalette.OnAccent,
                    filled = true,
                    onClick = { onStartMode(TrainingMode.DUNK_FREE) },
                )
                SamsungHealthWorkoutTile(
                    label = "קפיצת CMJ",
                    glyph = WorkoutIconGlyph.CMJ_JUMP,
                    circleColor = JumpLabPalette.PrCyan,
                    iconColor = JumpLabPalette.OnAccent,
                    filled = true,
                    onClick = { onStartMode(TrainingMode.CMJ_TEST) },
                )
            }
        }

        // --- Row 2: Science Fitness Routine + 4-Stage Guided Plyo ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SamsungHealthWorkoutTile(
                    label = "שגרת כושר",
                    glyph = WorkoutIconGlyph.FITNESS_PLAN,
                    circleColor = JumpLabPalette.AccentTintCard,
                    iconColor = JumpLabPalette.CourtOrange,
                    filled = false,
                    onClick = onOpenTrainingPlan,
                )
                SamsungHealthWorkoutTile(
                    label = "אימון מודרך",
                    glyph = WorkoutIconGlyph.GUIDED_PLYO,
                    circleColor = JumpLabPalette.AccentTintCard,
                    iconColor = JumpLabPalette.ZoneGreen,
                    filled = false,
                    onClick = onOpenGuided,
                )
            }
        }

        // --- Row 3: Lateral Defense Agility + 200Hz Raw Logger ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                SamsungHealthWorkoutTile(
                    label = "תנועה צידית",
                    glyph = WorkoutIconGlyph.LATERAL_CUT,
                    circleColor = JumpLabPalette.SurfaceDark,
                    iconColor = JumpLabPalette.CrispWhite,
                    filled = false,
                    onClick = { onStartMode(TrainingMode.LATERAL) },
                )
                SamsungHealthWorkoutTile(
                    label = "הקלטת 200Hz",
                    glyph = WorkoutIconGlyph.RAW_WAVE,
                    circleColor = JumpLabPalette.SurfaceDark,
                    iconColor = JumpLabPalette.ZoneYellow,
                    filled = false,
                    onClick = { onStartMode(TrainingMode.RAW_LOGGER) },
                )
            }
        }

        // --- Bottom Utility Pills (History, Coach Tips, Calibrate) ---
        item {
            UtilityPillCard(
                title = "היסטוריה ומרחק לסל",
                subtitle = "שיאים לפי סוג • יעילות הרצה",
                containerColor = JumpLabPalette.SurfaceDark,
                titleColor = JumpLabPalette.PrCyan,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = onOpenHistory,
            )
        }

        item {
            UtilityPillCard(
                title = "טיפים ואנימציות",
                subtitle = "תנופה, הנפת ידיים ונחיתה",
                containerColor = JumpLabPalette.SurfaceDark,
                titleColor = JumpLabPalette.ZoneGreen,
                subtitleColor = JumpLabPalette.MutedSilver,
                onClick = onOpenCoachTips,
            )
        }

        item {
            UtilityPillCard(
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

/**
 * Samsung Health-inspired circular exercise tile: large round icon button + crisp label below.
 */
@Composable
private fun SamsungHealthWorkoutTile(
    label: String,
    glyph: WorkoutIconGlyph,
    circleColor: Color,
    iconColor: Color,
    filled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(circleColor)
                .then(
                    if (filled) Modifier else Modifier.border(1.2.dp, JumpLabPalette.OutlineVariant, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(28.dp)) {
                drawWorkoutGlyph(glyph, iconColor)
            }
        }
        Text(
            text = label,
            color = JumpLabPalette.CrispWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun DrawScope.drawWorkoutGlyph(glyph: WorkoutIconGlyph, color: Color) {
    val stroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val w = size.width
    val h = size.height
    when (glyph) {
        WorkoutIconGlyph.CMJ_JUMP -> {
            // Double upward jump chevron + ground line
            val p1 = Path().apply {
                moveTo(w * 0.22f, h * 0.45f)
                lineTo(w * 0.50f, h * 0.16f)
                lineTo(w * 0.78f, h * 0.45f)
            }
            val p2 = Path().apply {
                moveTo(w * 0.28f, h * 0.68f)
                lineTo(w * 0.50f, h * 0.44f)
                lineTo(w * 0.72f, h * 0.68f)
            }
            drawPath(p1, color, style = stroke)
            drawPath(p2, color, style = stroke)
            drawLine(color, Offset(w * 0.25f, h * 0.86f), Offset(w * 0.75f, h * 0.86f), strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
        }
        WorkoutIconGlyph.DUNK_RIM -> {
            // Basketball + rim & net
            drawCircle(color, radius = w * 0.20f, center = Offset(w * 0.50f, h * 0.25f), style = stroke)
            drawLine(color, Offset(w * 0.18f, h * 0.56f), Offset(w * 0.82f, h * 0.56f), strokeWidth = 2.8.dp.toPx(), cap = StrokeCap.Round)
            val net = Path().apply {
                moveTo(w * 0.26f, h * 0.58f)
                lineTo(w * 0.36f, h * 0.86f)
                lineTo(w * 0.64f, h * 0.86f)
                lineTo(w * 0.74f, h * 0.58f)
            }
            drawPath(net, color, style = stroke)
        }
        WorkoutIconGlyph.GUIDED_PLYO -> {
            // Lightning bolt (explosive plyo power)
            val bolt = Path().apply {
                moveTo(w * 0.56f, h * 0.10f)
                lineTo(w * 0.24f, h * 0.54f)
                lineTo(w * 0.50f, h * 0.54f)
                lineTo(w * 0.44f, h * 0.90f)
                lineTo(w * 0.76f, h * 0.44f)
                lineTo(w * 0.50f, h * 0.44f)
                close()
            }
            drawPath(bolt, color, style = stroke)
        }
        WorkoutIconGlyph.FITNESS_PLAN -> {
            // Dumbbell (science strength & tendon routine)
            drawLine(color, Offset(w * 0.26f, h * 0.50f), Offset(w * 0.74f, h * 0.50f), strokeWidth = 2.8.dp.toPx(), cap = StrokeCap.Round)
            drawRoundRect(color, Offset(w * 0.12f, h * 0.28f), Size(w * 0.14f, h * 0.44f), style = stroke)
            drawRoundRect(color, Offset(w * 0.74f, h * 0.28f), Size(w * 0.14f, h * 0.44f), style = stroke)
        }
        WorkoutIconGlyph.LATERAL_CUT -> {
            // Opposing horizontal agility arrows
            drawLine(color, Offset(w * 0.18f, h * 0.36f), Offset(w * 0.82f, h * 0.36f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
            val rightHead = Path().apply {
                moveTo(w * 0.66f, h * 0.22f)
                lineTo(w * 0.82f, h * 0.36f)
                lineTo(w * 0.66f, h * 0.50f)
            }
            drawPath(rightHead, color, style = stroke)
            drawLine(color, Offset(w * 0.82f, h * 0.66f), Offset(w * 0.18f, h * 0.66f), strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
            val leftHead = Path().apply {
                moveTo(w * 0.34f, h * 0.52f)
                lineTo(w * 0.18f, h * 0.66f)
                lineTo(w * 0.34f, h * 0.80f)
            }
            drawPath(leftHead, color, style = stroke)
        }
        WorkoutIconGlyph.RAW_WAVE -> {
            // 200Hz IMU waveform trace
            val wave = Path().apply {
                moveTo(w * 0.10f, h * 0.54f)
                lineTo(w * 0.28f, h * 0.54f)
                lineTo(w * 0.40f, h * 0.20f)
                lineTo(w * 0.56f, h * 0.82f)
                lineTo(w * 0.70f, h * 0.40f)
                lineTo(w * 0.90f, h * 0.54f)
            }
            drawPath(wave, color, style = stroke)
        }
    }
}

@Composable
private fun UtilityPillCard(
    title: String,
    subtitle: String,
    containerColor: Color,
    titleColor: Color,
    subtitleColor: Color,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    Chip(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(24.dp),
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
            Text(
                text = title,
                color = titleColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
