package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Text
import com.jumplab.dsp.GuidedStep
import com.jumplab.dsp.GuidedWorkoutPlan
import com.jumplab.dsp.ReachMilestones
import com.jumplab.dsp.TrainingMode
import com.jumplab.dsp.WorkoutStage
import com.jumplab.sensor.HapticController
import com.jumplab.sensor.LiveSessionSnapshot
import com.jumplab.sensor.VoiceCoach
import com.jumplab.ui.theme.JumpLabPalette
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Samsung Health-style 4-Stage Guided Plyometric Workout screen:
 * 1. Dynamic Warm-up (3 min timer)
 * 2. Technique Drills (Arm Swing, SSC Load, Penultimate Step)
 * 3. Main Plyo Block (3 sets × 4 max jumps + 75s neural recovery rest)
 * 4. Post-Workout Summary (Peak, Avg, Technique Score, 1.73m Hoop Reach)
 */
@Composable
fun GuidedWorkoutScreen(
    programId: String = com.jumplab.dsp.ScienceTrainingPrograms.ID_GUIDED_PLYO,
    snapshot: LiveSessionSnapshot,
    onStartSensorMode: (TrainingMode) -> Unit,
    onStopSensor: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val program = remember(programId) { com.jumplab.dsp.ScienceTrainingPrograms.byId(programId) }
    val steps = program.steps
    val voiceCoach = remember { VoiceCoach(context) }
    val haptics = remember { HapticController(context) }

    var stepIndex by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var remainingSec by remember { mutableIntStateOf(steps[0].durationSeconds) }
    var baseJumpCountAtStepStart by remember { mutableIntStateOf(0) }
    var sessionPeakCm by remember { mutableStateOf(0f) }
    var sessionSumCm by remember { mutableStateOf(0f) }
    var sessionTotalJumps by remember { mutableIntStateOf(0) }
    var sessionPeakLandingG by remember { mutableStateOf(0f) }
    var lastObservedJumpCount by remember { mutableIntStateOf(0) }

    val currentStep: GuidedStep = steps[stepIndex.coerceIn(0, steps.lastIndex)]

    DisposableEffect(Unit) {
        onDispose {
            voiceCoach.shutdown()
            onStopSensor()
        }
    }

    // Track jumps completed during the guided session for the final summary & rep counter
    LaunchedEffect(snapshot.jumpCount, snapshot.lastJumpCm) {
        if (snapshot.jumpCount > lastObservedJumpCount && snapshot.lastJumpCm > 0f) {
            lastObservedJumpCount = snapshot.jumpCount
            sessionTotalJumps++
            sessionSumCm += snapshot.lastJumpCm
            if (snapshot.lastJumpCm > sessionPeakCm) sessionPeakCm = snapshot.lastJumpCm
            if (snapshot.lastPeakLandingG > sessionPeakLandingG) sessionPeakLandingG = snapshot.lastPeakLandingG

            val repsDoneInStep = (snapshot.jumpCount - baseJumpCountAtStepStart).coerceAtLeast(0)
            if (currentStep.targetJumps > 0 && repsDoneInStep >= currentStep.targetJumps) {
                delay(900L)
                if (stepIndex < steps.lastIndex) {
                    stepIndex++
                }
            }
        }
    }

    // Trigger sensor mode, haptic buzz, TTS cue, and timer whenever stepIndex changes
    LaunchedEffect(stepIndex) {
        val step = steps[stepIndex]
        remainingSec = step.durationSeconds
        haptics.vibrateJumpDetected()
        voiceCoach.muted = muted
        voiceCoach.speak(step.ttsCue)

        val mode = step.trainingMode
        if (mode != null) {
            baseJumpCountAtStepStart = 0
            lastObservedJumpCount = 0
            onStartSensorMode(mode)
        } else {
            onStopSensor()
        }
    }

    // Countdown timer for Warm-up and 75s Neural Rest steps (with 10-second prep vibration!)
    LaunchedEffect(stepIndex, currentStep.durationSeconds) {
        if (currentStep.durationSeconds > 0) {
            var sec = currentStep.durationSeconds
            remainingSec = sec
            while (sec > 0) {
                delay(1_000L)
                sec--
                remainingSec = sec
                if (currentStep.isRest && sec == 10) {
                    // Samsung Health style 10-second prep alert before next max-effort plyo set
                    haptics.vibrateNewPr()
                    voiceCoach.speak("עוד עשר שניות לסט הבא, התכונן!")
                } else if (sec in 1..3) {
                    haptics.vibrateLateralCut()
                }
            }
            haptics.vibrateNewPr()
            if (stepIndex < steps.lastIndex) {
                stepIndex++
            }
        }
    }

    val repsDone = if (currentStep.targetJumps > 0) {
        (snapshot.jumpCount - baseJumpCountAtStepStart).coerceIn(0, currentStep.targetJumps)
    } else {
        0
    }

    val stepAnimCategory: com.jumplab.dsp.TipCategory = when (currentStep.id) {
        "tech_arm_swing" -> com.jumplab.dsp.TipCategory.ARM_SWING
        "tech_ssc_load" -> com.jumplab.dsp.TipCategory.TAKEOFF
        "tech_penultimate" -> com.jumplab.dsp.TipCategory.MOMENTUM
        "warmup_pogo" -> com.jumplab.dsp.TipCategory.LANDING
        else -> if (currentStep.isRest) com.jumplab.dsp.TipCategory.RECOVERY else com.jumplab.dsp.TipCategory.TAKEOFF
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JumpLabPalette.PureBlack),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // --- Stage Pill (Material 3 Tonal Badge) ---
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(JumpLabPalette.SurfaceDark)
                    .border(1.dp, JumpLabPalette.OutlineVariant, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "שלב ${currentStep.stage.stepNumber}/4 • ${currentStep.stage.hebrewLabel}",
                    color = JumpLabPalette.CourtOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
            }

            // --- Main Center Card ---
            if (currentStep.stage == WorkoutStage.SUMMARY) {
                val avgCm = if (sessionTotalJumps > 0) sessionSumCm / sessionTotalJumps else 0f
                val techScore = GuidedWorkoutPlan.techniqueScore(
                    bestCm = sessionPeakCm,
                    avgCm = avgCm,
                    peakLandingG = sessionPeakLandingG,
                    jumpCount = sessionTotalJumps,
                )
                val reach = ReachMilestones.evaluate(sessionPeakCm)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(JumpLabPalette.SurfaceDark)
                        .border(1.dp, JumpLabPalette.OutlineVariant, RoundedCornerShape(20.dp))
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "שיא %.1f ס\"מ", sessionPeakCm),
                        color = JumpLabPalette.PrCyan,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                    Text(
                        text = String.format(Locale.US, "ממוצע %.1f • ציון טכניקה %d", avgCm, techScore),
                        color = JumpLabPalette.CrispWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = reach.nextMilestoneSummary(),
                        color = JumpLabPalette.ZoneGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = currentStep.title,
                        color = JumpLabPalette.CrispWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (currentStep.stage == WorkoutStage.TECHNIQUE || currentStep.stage == WorkoutStage.WARMUP) {
                        com.jumplab.ui.components.JumpTechniqueAnimation(
                            category = stepAnimCategory,
                            height = 40.dp,
                            modifier = Modifier.fillMaxWidth(0.78f),
                        )
                    }

                    if (currentStep.durationSeconds > 0) {
                        val min = remainingSec / 60
                        val sec = remainingSec % 60
                        val prepAlert = currentStep.isRest && remainingSec in 1..10
                        Text(
                            text = String.format(Locale.US, "%d:%02d", min, sec),
                            style = TextStyle(
                                color = when {
                                    prepAlert -> JumpLabPalette.ZoneRed
                                    currentStep.isRest -> JumpLabPalette.ZoneGreen
                                    else -> JumpLabPalette.PrCyan
                                },
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                        if (prepAlert) {
                            Text(
                                text = "התכונן לסט הבא!",
                                color = JumpLabPalette.ZoneRed,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                            )
                        }
                    } else if (currentStep.targetJumps > 0) {
                        val heightText = if (snapshot.jumpCount > 0) {
                            String.format(Locale.US, "%.1f ס\"מ", snapshot.lastJumpCm)
                        } else {
                            "--.- ס\"מ"
                        }
                        Text(
                            text = heightText,
                            style = TextStyle(
                                color = JumpLabPalette.CrispWhite,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = "חזרות: $repsDone / ${currentStep.targetJumps}",
                            color = JumpLabPalette.PrCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    }

                    Text(
                        text = currentStep.technicalGoal,
                        color = JumpLabPalette.MutedSilver,
                        fontSize = 9.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 11.sp,
                    )
                }
            }

            // --- Bottom Material 3 Controls: קול • הבא • סיום ---
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        muted = !muted
                        voiceCoach.muted = muted
                        if (muted) voiceCoach.stop()
                    },
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = JumpLabPalette.SurfaceElevated,
                        contentColor = if (muted) JumpLabPalette.DimGrey else JumpLabPalette.CourtOrange,
                    ),
                ) {
                    Text(
                        text = if (muted) "שקט" else "קול",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }

                if (stepIndex < steps.lastIndex) {
                    Button(
                        onClick = { stepIndex++ },
                        modifier = Modifier.size(width = 56.dp, height = 32.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = JumpLabPalette.CourtOrange,
                            contentColor = JumpLabPalette.OnAccent,
                        ),
                    ) {
                        Text(
                            text = "הבא",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                    }
                }

                Button(
                    onClick = {
                        onStopSensor()
                        onExit()
                    },
                    modifier = Modifier.size(width = 54.dp, height = 32.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = JumpLabPalette.ZoneRed,
                        contentColor = JumpLabPalette.OnAccent,
                    ),
                ) {
                    Text(
                        text = "סיום",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
