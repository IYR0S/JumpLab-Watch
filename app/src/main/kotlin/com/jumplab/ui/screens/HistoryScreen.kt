package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.jumplab.data.JumpEventEntity
import com.jumplab.data.SessionWithJumps
import com.jumplab.data.WorkoutSessionEntity
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    allTimeBestCm: Float,
    targetDunkCm: Float,
    totalLifetimeJumps: Int,
    standingBestCm: Float = 0f,
    oneFootBestCm: Float = 0f,
    twoFootBestCm: Float = 0f,
    weeklyAsphaltLoad: Float = 0f,
    weeklyJumpCount: Int = 0,
    sessions: List<WorkoutSessionEntity>,
    statusMessage: String?,
    onSelectSession: (Long) -> Unit,
    onExportAll: () -> Unit,
) {
    RotaryWatchListScaffold {
        item {
            Text(
                text = "היסטוריה ומרחק לסל",
                color = JumpLabPalette.CourtOrange,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }

        // Material 3 Hoop Reach Milestones Card (1.73m Barefoot -> 223cm Standing Reach)
        item {
            val reach = com.jumplab.dsp.ReachMilestones.evaluate(allTimeBestCm)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(JumpLabPalette.SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = String.format(Locale.US, "שיא %.1f ס\"מ", allTimeBestCm),
                        style = TextStyle(
                            color = JumpLabPalette.PrCyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = "הושטה 223 ס\"מ",
                        color = JumpLabPalette.MutedSilver,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                ReachMilestoneRow(
                    label = "מגע ברשת (262)",
                    gapCm = reach.netGapCm,
                    progress = reach.netProgress,
                    reached = reach.reachedNet,
                )
                ReachMilestoneRow(
                    label = "מגע בקרש (290)",
                    gapCm = reach.backboardGapCm,
                    progress = reach.backboardProgress,
                    reached = reach.reachedBackboard,
                )
                ReachMilestoneRow(
                    label = "טבעת / הטבעה",
                    gapCm = reach.dunkGapCm,
                    progress = reach.dunkProgress,
                    reached = reach.reachedDunk,
                )

                Text(
                    text = "$totalLifetimeJumps קפיצות • ${sessions.size} אימונים",
                    color = JumpLabPalette.DimGrey,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }

        // Category PRs (STANDING / ONE_FOOT / TWO_FOOT) + Approach Efficiency Score + 7-Day Asphalt Load
        item {
            val runningBest = maxOf(oneFootBestCm, twoFootBestCm)
            val eff = com.jumplab.dsp.JumpAnalytics.computeApproachEfficiency(standingBestCm, runningBest)
            val weeklyHigh = weeklyAsphaltLoad >= com.jumplab.dsp.JumpAnalytics.WEEKLY_LOAD_WARNING_THRESHOLD ||
                weeklyJumpCount >= com.jumplab.dsp.JumpAnalytics.WEEKLY_HIGH_INTENSITY_JUMPS_CAP

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (weeklyHigh) JumpLabPalette.WarningTintCard else JumpLabPalette.SurfaceDark)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "שיאים לפי סוג קפיצה",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = String.format(Locale.US, "מקום %.0f", standingBestCm),
                        color = JumpLabPalette.CrispWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = String.format(Locale.US, "2 רג' %.0f", twoFootBestCm),
                        color = JumpLabPalette.PrCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = String.format(Locale.US, "רגל 1 %.0f", oneFootBestCm),
                        color = JumpLabPalette.ZoneGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (eff != null) {
                    Text(
                        text = String.format(Locale.US, "יעילות הרצה: %+.0f%% (%s)", eff.efficiencyPct, eff.statusLabel),
                        color = if (eff.isLowEfficiency) JumpLabPalette.ZoneRed else JumpLabPalette.ZoneGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = if (weeklyHigh) {
                        "⚠ עומס שבועי גבוה ($weeklyJumpCount קפ') — שקול יום מנוחה"
                    } else {
                        String.format(Locale.US, "7 ימים: %d קפיצות • עומס %.0f", weeklyJumpCount, weeklyAsphaltLoad)
                    },
                    color = if (weeklyHigh) JumpLabPalette.ZoneRed else JumpLabPalette.MutedSilver,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        }

        if (statusMessage != null) {
            item {
                Text(
                    text = statusMessage,
                    color = JumpLabPalette.ZoneGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (sessions.isEmpty()) {
            item {
                Text(
                    text = "אין אימונים עדיין",
                    color = JumpLabPalette.MutedSilver,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                SessionRowChip(
                    session = session,
                    onClick = { onSelectSession(session.id) },
                )
            }

            item {
                Chip(
                    onClick = onExportAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    colors = ChipDefaults.chipColors(
                        backgroundColor = JumpLabPalette.CourtOrange,
                        contentColor = JumpLabPalette.OnAccent,
                    ),
                    label = {
                        Text(
                            text = "ייצא הכל CSV",
                            color = JumpLabPalette.OnAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun SessionRowChip(
    session: WorkoutSessionEntity,
    onClick: () -> Unit,
) {
    val dateLabel = formatCompactTimestamp(session.startTime)
    val headline = when (session.mode) {
        "LATERAL" -> String.format(Locale.US, "צידי • %d חיתוכים (%.1fG)", session.cutCount, session.bestCutPeakG)
        "RAW_LOGGER" -> "הקלטת 200Hz CSV"
        else -> {
            val tag = if (session.mode == "DUNK_FREE") "חופשי" else "CMJ"
            String.format(Locale.US, "%s • %.1f ס\"מ", tag, session.bestJumpCm)
        }
    }
    val subline = when (session.mode) {
        "LATERAL" -> "$dateLabel • פיצול ${session.avgCutSplitMs.toInt()}ms"
        "RAW_LOGGER" -> "$dateLabel • ${session.notes.ifBlank { "נשמר" }}"
        else -> String.format(
            Locale.US,
            "%s • %d קפ' • עומס %.0f",
            dateLabel,
            session.jumpCount,
            session.totalAsphaltLoad,
        )
    }

    Chip(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(22.dp),
        colors = ChipDefaults.chipColors(
            backgroundColor = JumpLabPalette.SurfaceDark,
            contentColor = JumpLabPalette.CrispWhite,
        ),
        label = {
            Text(
                text = headline,
                color = JumpLabPalette.CrispWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        secondaryLabel = {
            Text(
                text = subline,
                color = JumpLabPalette.MutedSilver,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/**
 * Per-session jump breakdown + One-Tap CSV/JSON offline export screen (Hebrew).
 */
@Composable
fun SessionDetailScreen(
    bundle: SessionWithJumps?,
    statusMessage: String?,
    onExportCsv: (Long) -> Unit,
) {
    RotaryWatchListScaffold {
        if (bundle == null) {
            item {
                Text(
                    text = "טוען...",
                    color = JumpLabPalette.MutedSilver,
                    fontSize = 13.sp,
                )
            }
            return@RotaryWatchListScaffold
        }

        val s = bundle.session
        val orderedJumps = bundle.jumps.sortedBy { it.timestampMs }
        val modeHebrew = when (s.mode) {
            "CMJ_TEST" -> "CMJ"
            "DUNK_FREE" -> "דאנק / חופשי"
            "LATERAL" -> "תנועה צידית"
            "RAW_LOGGER" -> "הקלטת 200Hz"
            else -> s.mode
        }

        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$modeHebrew #${s.id}",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(
                    text = formatCompactTimestamp(s.startTime),
                    color = JumpLabPalette.MutedSilver,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(JumpLabPalette.SurfaceDark)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = String.format(
                        Locale.US,
                        "שיא %.1f ס\"מ • ממוצע %.1f",
                        s.bestJumpCm,
                        s.avgJumpCm,
                    ),
                    color = JumpLabPalette.PrCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "קפיצות %d • עומס %.0f",
                        s.jumpCount,
                        s.totalAsphaltLoad,
                    ),
                    color = JumpLabPalette.CrispWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                if (s.cutCount > 0) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "חיתוכים %d • שיא %.2fG",
                            s.cutCount,
                            s.bestCutPeakG,
                        ),
                        color = JumpLabPalette.ZoneGreen,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
        }

        item {
            Chip(
                onClick = { onExportCsv(s.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                colors = ChipDefaults.chipColors(
                    backgroundColor = JumpLabPalette.CourtOrange,
                    contentColor = JumpLabPalette.OnAccent,
                ),
                label = {
                    Text(
                        text = "ייצא CSV / JSON",
                        color = JumpLabPalette.OnAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                },
            )
        }

        if (statusMessage != null) {
            item {
                Text(
                    text = statusMessage,
                    color = JumpLabPalette.ZoneGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        itemsIndexed(orderedJumps, key = { _, j -> j.id }) { idx, jump ->
            JumpBreakdownRow(index = idx + 1, jump = jump)
        }
    }
}

@Composable
private fun JumpBreakdownRow(index: Int, jump: JumpEventEntity) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(JumpLabPalette.SurfaceDark)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "#$index",
            color = JumpLabPalette.CourtOrange,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
        Text(
            text = String.format(Locale.US, "%.1f ס\"מ", jump.heightCm),
            style = TextStyle(
                color = JumpLabPalette.CrispWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
        Text(
            text = String.format(Locale.US, "%.0fms • %.1fG", jump.flightTimeMs, jump.peakLandingG),
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReachMilestoneRow(
    label: String,
    gapCm: Float,
    progress: Float,
    reached: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                color = JumpLabPalette.CrispWhite,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = if (reached) "הושג ✓" else String.format(Locale.US, "עוד %.0f ס\"מ", gapCm),
                color = if (reached) JumpLabPalette.ZoneGreen else JumpLabPalette.PrCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(JumpLabPalette.SurfaceElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceAtLeast(if (progress > 0f) 0.05f else 0f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (reached) JumpLabPalette.ZoneGreen else JumpLabPalette.CourtOrange),
            )
        }
    }
}

private fun formatCompactTimestamp(epochMs: Long): String {
    val sdf = SimpleDateFormat("dd/MM HH:mm", Locale.US)
    return sdf.format(Date(epochMs))
}
