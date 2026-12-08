package com.jumplab.dsp

import kotlin.math.abs

/** Automatic jump takeoff classification derived from the 500 ms pre-takeoff IMU window. */
enum class JumpType(val hebrewLabel: String) {
    STANDING("מהמקום"),
    ONE_FOOT("רגל אחת"),
    TWO_FOOT("שתי רגליים"),
}

/** Haptic trigger decision emitted with each jump summary. */
enum class HapticTrigger {
    NONE,
    NEW_PR,
    FATIGUE_WARNING,
}

/**
 * Approach Efficiency Score comparing Running Vertical (`ONE_FOOT` / `TWO_FOOT`) vs. Standing Vertical.
 */
data class ApproachEfficiencyResult(
    val standingBestCm: Float,
    val runningBestCm: Float,
    val efficiencyPct: Float,
    val statusLabel: String,
    val advice: String,
    val isLowEfficiency: Boolean,
)

/**
 * Structured analytics output produced after every detected jump (matches the watch UI & JSON export).
 */
data class JumpAnalyticsSummary(
    val jumpType: JumpType,
    val jumpHeightCm: Float,
    val totalReachCm: Float,
    val distanceToTargetCm: Float,
    val targetLabel: String,
    val approachEfficiencyPct: Float?,
    val landingImpactG: Float,
    val recommendedRestSec: Int,
    val hapticTrigger: HapticTrigger,
    val watchCoachTip: String,
    val cnsFatigueDetected: Boolean,
    val looseStrapSuspected: Boolean,
)

/**
 * Pure-Kotlin biomechanical analytics engine:
 * - Approach Efficiency Score (`((Running - Standing) / Standing) * 100`)
 * - Adaptive CNS Recovery Timer (`90-100%` -> 75-90s, `75-89%` -> 45-60s, `<75%` -> 20-30s)
 * - CNS Fatigue detection (3 consecutive jumps >10% below session PR)
 * - Virtual Rim & Backboard Gauge (`2.65m | -25cm לקרש`)
 */
object JumpAnalytics {

    const val WEEKLY_LOAD_WARNING_THRESHOLD: Float = 2400f
    const val WEEKLY_HIGH_INTENSITY_JUMPS_CAP: Int = 150

    /**
     * Evaluates horizontal-to-vertical momentum conversion efficiency.
     * Returns null if either Standing or Running PR is not yet recorded.
     */
    fun computeApproachEfficiency(
        standingBestCm: Float,
        runningBestCm: Float,
    ): ApproachEfficiencyResult? {
        if (standingBestCm <= 5f || runningBestCm <= 5f) return null
        val pct = ((runningBestCm - standingBestCm) / standingBestCm) * 100f
        return when {
            pct < 10f -> ApproachEfficiencyResult(
                standingBestCm = standingBestCm,
                runningBestCm = runningBestCm,
                efficiencyPct = pct,
                statusLabel = "בלימה לא יעילה",
                advice = "מתחת ל-10%: אתה מאבד מהירות אופקית. הארך צעד לפני-אחרון ובלום חד יותר.",
                isLowEfficiency = true,
            )
            pct <= 25f -> ApproachEfficiencyResult(
                standingBestCm = standingBestCm,
                runningBestCm = runningBestCm,
                efficiencyPct = pct,
                statusLabel = "טווח אידיאלי",
                advice = "המרת הרצה מעולה (15%-25%)! המשך לשלב תנופת ידיים מלאה.",
                isLowEfficiency = false,
            )
            else -> ApproachEfficiencyResult(
                standingBestCm = standingBestCm,
                runningBestCm = runningBestCm,
                efficiencyPct = pct,
                statusLabel = "המרה אלסטית גבוהה",
                advice = "ניצול תנופה מצוין! חזק גם כוח בסיסי (CMJ) כדי להעלות את התקרה.",
                isLowEfficiency = false,
            )
        }
    }

    /**
     * Adaptive CNS recovery time based on jump intensity relative to personal best.
     */
    fun recommendedRestSeconds(jumpHeightCm: Float, referenceBestCm: Float): Int {
        if (referenceBestCm <= 5f) return 60
        val intensity = jumpHeightCm / referenceBestCm
        return when {
            intensity >= 0.95f -> 90
            intensity >= 0.90f -> 75
            intensity >= 0.82f -> 60
            intensity >= 0.75f -> 45
            else -> 25
        }
    }

    /**
     * Formats the compact Virtual Rim & Backboard Gauge line for the watch screen,
     * e.g. `"2.65m | -25cm לקרש"` or `"2.95m | -10cm לטבעת"`.
     */
    fun formatVirtualReachGauge(
        jumpHeightCm: Float,
        heightBarefootCm: Float = ReachMilestones.DEFAULT_HEIGHT_BAREFOOT_CM,
    ): Pair<String, Float> {
        val reach = ReachMilestones.evaluate(jumpHeightCm, heightBarefootCm)
        val totalM = reach.maxReachCm / 100f
        return when {
            reach.maxReachCm < ReachMilestones.BACKBOARD_HEIGHT_CM -> {
                val gap = ReachMilestones.BACKBOARD_HEIGHT_CM - reach.maxReachCm
                "%.2fm | -%.0f ס\"מ לקרש".format(totalM, gap) to gap
            }
            reach.maxReachCm < ReachMilestones.RIM_HEIGHT_CM -> {
                val gap = ReachMilestones.RIM_HEIGHT_CM - reach.maxReachCm
                "%.2fm | -%.0f ס\"מ לטבעת".format(totalM, gap) to gap
            }
            else -> {
                val above = reach.maxReachCm - ReachMilestones.RIM_HEIGHT_CM
                "%.2fm | +%.0f ס\"מ מעל טבעת!".format(totalM, above) to 0f
            }
        }
    }

    /**
     * Classifies takeoff style from pre-takeoff (500ms) horizontal acceleration & gyro asymmetry.
     */
    fun classifyJumpType(
        mode: DetectionMode,
        peakHorizontalG: Float,
        horizontalRmsG: Float,
        peakGyroAsymmetryRadS: Float,
    ): JumpType {
        if (mode == DetectionMode.STRICT_CMJ) return JumpType.STANDING
        if (peakHorizontalG < 0.75f && horizontalRmsG < 0.30f) return JumpType.STANDING
        // Sharp symmetric penultimate braking spike -> TWO_FOOT; lower braking with higher rotational asymmetry -> ONE_FOOT
        return if (peakHorizontalG >= 1.55f && peakGyroAsymmetryRadS < 4.2f) {
            JumpType.TWO_FOOT
        } else if (peakGyroAsymmetryRadS >= 2.2f || peakHorizontalG >= 0.75f) {
            if (peakGyroAsymmetryRadS >= 3.2f) JumpType.ONE_FOOT else JumpType.TWO_FOOT
        } else {
            JumpType.STANDING
        }
    }

    /**
     * Detects loose watch strap chatter: excessive high-frequency accelerometer ringing during landing
     * or high-frequency noise spikes disproportionate to body motion.
     */
    fun isStrapLooseSuspected(
        highFreqRmsG: Float,
        peakLandingG: Float,
        flightSigmaG: Float,
    ): Boolean {
        // Loose strap bounces on the wrist bone producing severe >15Hz chatter or >11G artificial slap spikes
        return highFreqRmsG > 1.35f || peakLandingG > 11.5f || abs(flightSigmaG) > 0.55f
    }
}
