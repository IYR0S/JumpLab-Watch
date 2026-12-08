package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Text
import com.jumplab.dsp.TrainingMode
import com.jumplab.sensor.LiveSessionSnapshot
import com.jumplab.sensor.SessionRunState
import com.jumplab.sensor.shortLabel
import com.jumplab.ui.components.AsphaltLoadBar
import com.jumplab.ui.components.LiveHzBadge
import com.jumplab.ui.components.PerimeterLoadArc
import com.jumplab.ui.theme.JumpLabPalette
import java.util.Locale

/**
 * Outdoor-readable Live Workout Session screen tailored for circular Wear OS 5 watch faces.
 *
 * Features:
 * - Perimeter circular Asphalt Tendon Load arc + horizontal Green/Yellow/Red load bar.
 * - Giant centered tabular-figure numeric readout (`XX.X cm` for jump modes, `X.XX G` for lateral,
 *   sample count for 200Hz raw logger).
 * - Live IMU Hz indicator dot, Session Best (`PR`), Jump/Cut count, and Pause / 10s-Dump / Stop controls.
 */
@Composable
fun LiveSessionScreen(
    snapshot: LiveSessionSnapshot,
    onTogglePause: () -> Unit,
    onDumpWaveform: () -> Unit,
    onStopAndExit: () -> Unit,
) {
    val isPaused = snapshot.runState == SessionRunState.PAUSED
    val isJumpMode = snapshot.mode == TrainingMode.CMJ_TEST || snapshot.mode == TrainingMode.DUNK_FREE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JumpLabPalette.PureBlack),
        contentAlignment = Alignment.Center,
    ) {
        if (isJumpMode) {
            PerimeterLoadArc(
                loadFractionOfRed = snapshot.loadFractionOfRed,
                zone = snapshot.loadZone,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // --- Top Status Arc Row: Live Hz Dot + Mode / Session Best ---
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LiveHzBadge(measuredHz = snapshot.measuredHz, isPaused = isPaused)
                Text(
                    text = snapshot.mode.shortLabel(),
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }

            // --- Giant Centered Primary Readout ---
            when (snapshot.mode) {
                TrainingMode.CMJ_TEST, TrainingMode.DUNK_FREE -> JumpCenterReadout(snapshot)
                TrainingMode.LATERAL -> LateralCenterReadout(snapshot)
                TrainingMode.RAW_LOGGER -> RawLoggerCenterReadout(snapshot)
            }

            // --- Asphalt Load Meter (Jump Modes) or Secondary Metric ---
            if (isJumpMode) {
                AsphaltLoadBar(
                    loadFractionOfRed = snapshot.loadFractionOfRed,
                    zone = snapshot.loadZone,
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // --- Bottom Controls: PAUSE/RESUME • 10s WAVEFORM • STOP ---
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onTogglePause,
                    modifier = Modifier.size(width = 56.dp, height = 32.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isPaused) JumpLabPalette.ZoneGreen else JumpLabPalette.SurfaceElevated,
                        contentColor = if (isPaused) JumpLabPalette.PureBlack else JumpLabPalette.CrispWhite,
                    ),
                ) {
                    Text(
                        text = if (isPaused) "GO" else "PAUSE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }

                if (snapshot.mode != TrainingMode.RAW_LOGGER) {
                    Button(
                        onClick = onDumpWaveform,
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = JumpLabPalette.SurfaceElevated,
                            contentColor = JumpLabPalette.PrCyan,
                        ),
                    ) {
                        Text(
                            text = "CSV",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    }
                }

                Button(
                    onClick = onStopAndExit,
                    modifier = Modifier.size(width = 54.dp, height = 32.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = JumpLabPalette.ZoneRed,
                        contentColor = JumpLabPalette.CrispWhite,
                    ),
                ) {
                    Text(
                        text = "STOP",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun JumpCenterReadout(snapshot: LiveSessionSnapshot) {
    val mainNumber = if (snapshot.jumpCount > 0) {
        String.format(Locale.US, "%.1f", snapshot.lastJumpCm)
    } else {
        "--.-"
    }
    val valueColor: Color = if (snapshot.isLastJumpPr && snapshot.jumpCount > 0) {
        JumpLabPalette.PrCyan
    } else {
        JumpLabPalette.CrispWhite
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = mainNumber,
                style = TextStyle(
                    color = valueColor,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = " cm",
                color = JumpLabPalette.MutedSilver,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 7.dp),
                maxLines = 1,
            )
        }

        val subLine = if (snapshot.jumpCount > 0) {
            val tag = if (snapshot.isLastJumpPr) "PR! " else ""
            String.format(
                Locale.US,
                "%s%.0fms • %.1fG",
                tag,
                snapshot.lastFlightMs,
                snapshot.lastPeakLandingG,
            )
        } else {
            "READY TO JUMP"
        }
        Text(
            text = subLine,
            color = if (snapshot.isLastJumpPr) JumpLabPalette.PrCyan else JumpLabPalette.MutedSilver,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            CompactMetricPill(
                label = "PR",
                value = String.format(Locale.US, "%.1f", snapshot.sessionBestCm),
                accent = JumpLabPalette.PrCyan,
            )
            CompactMetricPill(
                label = "JUMPS",
                value = snapshot.jumpCount.toString(),
                accent = JumpLabPalette.CourtOrange,
            )
        }

        snapshot.lastCoachingCue?.let { cue ->
            Text(
                text = cue.shortCue,
                color = if (cue.isWarning) JumpLabPalette.ZoneYellow else JumpLabPalette.ZoneGreen,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun LateralCenterReadout(snapshot: LiveSessionSnapshot) {
    val peakStr = if (snapshot.lastCutPeakG > 0f) {
        String.format(Locale.US, "%.2f", snapshot.lastCutPeakG)
    } else {
        "-.-"
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = peakStr,
                style = TextStyle(
                    color = JumpLabPalette.PrCyan,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = " G",
                color = JumpLabPalette.MutedSilver,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 6.dp),
                maxLines = 1,
            )
        }
        val splitLabel = snapshot.lastSplitMs?.let {
            String.format(Locale.US, "SPLIT %.0f ms", it)
        } ?: "SLIDE & CUT >2.2G"
        Text(
            text = splitLabel,
            color = JumpLabPalette.MutedSilver,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            CompactMetricPill(
                label = "CUTS",
                value = snapshot.cutCount.toString(),
                accent = JumpLabPalette.CourtOrange,
            )
            CompactMetricPill(
                label = "BEST",
                value = String.format(Locale.US, "%.1fG", snapshot.bestCutPeakG),
                accent = JumpLabPalette.PrCyan,
            )
        }
    }
}

@Composable
private fun RawLoggerCenterReadout(snapshot: LiveSessionSnapshot) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = String.format(Locale.US, "%,d", snapshot.rawSamplesLogged),
            style = TextStyle(
                color = JumpLabPalette.ZoneYellow,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
        Text(
            text = "SAMPLES LOGGED",
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = snapshot.activeRawCsvName ?: "exports/raw_imu.csv",
            color = JumpLabPalette.DimGrey,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun CompactMetricPill(label: String, value: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = value,
            style = TextStyle(
                color = accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}
