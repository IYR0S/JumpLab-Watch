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
    sessions: List<WorkoutSessionEntity>,
    statusMessage: String?,
    onSelectSession: (Long) -> Unit,
    onExportAll: () -> Unit,
) {
    val progress = if (targetDunkCm > 0f) (allTimeBestCm / targetDunkCm).coerceIn(0f, 1f) else 0f
    val pct = (progress * 100f).toInt()

    RotaryWatchListScaffold {
        item {
            Text(
                text = "היסטוריה ושיאים",
                color = JumpLabPalette.CourtOrange,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }

        // All-Time PR vs. Target Dunk Goal Progress Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(JumpLabPalette.SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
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
                        text = String.format(Locale.US, "יעד %.0f (%d%%)", targetDunkCm, pct),
                        color = JumpLabPalette.MutedSilver,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(JumpLabPalette.SurfaceElevated),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceAtLeast(if (allTimeBestCm > 0f) 0.04f else 0f))
                            .height(8.dp)
                            .background(
                                if (progress >= 1f) JumpLabPalette.ZoneGreen else JumpLabPalette.CourtOrange,
                            ),
                    )
                }

                Text(
                    text = "$totalLifetimeJumps קפיצות • ${sessions.size} אימונים",
                    color = JumpLabPalette.DimGrey,
                    fontSize = 10.sp,
                    maxLines = 1,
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

private fun formatCompactTimestamp(epochMs: Long): String {
    val sdf = SimpleDateFormat("dd/MM HH:mm", Locale.US)
    return sdf.format(Date(epochMs))
}
