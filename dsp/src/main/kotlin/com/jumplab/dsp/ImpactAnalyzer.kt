package com.jumplab.dsp

import kotlin.math.max

/** Session tendon-load zone. */
enum class LoadZone { GREEN, YELLOW, RED }

/**
 * Per-landing impact metrics.
 *
 * @property peakLandingG peak |a| (g) in the landing window.
 * @property impactImpulseGs area of |a| above [ImpactConfig.impulseThresholdG] over the window (g·s).
 * @property loadScore per-landing Asphalt Tendon Load contribution (dimensionless "load points").
 */
data class LandingImpact(
    val peakLandingG: Float,
    val impactImpulseGs: Float,
    val loadScore: Float,
)

/** Result of registering a landing with the session tracker. */
data class LoadUpdate(
    val jumpLoad: Float,
    val totalLoad: Float,
    val zone: LoadZone,
    val previousZone: LoadZone,
    /** True exactly once — on the landing that pushes the session from <RED into RED (double-pulse haptic). */
    val crossedIntoRed: Boolean,
    val crossedIntoYellow: Boolean,
    /** Fraction of the red threshold reached (0..∞, 1 = red line). */
    val fractionOfRed: Float,
)

data class ImpactConfig(
    /** Landing window length after ground contact (ms). */
    val windowMs: Float = 80f,
    /** |a| level (g) above which impulse is accumulated. */
    val impulseThresholdG: Float = 2.0f,
    /** Cumulative session load at which the RED (fatigue / joint warning) zone starts. */
    val redZoneThreshold: Float = 600f,
    /** YELLOW starts at this fraction of [redZoneThreshold]. */
    val yellowFraction: Float = 0.6f,
    /** Load points per g·s of impulse. */
    val pointsPerGs: Float = 100f,
    /** Extra multiplier per g of peak above [peakPenaltyStartG] (hard, stiff-legged landings). */
    val peakPenaltyPerG: Float = 0.15f,
    val peakPenaltyStartG: Float = 4.0f,
) {
    init {
        require(windowMs > 0f && redZoneThreshold > 0f && yellowFraction in 0f..1f)
    }
}

/**
 * Asphalt landing-impact analysis + cumulative session "Asphalt Tendon Load Score".
 *
 * Per landing: `load = pointsPerGs · impulse · (1 + peakPenaltyPerG · max(0, peakG − peakPenaltyStartG))`.
 * The session total is a running sum of non-negative contributions, so it is monotonically
 * non-decreasing; zones: GREEN < yellowFraction·red ≤ YELLOW < red ≤ RED.
 */
class ImpactAnalyzer(config: ImpactConfig = ImpactConfig()) {

    var config: ImpactConfig = config
        private set

    var totalLoad: Float = 0f
        private set

    var zone: LoadZone = LoadZone.GREEN
        private set

    var landingCount: Int = 0
        private set

    fun updateConfig(newConfig: ImpactConfig) {
        config = newConfig
        zone = zoneFor(totalLoad)
    }

    /** Computes impact metrics for one landing from a magnitude trace (see [computeLandingImpact]). */
    fun analyzeLanding(timestampsNs: LongArray, magnitudesMs2: FloatArray, contactNs: Long, gravity: Float = Physics.G): LandingImpact =
        computeLandingImpact(timestampsNs, magnitudesMs2, magnitudesMs2.size, contactNs, gravity, config)

    /** Adds a landing to the session total and reports zone transitions. */
    fun register(impact: LandingImpact): LoadUpdate = registerLoad(impact.loadScore)

    fun registerLoad(jumpLoad: Float): LoadUpdate {
        val add = max(0f, jumpLoad)
        val prev = zone
        totalLoad += add
        landingCount++
        zone = zoneFor(totalLoad)
        return LoadUpdate(
            jumpLoad = add,
            totalLoad = totalLoad,
            zone = zone,
            previousZone = prev,
            crossedIntoRed = prev != LoadZone.RED && zone == LoadZone.RED,
            crossedIntoYellow = prev == LoadZone.GREEN && zone != LoadZone.GREEN,
            fractionOfRed = totalLoad / config.redZoneThreshold,
        )
    }

    fun zoneFor(load: Float): LoadZone = when {
        load >= config.redZoneThreshold -> LoadZone.RED
        load >= config.redZoneThreshold * config.yellowFraction -> LoadZone.YELLOW
        else -> LoadZone.GREEN
    }

    fun reset() {
        totalLoad = 0f
        landingCount = 0
        zone = LoadZone.GREEN
    }

    companion object {
        /**
         * Pure per-landing computation over the first [count] entries of parallel arrays
         * (timestamps ascending). Integrates (|a|/g − threshold)⁺ with the trapezoid rule over
         * [contactNs, contactNs + windowMs].
         */
        fun computeLandingImpact(
            timestampsNs: LongArray,
            magnitudesMs2: FloatArray,
            count: Int,
            contactNs: Long,
            gravity: Float,
            config: ImpactConfig,
        ): LandingImpact {
            val endNs = contactNs + (config.windowMs * 1e6f).toLong()
            var peak = 0f
            var impulse = 0.0
            var prevT = Long.MIN_VALUE
            var prevExcess = 0.0
            for (i in 0 until count) {
                val t = timestampsNs[i]
                if (t < contactNs || t > endNs) continue
                val g = magnitudesMs2[i] / gravity
                if (g > peak) peak = g
                val excess = max(0.0, (g - config.impulseThresholdG).toDouble())
                if (prevT != Long.MIN_VALUE) {
                    impulse += 0.5 * (excess + prevExcess) * (t - prevT) * 1e-9
                }
                prevT = t
                prevExcess = excess
            }
            val penalty = 1f + config.peakPenaltyPerG * max(0f, peak - config.peakPenaltyStartG)
            val load = (config.pointsPerGs * impulse * penalty).toFloat()
            return LandingImpact(peakLandingG = peak, impactImpulseGs = impulse.toFloat(), loadScore = load)
        }
    }
}
