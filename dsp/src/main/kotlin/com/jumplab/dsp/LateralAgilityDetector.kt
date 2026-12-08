package com.jumplab.dsp

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/** Change-of-direction event type. */
enum class CodType {
    /** Hard deceleration against the current direction of travel (defensive slide reversal / cut). */
    CUT,

    /** Explosive horizontal burst from (near) standstill or along the current direction. */
    BURST,
}

/**
 * One detected change-of-direction.
 *
 * @property peakG peak horizontal acceleration (g) of the force pulse (decel + re-accel share direction).
 * @property headingDeg direction of the peak force in the (yaw-drifting) world horizontal plane.
 * @property splitMs time since the previous CUT peak (null for the first).
 * @property entrySpeedMs / [exitSpeedMs] horizontal speed estimate before / after the pulse (m/s, leaky).
 * @property reversed true when the travel direction flipped across the pulse.
 */
data class CutEvent(
    val type: CodType,
    val timestampNs: Long,
    val peakG: Float,
    val headingDeg: Float,
    val splitMs: Float?,
    val entrySpeedMs: Float,
    val exitSpeedMs: Float,
    val reversed: Boolean,
    val pulseDurationMs: Float,
) {
    val timestampMs: Long get() = timestampNs / 1_000_000L
}

data class LateralConfig(
    /** Horizontal reversal threshold (g) for a CUT / BURST. */
    val cutThresholdG: Float = 2.2f,
    /** A force pulse starts above this (g)… */
    val pulseStartG: Float = 1.0f,
    /** …and ends once below this (g) for [pulseEndHoldMs]. */
    val pulseEndG: Float = 0.8f,
    val pulseEndHoldMs: Float = 20f,
    val maxPulseMs: Float = 600f,
    /** Minimum entry speed for a pulse opposing travel to count as a CUT (else BURST). */
    val minEntrySpeedMs: Float = 0.5f,
    val refractoryMs: Float = 250f,
    val lowPassHz: Float = 15f,
    /** Leaky-integrator time constant for horizontal velocity (suppresses tilt-leak drift). */
    val velocityLeakTauS: Float = 2.0f,
    val nominalSampleRateHz: Float = 200f,
    val warmupMs: Float = 300f,
)

/**
 * Perimeter-defense agility detector: projects linear acceleration onto the world horizontal plane,
 * detects sharp decelerations / reversals above [LateralConfig.cutThresholdG] and measures COD burst
 * peak and split intervals.
 */
class LateralAgilityDetector(
    val config: LateralConfig = LateralConfig(),
    private val frontEnd: WorldFrameEstimator = WorldFrameEstimator(),
) {
    private val lpfX = ButterworthFilter.lowPass(config.lowPassHz, config.nominalSampleRateHz)
    private val lpfY = ButterworthFilter.lowPass(config.lowPassHz, config.nominalSampleRateHz)
    private val rate = SampleRateEstimator()
    private var sinceRateCheck = 0

    private var vx = 0.0
    private var vy = 0.0
    private var startNs = Long.MIN_VALUE

    private var inPulse = false
    private var pulseStartNs = 0L
    private var vBeforeX = 0.0
    private var vBeforeY = 0.0
    private var peakMs2 = 0f
    private var peakX = 0f
    private var peakY = 0f
    private var peakNs = 0L
    private var lowSinceNs = Long.MIN_VALUE
    private var lastEventNs = Long.MIN_VALUE
    private var lastCutPeakNs = Long.MIN_VALUE

    var cutCount: Int = 0
        private set
    var burstCount: Int = 0
        private set
    var bestPeakG: Float = 0f
        private set
    private var splitSumMs = 0.0
    private var splitN = 0
    val averageSplitMs: Float get() = if (splitN == 0) 0f else (splitSumMs / splitN).toFloat()

    /** Current horizontal speed estimate (m/s) — for live UI. */
    val speedMs: Float get() = hypot(vx, vy).toFloat()

    fun process(sample: ImuSample): CutEvent? = processWorld(frontEnd.update(sample))

    fun processWorld(ws: WorldSample): CutEvent? {
        val t = ws.timestampNs
        rate.update(t)
        if (++sinceRateCheck >= 32) {
            sinceRateCheck = 0
            if (rate.rateHz > 0f) {
                lpfX.adaptSampleRate(rate.rateHz)
                lpfY.adaptSampleRate(rate.rateHz)
            }
        }
        if (ws.gap) {
            lpfX.reset(ws.wx); lpfY.reset(ws.wy)
            vx = 0.0; vy = 0.0
            inPulse = false
        }
        val hx = lpfX.filter(ws.wx)
        val hy = lpfY.filter(ws.wy)
        if (startNs == Long.MIN_VALUE) startNs = t
        if (t - startNs < (config.warmupMs * 1e6f).toLong()) return null

        // Leaky velocity integration (horizontal specific force == horizontal linear acceleration).
        val dt = ws.dtS.toDouble()
        if (dt > 0.0) {
            vx += hx * dt
            vy += hy * dt
            val leak = max(0.0, 1.0 - dt / config.velocityLeakTauS)
            vx *= leak
            vy *= leak
        }

        val g = ws.gravity
        val hMag = hypot(hx, hy)

        if (!inPulse) {
            if (hMag >= config.pulseStartG * g) {
                inPulse = true
                pulseStartNs = t
                // Velocity *before* this sample's acceleration contribution.
                vBeforeX = vx - hx * dt
                vBeforeY = vy - hy * dt
                peakMs2 = hMag; peakX = hx; peakY = hy; peakNs = t
                lowSinceNs = Long.MIN_VALUE
            }
            return null
        }

        if (hMag > peakMs2) {
            peakMs2 = hMag; peakX = hx; peakY = hy; peakNs = t
        }
        var end = false
        if (hMag < config.pulseEndG * g) {
            if (lowSinceNs == Long.MIN_VALUE) lowSinceNs = t
            else if (t - lowSinceNs >= (config.pulseEndHoldMs * 1e6f).toLong()) end = true
        } else {
            lowSinceNs = Long.MIN_VALUE
        }
        if (t - pulseStartNs > (config.maxPulseMs * 1e6f).toLong()) end = true
        if (!end) return null

        inPulse = false
        val peakG = peakMs2 / g
        if (peakG < config.cutThresholdG) return null
        if (lastEventNs != Long.MIN_VALUE && peakNs - lastEventNs < (config.refractoryMs * 1e6f).toLong()) return null

        val entrySpeed = hypot(vBeforeX, vBeforeY)
        val exitSpeed = hypot(vx, vy)
        val opposing = (vBeforeX * peakX + vBeforeY * peakY) < 0.0
        val reversed = (vBeforeX * vx + vBeforeY * vy) < 0.0
        val type = if (opposing && entrySpeed >= config.minEntrySpeedMs) CodType.CUT else CodType.BURST

        var split: Float? = null
        if (type == CodType.CUT) {
            if (lastCutPeakNs != Long.MIN_VALUE) {
                split = (peakNs - lastCutPeakNs) / 1e6f
                splitSumMs += split
                splitN++
            }
            lastCutPeakNs = peakNs
            cutCount++
        } else {
            burstCount++
        }
        lastEventNs = peakNs
        if (peakG > bestPeakG) bestPeakG = peakG

        val heading = Math.toDegrees(atan2(peakY.toDouble(), peakX.toDouble())).toFloat()
        return CutEvent(
            type = type,
            timestampNs = peakNs,
            peakG = peakG,
            headingDeg = heading,
            splitMs = split,
            entrySpeedMs = entrySpeed.toFloat(),
            exitSpeedMs = exitSpeed.toFloat(),
            reversed = reversed,
            pulseDurationMs = (t - pulseStartNs) / 1e6f,
        )
    }

    fun reset() {
        frontEnd.reset()
        rate.reset()
        vx = 0.0; vy = 0.0
        inPulse = false
        startNs = Long.MIN_VALUE
        lastEventNs = Long.MIN_VALUE
        lastCutPeakNs = Long.MIN_VALUE
        cutCount = 0; burstCount = 0; bestPeakG = 0f
        splitSumMs = 0.0; splitN = 0
    }
}
