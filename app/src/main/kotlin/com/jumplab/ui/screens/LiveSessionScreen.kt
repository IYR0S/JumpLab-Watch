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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Text
import com.jumplab.dsp.TrainingMode
import com.jumplab.sensor.HapticController
import com.jumplab.sensor.LiveSessionSnapshot
import com.jumplab.sensor.SessionRunState
import com.jumplab.sensor.shortLabel
import com.jumplab.ui.components.AsphaltLoadBar
import com.jumplab.ui.components.LiveHzBadge
import com.jumplab.ui.components.PerimeterLoadArc
import com.jumplab.ui.theme.JumpLabPalette
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Hebrew Espresso-on-Cream Live Workout Session screen for circular Wear OS 5 watch faces.
 * Includes a built-in 75s Smart Neural Rest Timer with a 10-second preparation haptic pulse.
 */
@Composable
fun LiveSessionScreen(
    snapshot: LiveSessionSnapshot,
    onTogglePause: () -> Unit,
    onDumpWaveform: () -> Unit,
    onStopAndExit: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = remember { HapticController(context) }
    var restSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(restSeconds > 0) {
        while (restSeconds > 0) {
            delay(1_000L)
            restSeconds--
            when (restSeconds) {
                10 -> haptics.vibrateNewPr() // 10-second preparation alert
                3, 2, 1 -> haptics.vibrateLateralCut()
                0 -> haptics.vibrateNewPr() // Ready for next max-effort set!
            }
        }
    }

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
            // --- Top Status Arc Row: Live Hz Dot + Mode ---
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LiveHzBadge(measuredHz = snapshot.measuredHz, isPaused = isPaused)
                Text(
                    text = if (restSeconds > 0) {
                        if (restSeconds <= 10) "מתכונן! ${restSeconds}s" else "מנוחה ${restSeconds}s"
                    } else {
                        snapshot.mode.shortLabel()
                    },
                    color = when {
                        restSeconds in 1..10 -> JumpLabPalette.ZoneRed
                        restSeconds > 10 -> JumpLabPalette.ZoneGreen
                        else -> JumpLabPalette.CourtOrange
                    },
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

            // --- Asphalt Load Meter (Jump Modes) ---
            if (isJumpMode) {
                AsphaltLoadBar(
                    loadFractionOfRed = snapshot.loadFractionOfRed,
                    zone = snapshot.loadZone,
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // --- Bottom Controls: השהה/המשך • מנוחה 75s / CSV • עצור ---
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onTogglePause,
                    modifier = Modifier.size(width = 54.dp, height = 32.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isPaused) JumpLabPalette.ZoneGreen else JumpLabPalette.SurfaceElevated,
                        contentColor = if (isPaused) JumpLabPalette.OnAccent else JumpLabPalette.CrispWhite,
                    ),
                ) {
                    Text(
                        text = if (isPaused) "המשך" else "השהה",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }

                if (isJumpMode) {
                    val targetRest = snapshot.recommendedRestSec
                    Button(
                        onClick = { restSeconds = if (restSeconds > 0) 0 else targetRest },
                        modifier = Modifier.size(34.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = if (restSeconds > 0) JumpLabPalette.ZoneGreen else JumpLabPalette.SurfaceElevated,
                            contentColor = if (restSeconds > 0) JumpLabPalette.OnAccent else JumpLabPalette.CourtOrange,
                        ),
                    ) {
                        Text(
                            text = if (restSeconds > 0) "${restSeconds}" else "${targetRest}s",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    }
                } else if (snapshot.mode != TrainingMode.RAW_LOGGER) {
                    Button(
                        onClick = onDumpWaveform,
                        modifier = Modifier.size(32.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = JumpLabPalette.SurfaceElevated,
                            contentColor = JumpLabPalette.CourtOrange,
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
                    modifier = Modifier.size(width = 52.dp, height = 32.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = JumpLabPalette.ZoneRed,
                        contentColor = JumpLabPalette.OnAccent,
                    ),
                ) {
                    Text(
                        text = "עצור",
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
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Text(
                text = " ס\"מ",
                color = JumpLabPalette.MutedSilver,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 7.dp),
                maxLines = 1,
            )
        }

        val subLine = if (snapshot.jumpCount > 0) {
            val tag = if (snapshot.isLastJumpPr) "שיא! " else ""
            String.format(
                Locale.US,
                "%s%s • %.1fG",
                tag,
                snapshot.lastJumpType.hebrewLabel,
                snapshot.lastPeakLandingG,
            )
        } else {
            "הדק רצועה • מוכן לקפיצה"
        }
        Text(
            text = subLine,
            color = if (snapshot.isLastJumpPr) JumpLabPalette.PrCyan else JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            CompactMetricPill(
                label = "שיא",
                value = String.format(Locale.US, "%.1f", snapshot.sessionBestCm),
                accent = JumpLabPalette.PrCyan,
            )
            CompactMetricPill(
                label = "קפיצות",
                value = snapshot.jumpCount.toString(),
                accent = JumpLabPalette.CourtOrange,
            )
        }

        if (snapshot.jumpCount > 0) {
            val gauge = snapshot.virtualReachGauge.ifBlank {
                com.jumplab.dsp.JumpAnalytics.formatVirtualReachGauge(snapshot.lastJumpCm).first
            }
            Text(
                text = gauge,
                color = JumpLabPalette.CourtOrange,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            snapshot.looseStrapWarning -> {
                Text(
                    text = "⚠ הדק רצועה על היד!",
                    color = JumpLabPalette.ZoneRed,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }
            snapshot.lastCoachingCue != null -> {
                val cue = snapshot.lastCoachingCue
                Text(
                    text = cue.shortCue,
                    color = if (cue.isWarning) JumpLabPalette.ZoneRed else JumpLabPalette.ZoneGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
            String.format(Locale.US, "פיצול %.0f ms", it)
        } ?: "חתוך חזק >2.2G"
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
                label = "חיתוכים",
                value = snapshot.cutCount.toString(),
                accent = JumpLabPalette.CourtOrange,
            )
            CompactMetricPill(
                label = "שיא",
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
                color = JumpLabPalette.CourtOrange,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
        Text(
            text = "דגימות נשמרו",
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
