package com.jumplab.dsp

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

/** Session modes exposed to the app. */
enum class TrainingMode { CMJ_TEST, DUNK_FREE, LATERAL, RAW_LOGGER }

/** User calibration consumed by the engine (mirrors the persisted calibration profile). */
data class EngineCalibration(
    val strictCalibrationFactor: Float = 1f,
    val freeApproachCalibrationFactor: Float = 1f,
    val tuckCompensationMs: Float = 0f,
    val redZoneLoadThreshold: Float = 600f,
)

/** Events emitted by [JumpLabEngine]. */
sealed interface EngineEvent {
    val timestampNs: Long

    data class Jump(
        val result: JumpResult,
        val load: LoadUpdate,
        val jumpIndex: Int,
        val isSessionBest: Boolean,
        val isAllTimeBest: Boolean,
        val coachingCue: CoachingCue = JumpCoach.analyzeJump(result, load, result.heightCm, jumpIndex),
        val analytics: JumpAnalyticsSummary = JumpAnalyticsSummary(
            jumpType = result.jumpType,
            jumpHeightCm = result.heightCm,
            totalReachCm = ReachMilestones.standingReachCm() + result.heightCm,
            distanceToTargetCm = ReachMilestones.evaluate(result.heightCm).backboardGapCm,
            targetLabel = JumpAnalytics.formatVirtualReachGauge(result.heightCm).first,
            approachEfficiencyPct = null,
            landingImpactG = result.peakLandingG,
            recommendedRestSec = 60,
            hapticTrigger = if (isAllTimeBest || isSessionBest) HapticTrigger.NEW_PR else HapticTrigger.NONE,
            watchCoachTip = coachingCue.shortCue,
            cnsFatigueDetected = false,
            looseStrapSuspected = result.looseStrapSuspected,
        ),
    ) : EngineEvent {
        override val timestampNs: Long get() = result.landingTimestampNs
    }

    data class Rejected(val rejection: JumpRejection) : EngineEvent {
        override val timestampNs: Long get() = rejection.timestampNs
    }

    data class Cut(val event: CutEvent) : EngineEvent {
        override val timestampNs: Long get() = event.timestampNs
    }
}

/**
 * Facade used by the sensor service: one shared Madgwick front-end feeding the detector for the
 * selected [TrainingMode], plus session aggregates, CNS fatigue tracking, and asphalt-load tracker.
 *
 * Single-threaded: call [process] from one background thread.
 */
class JumpLabEngine(
    val mode: TrainingMode,
    calibration: EngineCalibration = EngineCalibration(),
    /** Best jump ever stored for this mode (cm) — used to flag all-time PRs for haptics. */
    private var allTimeBestCm: Float = 0f,
    private var standingBestCm: Float = 0f,
    private var runningBestCm: Float = 0f,
) {
    private val frontEnd = WorldFrameEstimator()

    var calibration: EngineCalibration = calibration
        private set

    private val jumpDetector: JumpDetector? = when (mode) {
        TrainingMode.CMJ_TEST -> JumpDetector(JumpDetectorConfig.strictCmj(calibration.strictCalibrationFactor, calibration.tuckCompensationMs), frontEnd)
        TrainingMode.DUNK_FREE -> JumpDetector(JumpDetectorConfig.freeApproach(calibration.freeApproachCalibrationFactor, calibration.tuckCompensationMs), frontEnd)
        else -> null
    }
    private val lateral: LateralAgilityDetector? = if (mode == TrainingMode.LATERAL) LateralAgilityDetector(frontEnd = frontEnd) else null

    val impact = ImpactAnalyzer(ImpactConfig(redZoneThreshold = calibration.redZoneLoadThreshold))

    var jumpCount: Int = 0
        private set
    var sessionBestCm: Float = 0f
        private set
    private var consecutiveFatigueDrops: Int = 0
    private var heightSumCm = 0.0
    val averageJumpCm: Float get() = if (jumpCount == 0) 0f else (heightSumCm / jumpCount).toFloat()

    var lastJump: JumpResult? = null
        private set
    var lastCoachingCue: CoachingCue? = null
        private set
    var lastAnalytics: JumpAnalyticsSummary? = null
        private set
    var lastCut: CutEvent? = null
        private set

    val jumpState: JumpState get() = jumpDetector?.state ?: JumpState.IDLE
    val sampleRateHz: Float get() = frontEnd.sampleRateHz
    val samplesProcessed: Long get() = frontEnd.rateEstimator.sampleCount
    val lateralDetector: LateralAgilityDetector? get() = lateral

    fun updateCalibration(cal: EngineCalibration) {
        calibration = cal
        jumpDetector?.let { d ->
            d.updateConfig(
                d.config.copy(
                    calibrationFactor = if (mode == TrainingMode.CMJ_TEST) cal.strictCalibrationFactor else cal.freeApproachCalibrationFactor,
                    tuckCompensationMs = cal.tuckCompensationMs,
                ),
            )
        }
        impact.updateConfig(impact.config.copy(redZoneThreshold = cal.redZoneLoadThreshold))
    }

    fun setAllTimeBest(cm: Float) {
        allTimeBestCm = cm
    }

    /** Processes one sample; returns an event when something happened. */
    fun process(sample: ImuSample): EngineEvent? {
        val ws = frontEnd.update(sample)
        jumpDetector?.let { d ->
            val before = d.rejectionsCount
            val r = d.processWorld(ws)
            if (r != null) return onJump(r)
            if (d.rejectionsCount != before) return d.lastRejection?.let { EngineEvent.Rejected(it) }
        }
        lateral?.processWorld(ws)?.let { cut ->
            lastCut = cut
            return EngineEvent.Cut(cut)
        }
        return null
    }

    private fun onJump(r: JumpResult): EngineEvent.Jump {
        jumpCount++
        heightSumCm += r.heightCm
        val prevSessionBest = sessionBestCm
        val prevAllTimeBest = allTimeBestCm

        // CNS Fatigue Rule: 3 consecutive jumps dropping >10% below daily session PR
        if (prevSessionBest > 10f && r.heightCm < prevSessionBest * 0.90f) {
            consecutiveFatigueDrops++
        } else {
            consecutiveFatigueDrops = 0
        }
        val cnsFatigue = consecutiveFatigueDrops >= 3

        val sessionBest = r.heightCm > sessionBestCm
        if (sessionBest) sessionBestCm = r.heightCm
        val allTime = r.heightCm > allTimeBestCm
        if (allTime) allTimeBestCm = r.heightCm

        if (r.jumpType == JumpType.STANDING) {
            if (r.heightCm > standingBestCm) standingBestCm = r.heightCm
        } else {
            if (r.heightCm > runningBestCm) runningBestCm = r.heightCm
        }

        lastJump = r
        val load = impact.registerLoad(r.asphaltLoadScore)
        val baseCue = JumpCoach.analyzeJump(r, load, sessionBestCm, jumpCount)
        val finalCue = when {
            r.looseStrapSuspected -> CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "⚠ הדק רצועה על היד",
                title = "השעון רופף על פרק כף היד",
                detail = "זוהו רעידות חזקות מהרצועה. הדק את השעון אצבע מעל עצם שורש כף היד.",
                isWarning = true,
            )
            cnsFatigue -> CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "עייפות CNS • סיים סט",
                title = "3 ירידות רצופות >10%",
                detail = "מערכת העצבים עייפה. מומלץ לסיים את הבלוק הפליאומטרי היום כדי להגן על הגידים.",
                isWarning = true,
            )
            else -> baseCue
        }
        lastCoachingCue = finalCue

        val refBest = maxOf(allTimeBestCm, sessionBestCm)
        val restSec = JumpAnalytics.recommendedRestSeconds(r.heightCm, refBest)
        val (gaugeText, targetGap) = JumpAnalytics.formatVirtualReachGauge(r.heightCm)
        val eff = JumpAnalytics.computeApproachEfficiency(standingBestCm, runningBestCm)?.efficiencyPct
        val significantPr = (prevAllTimeBest > 0f && r.heightCm >= prevAllTimeBest + 1.0f) ||
            (prevSessionBest > 0f && r.heightCm >= prevSessionBest + 1.0f) ||
            jumpCount == 1
        val haptic = when {
            load.crossedIntoRed || cnsFatigue -> HapticTrigger.FATIGUE_WARNING
            significantPr && (sessionBest || allTime) -> HapticTrigger.NEW_PR
            else -> HapticTrigger.NONE
        }

        val analytics = JumpAnalyticsSummary(
            jumpType = r.jumpType,
            jumpHeightCm = r.heightCm,
            totalReachCm = ReachMilestones.standingReachCm() + r.heightCm,
            distanceToTargetCm = targetGap,
            targetLabel = gaugeText,
            approachEfficiencyPct = eff,
            landingImpactG = r.peakLandingG,
            recommendedRestSec = restSec,
            hapticTrigger = haptic,
            watchCoachTip = finalCue.shortCue,
            cnsFatigueDetected = cnsFatigue,
            looseStrapSuspected = r.looseStrapSuspected,
        )
        lastAnalytics = analytics

        return EngineEvent.Jump(r, load, jumpCount, sessionBest, allTime, finalCue, analytics)
    }
}

/** Streams engine events from a sample flow (runs on the collector's dispatcher). */
fun Flow<ImuSample>.jumpLabEvents(engine: JumpLabEngine): Flow<EngineEvent> = mapNotNull { engine.process(it) }
