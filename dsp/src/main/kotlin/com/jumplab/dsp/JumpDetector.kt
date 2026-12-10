package com.jumplab.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Jump detection strategy. */
enum class DetectionMode {
    /** Hands on hips / chest counter-movement jump: requires unweighting dip + clean free-fall. */
    STRICT_CMJ,

    /** Approach / arm-swing / dunk attempts: tolerant of wrist swing, shockwave-assisted landing detection. */
    FREE_APPROACH,
}

/** Real-time state machine states. */
enum class JumpState { IDLE, UNWEIGHTING, TAKEOFF, AIRBORNE, LANDING_IMPACT, COOLDOWN }

enum class RejectionReason {
    FLIGHT_TOO_SHORT,
    FLIGHT_TOO_LONG,
    NO_TAKEOFF_IMPULSE,
    NO_LANDING_SPIKE,
    DIRTY_FREEFALL,
    LOW_CONFIDENCE,
    BUFFER_OVERRUN,
}

/** Diagnostics for a candidate that failed the false-positive guards. */
data class JumpRejection(
    val reason: RejectionReason,
    val timestampNs: Long,
    val flightTimeMs: Float?,
    val detail: String,
)

/**
 * A detected, validated jump.
 *
 * @property heightCm calibrated jump height (cm) = calibrationFactor · g·t²/8 (t after tuck compensation).
 * @property flightTimeMs measured take-off → ground-contact time (ms), from sensor timestamps.
 * @property peakTakeoffG peak (low-pass) world-vertical specific force during propulsion (g).
 * @property peakLandingG peak raw |a| during the landing window (g).
 * @property asphaltLoadScore this landing's Asphalt Tendon Load contribution (load points).
 * @property confidenceScore 0..1 quality of the detection.
 * @property timestampMs ground-contact time on the **sensor clock** (elapsed-realtime ms). The app
 *   layer maps it to wall-clock for storage.
 */
data class JumpResult(
    val heightCm: Float,
    val flightTimeMs: Float,
    val peakTakeoffG: Float,
    val peakLandingG: Float,
    val asphaltLoadScore: Float,
    val confidenceScore: Float,
    val mode: DetectionMode,
    val timestampMs: Long,
    val takeoffTimestampNs: Long,
    val landingTimestampNs: Long,
    val impactImpulseGs: Float,
    /** Take-off velocity from impulse–momentum integration (m/s) — cross-check of the flight-time method. */
    val impulseTakeoffVelocityMs: Float,
    /** Height before calibration factor (but after tuck compensation), cm. */
    val rawHeightCm: Float,
    /** Auto-classified takeoff style from the 500 ms pre-takeoff window. */
    val jumpType: JumpType = JumpType.STANDING,
    /** True when excessive >15Hz accelerometer chatter suggests a loose watch strap. */
    val looseStrapSuspected: Boolean = false,
)

/**
 * Tunables. Use [strictCmj] / [freeApproach] / [forMode] for validated defaults.
 * All "G" thresholds are in multiples of the device gravity baseline.
 */
data class JumpDetectorConfig(
    val mode: DetectionMode,
    val calibrationFactor: Float = 1.0f,
    val tuckCompensationMs: Float = 0f,
    val minFlightMs: Float = 200f,
    val maxFlightMs: Float = 950f,
    /** Low-pass cut-off for COM-tracking state decisions (Hz). */
    val comLowPassHz: Float = 20f,
    val nominalSampleRateHz: Float = 200f,
    /** Countermovement dip: filtered vertical specific force < 1 − this (g). */
    val unweightingDipG: Float,
    val requireCountermovement: Boolean,
    /** Concentric push: filtered vertical specific force > 1 + this (g). */
    val takeoffPushG: Float,
    /** Minimum peak propulsion force (g) required before free-fall is accepted. */
    val minPeakTakeoffG: Float,
    /** Free-fall entry: filtered vertical specific force (or |a| if enabled) below this (g). */
    val freefallEnterG: Float,
    val useMagnitudeFreefall: Boolean,
    /** Landing shockwave: raw |a| ≥ this (g). */
    val landingSpikeG: Float,
    /** High-frequency shockwave alternative: high-passed |a| ≥ [shockJerkG] while raw |a| ≥ [shockMinG]. */
    val useShockwaveDetector: Boolean,
    val shockJerkG: Float = 1.8f,
    val shockMinG: Float = 2.2f,
    /** While airborne, filtered vertical > this (g) for [softExitMs] without a spike ⇒ no clean landing. */
    val softExitG: Float,
    val softExitMs: Float = 40f,
    /** Free-fall quality: share of flight samples below baseline + band (g). */
    val freefallQualityBandG: Float,
    val minFreefallFraction: Float,
    /** Free-fall plateau must sit within this of 0 g. */
    val maxFreefallBaselineG: Float,
    val maxUnweightingMs: Float = 1300f,
    /** After the last push sample, free-fall must start within this window. */
    val maxPushToFlightMs: Float = 450f,
    val impactWindowMs: Float = 80f,
    val impactThresholdG: Float = 2.0f,
    val cooldownMs: Float = 300f,
    val rejectCooldownMs: Float = 90f,
    val warmupMs: Float = 300f,
    val minConfidence: Float = 0.15f,
    val historySeconds: Float = 4f,
) {
    init {
        require(calibrationFactor > 0f) { "calibrationFactor must be > 0" }
        require(minFlightMs in 0f..maxFlightMs) { "invalid flight window" }
    }

    val impactConfig: ImpactConfig get() = ImpactConfig(windowMs = impactWindowMs, impulseThresholdG = impactThresholdG)

    companion object {
        fun strictCmj(calibrationFactor: Float = 1f, tuckCompensationMs: Float = 0f) = JumpDetectorConfig(
            mode = DetectionMode.STRICT_CMJ,
            calibrationFactor = calibrationFactor,
            tuckCompensationMs = tuckCompensationMs,
            unweightingDipG = 0.12f,
            requireCountermovement = false, // allow both clean CMJ dip and fast concentric push without missing jumps
            takeoffPushG = 0.25f,
            minPeakTakeoffG = 1.32f,
            freefallEnterG = 0.48f,
            useMagnitudeFreefall = true,
            landingSpikeG = 2.2f,
            useShockwaveDetector = true,
            shockJerkG = 1.2f,
            shockMinG = 1.7f,
            softExitG = 0.95f,
            softExitMs = 70f,
            freefallQualityBandG = 0.50f,
            minFreefallFraction = 0.65f,
            maxFreefallBaselineG = 0.48f,
        )

        fun freeApproach(calibrationFactor: Float = 1f, tuckCompensationMs: Float = 0f) = JumpDetectorConfig(
            mode = DetectionMode.FREE_APPROACH,
            calibrationFactor = calibrationFactor,
            tuckCompensationMs = tuckCompensationMs,
            unweightingDipG = 0.15f,
            requireCountermovement = false,
            takeoffPushG = 0.22f,
            minPeakTakeoffG = 1.25f,
            freefallEnterG = 0.72f,
            useMagnitudeFreefall = true,
            landingSpikeG = 1.85f,
            useShockwaveDetector = true,
            shockJerkG = 0.85f,
            shockMinG = 1.50f,
            softExitG = 1.08f,
            softExitMs = 110f,
            freefallQualityBandG = 0.75f,
            minFreefallFraction = 0.50f,
            maxFreefallBaselineG = 0.75f,
        )

        fun forMode(mode: DetectionMode, calibrationFactor: Float = 1f, tuckCompensationMs: Float = 0f) = when (mode) {
            DetectionMode.STRICT_CMJ -> strictCmj(calibrationFactor, tuckCompensationMs)
            DetectionMode.FREE_APPROACH -> freeApproach(calibrationFactor, tuckCompensationMs)
        }
    }
}

/**
 * Real-time vertical-jump detector.
 *
 * ```
 * IDLE ─dip─▶ UNWEIGHTING ─push─▶ TAKEOFF ─free-fall─▶ AIRBORNE ─shockwave─▶ LANDING_IMPACT ─80 ms─▶ COOLDOWN ─▶ IDLE
 *   └──────────(FREE_APPROACH: push)──────▲
 * ```
 *
 * The state machine only *gates* candidates in real time. When the landing window has been
 * captured, a retrospective analysis over the buffered world-vertical trace measures the flight
 * time precisely:
 * - **Take-off** = least-squares fit of the final force-decay ramp (0.6 g → ~0.15 g) extrapolated
 *   to the measured free-fall plateau.
 * - **Ground contact** = first steep rising segment of the landing edge extrapolated back to the
 *   free-fall plateau.
 * Both use raw (unfiltered) samples and sub-sample interpolation, so filter group delay cancels
 * and 100 Hz streams still resolve ≈1 ms.
 *
 * False-positive guards: flight ∈ [minFlightMs, maxFlightMs]; minimum propulsion peak before
 * free-fall; clean landing spike; free-fall plateau quality; minimum confidence.
 *
 * Not thread-safe: feed from a single (background) thread.
 */
class JumpDetector(
    config: JumpDetectorConfig = JumpDetectorConfig.strictCmj(),
    private val frontEnd: WorldFrameEstimator = WorldFrameEstimator(),
) {
    var config: JumpDetectorConfig = config
        private set

    var state: JumpState = JumpState.IDLE
        private set

    var jumpsDetected: Int = 0
        private set
    var rejectionsCount: Int = 0
        private set
    var lastRejection: JumpRejection? = null
        private set
    var rejectionListener: ((JumpRejection) -> Unit)? = null

    val measuredSampleRateHz: Float get() = rate.rateHz

    private val rate = SampleRateEstimator()
    private var sinceRateCheck = 0
    private val comLpf = ButterworthFilter.lowPass(config.comLowPassHz, config.nominalSampleRateHz)
    private val magLpf = ButterworthFilter.lowPass(config.comLowPassHz, config.nominalSampleRateHz)
    private val shockHpf = ButterworthFilter.highPass(15f, config.nominalSampleRateHz)
    private val strapChatterStats = SlidingWindowStats(40)

    private val history = WorldHistory(capacityFor(config))

    private var startNs = Long.MIN_VALUE
    private var stateEnterNs = 0L
    private var movementStartIdx = 0L
    private var peakTakeoffG = 0f
    private var lastPushNs = 0L
    private var freefallIdx = 0L
    private var airborneEnterNs = 0L
    private var minFlightG = 1f
    private var softSinceNs = Long.MIN_VALUE
    private var landingDetectIdx = 0L
    private var landingDetectNs = 0L
    private var cooldownUntilNs = 0L
    private var pendingFreeLandingIdx = -1L
    private var pendingFreeLandingNs = 0L
    private var gravity = Physics.G

    // Scratch buffers (no per-jump allocation churn on the sensor thread).
    private var scratchF = FloatArray(512)
    private var scratchT = LongArray(512)

    /** Updates calibration / mode. Resets the state machine if the mode changes. */
    fun updateConfig(newConfig: JumpDetectorConfig) {
        val modeChanged = newConfig.mode != config.mode
        config = newConfig
        comLpf.configure(newConfig.comLowPassHz, comLpf.sampleRateHz)
        magLpf.configure(newConfig.comLowPassHz, magLpf.sampleRateHz)
        if (modeChanged) {
            state = JumpState.IDLE
            pendingFreeLandingIdx = -1L
        }
    }

    fun reset() {
        frontEnd.reset()
        rate.reset()
        history.clear()
        strapChatterStats.clear()
        state = JumpState.IDLE
        startNs = Long.MIN_VALUE
        pendingFreeLandingIdx = -1L
        pendingFreeLandingNs = 0L
        cooldownUntilNs = 0L
        jumpsDetected = 0
        rejectionsCount = 0
        lastRejection = null
    }

    /** Feeds one raw IMU sample through the internal Madgwick front-end. */
    fun process(sample: ImuSample): JumpResult? = processWorld(frontEnd.update(sample))

    /** Feeds one world-frame sample (when the front-end is shared with other detectors). */
    fun processWorld(ws: WorldSample): JumpResult? {
        val t = ws.timestampNs
        rate.update(t)
        if (++sinceRateCheck >= 32) {
            sinceRateCheck = 0
            val hz = rate.rateHz
            if (hz > 0f) {
                comLpf.adaptSampleRate(hz)
                magLpf.adaptSampleRate(hz)
                shockHpf.adaptSampleRate(hz)
            }
        }
        if (ws.gap) {
            comLpf.reset(ws.wz)
            magLpf.reset(ws.magnitude)
            shockHpf.reset(ws.magnitude)
            state = JumpState.IDLE
            pendingFreeLandingIdx = -1L
        }
        gravity = ws.gravity
        val vF = comLpf.filter(ws.wz)
        val magF = magLpf.filter(ws.magnitude)
        val shock = shockHpf.filter(ws.magnitude)
        strapChatterStats.add(shock / gravity)
        val hMag = kotlin.math.hypot(ws.wx, ws.wy)
        val idx = history.push(t, ws.wz, vF, ws.magnitude, magF, hMag, ws.gyroNormRadS)

        if (startNs == Long.MIN_VALUE) startNs = t
        if (t - startNs < ms(config.warmupMs)) return null

        if (config.mode == DetectionMode.FREE_APPROACH) {
            return processFreeApproachWorld(idx, t, vF / gravity, magF / gravity, ws.magnitude / gravity, shock / gravity)
        }

        val g = gravity
        val vG = vF / g
        val magFG = magF / g
        val rawMagG = ws.magnitude / g
        val cfg = config

        when (state) {
            JumpState.IDLE -> {
                if (!cfg.requireCountermovement && vG > 1f + cfg.takeoffPushG) {
                    movementStartIdx = idx
                    enterTakeoff(t, vG)
                } else if (vG < 1f - cfg.unweightingDipG) {
                    enter(JumpState.UNWEIGHTING, t)
                    movementStartIdx = idx
                }
            }

            JumpState.UNWEIGHTING -> {
                when {
                    vG > 1f + cfg.takeoffPushG -> enterTakeoff(t, vG)
                    isFreefall(vG, magFG) -> {
                        reject(RejectionReason.NO_TAKEOFF_IMPULSE, t, null, "free-fall without propulsion")
                        enterCooldown(t, cfg.rejectCooldownMs)
                    }
                    t - stateEnterNs > ms(cfg.maxUnweightingMs) -> enter(JumpState.IDLE, t)
                }
            }

            JumpState.TAKEOFF -> {
                if (vG > peakTakeoffG) peakTakeoffG = vG
                if (vG > 1f + cfg.takeoffPushG) lastPushNs = t
                if (isFreefall(vG, magFG)) {
                    if (peakTakeoffG < cfg.minPeakTakeoffG) {
                        reject(RejectionReason.NO_TAKEOFF_IMPULSE, t, null, "peak push %.2fg < %.2fg".format(peakTakeoffG, cfg.minPeakTakeoffG))
                        enterCooldown(t, cfg.rejectCooldownMs)
                    } else {
                        enter(JumpState.AIRBORNE, t)
                        freefallIdx = idx
                        airborneEnterNs = t
                        minFlightG = min(vG, magFG)
                        softSinceNs = Long.MIN_VALUE
                    }
                } else if (t - lastPushNs > ms(cfg.maxPushToFlightMs)) {
                    enter(JumpState.IDLE, t)
                }
            }

            JumpState.AIRBORNE -> {
                val curMin = min(vG, magFG)
                if (curMin < minFlightG) minFlightG = curMin
                val elapsedAirNs = t - airborneEnterNs
                val spike = elapsedAirNs >= ms(160f) && (
                    rawMagG >= cfg.landingSpikeG ||
                        (cfg.useShockwaveDetector && shock / g >= cfg.shockJerkG && rawMagG >= cfg.shockMinG)
                    )
                if (spike) {
                    enter(JumpState.LANDING_IMPACT, t)
                    landingDetectIdx = idx
                    landingDetectNs = t
                } else {
                    if (vG > cfg.softExitG) {
                        if (softSinceNs == Long.MIN_VALUE) {
                            softSinceNs = t
                        } else if (t - softSinceNs >= ms(cfg.softExitMs)) {
                            reject(RejectionReason.NO_LANDING_SPIKE, t, (softSinceNs - airborneEnterNs) / 1e6f, "no landing shockwave")
                            enterCooldown(t, cfg.rejectCooldownMs)
                        }
                    } else {
                        softSinceNs = Long.MIN_VALUE
                    }
                    if (state == JumpState.AIRBORNE && elapsedAirNs > ms(cfg.maxFlightMs + 150f)) {
                        reject(RejectionReason.FLIGHT_TOO_LONG, t, elapsedAirNs / 1e6f, "no landing within max flight")
                        enterCooldown(t, cfg.rejectCooldownMs)
                    }
                }
            }

            JumpState.LANDING_IMPACT -> {
                if (t - landingDetectNs >= ms(cfg.impactWindowMs)) {
                    val result = finalizeCandidate(idx)
                    return if (result != null) {
                        jumpsDetected++
                        enterCooldown(t, cfg.cooldownMs)
                        result
                    } else {
                        enterCooldown(t, cfg.rejectCooldownMs)
                        null
                    }
                }
            }

            JumpState.COOLDOWN -> if (t >= cooldownUntilNs) enter(JumpState.IDLE, t)
        }
        return null
    }

    /**
     * Landing-Anchored Backward Flight-Valley detector for [DetectionMode.FREE_APPROACH].
     *
     * Why this works dramatically better on a wrist during real basketball approach/dunk jumps:
     * 1. Approach running steps never hijack or put the state machine into a blind cooldown right
     *    before the real takeoff.
     * 2. Mid-air arm-swing / rim-reach centripetal acceleration never aborts flight early.
     * 3. Whenever a landing shockwave occurs, we wait [impactWindowMs] (80 ms) to verify real
     *    post-impact ground support (rejecting mid-air backboard/rim slaps!), then scan backward
     *    over the buffered history to locate the complete ballistic flight valley and preceding
     *    takeoff/arm-swing peak.
     */
    private fun processFreeApproachWorld(
        idx: Long,
        t: Long,
        vG: Float,
        magFG: Float,
        rawMagG: Float,
        shockG: Float,
    ): JumpResult? {
        val cfg = config

        // Only apply cooldown AFTER a validated jump (never after a rejected running stride!).
        if (t < cooldownUntilNs) {
            state = JumpState.COOLDOWN
            pendingFreeLandingIdx = -1L
            return null
        }

        // Track live state purely for UI telemetry (does not gate detection).
        state = when {
            pendingFreeLandingIdx >= 0L -> JumpState.LANDING_IMPACT
            min(vG, magFG) < 0.60f -> JumpState.AIRBORNE
            max(vG, magFG) > 1.25f -> JumpState.TAKEOFF
            else -> JumpState.IDLE
        }

        val isLandingSpike = rawMagG >= cfg.landingSpikeG ||
            (cfg.useShockwaveDetector && shockG >= cfg.shockJerkG && rawMagG >= cfg.shockMinG)

        if (pendingFreeLandingIdx < 0L) {
            if (isLandingSpike) {
                pendingFreeLandingIdx = idx
                pendingFreeLandingNs = t
                state = JumpState.LANDING_IMPACT
            }
            return null
        }

        // Wait impactWindowMs after landing shockwave onset so full impact + ground support are buffered.
        if (t - pendingFreeLandingNs >= ms(cfg.impactWindowMs)) {
            val ldet = pendingFreeLandingIdx
            pendingFreeLandingIdx = -1L
            val result = analyzeFreeApproachLanding(ldet, idx)
            if (result != null) {
                jumpsDetected++
                enterCooldown(t, cfg.cooldownMs)
                return result
            }
            state = JumpState.IDLE
        }
        return null
    }

    /**
     * Retrospective landing-anchored analysis for [DetectionMode.FREE_APPROACH].
     */
    private fun analyzeFreeApproachLanding(ldet: Long, nowIdx: Long): JumpResult? {
        val h = history
        val cfg = config
        val g = gravity
        val oldest = h.oldestIndex()
        if (!h.contains(ldet)) return null

        // Step A: Verify real post-impact ground support (filters out brief mid-air backboard/rim slaps).
        var postSum = 0.0
        var postPeakG = 0f
        var postCnt = 0
        run {
            var k = ldet
            while (k <= nowIdx) {
                val mg = h.mag(k) / g
                postSum += mg
                if (mg > postPeakG) postPeakG = mg
                postCnt++
                k++
            }
        }
        val postMeanG = if (postCnt > 0) (postSum / postCnt).toFloat() else 0f
        if (postPeakG < cfg.landingSpikeG && postMeanG < 1.10f) return null
        if (postMeanG < 0.95f) {
            // Still in free-fall right after spike -> mid-air backboard/rim touch, not ground landing!
            return null
        }

        // Step B: Walk slightly backward from the landing spike to find the onset of the landing rise
        // (where low-pass support signal drops below 0.90g entering the flight valley).
        // Using abs(vf) prevents an inverted/drifted quaternion (-1g) from masquerading as freefall.
        fun supportG(k: Long): Float {
            val mg = h.magF(k) / g
            if (mg >= 1.25f) return mg
            return min(abs(h.vf(k)) / g, mg)
        }
        var iLand = ldet
        val backLimitLand = h.t(ldet) - ms(110f)
        while (iLand > oldest && h.t(iLand) >= backLimitLand && supportG(iLand) >= 0.88f) {
            iLand--
        }
        if (supportG(iLand) >= 0.88f) {
            // No low-G flight valley immediately before this spike (e.g., walking/dribbling slap).
            return null
        }

        // Step C: Trace backward across the entire ballistic flight valley.
        // Stop immediately on a hard propulsion wall (magF >= 1.25g) or sustained >= 0.88g (>= 55ms).
        var cursor = iLand
        var valleyStart = iLand
        var highStartNs = Long.MIN_VALUE
        val maxSearchBackNs = h.t(iLand) - ms(cfg.maxFlightMs + 220f)
        var minSupportG = supportG(iLand)
        var minRawMagG = h.mag(iLand) / g
        while (cursor > oldest && h.t(cursor) >= maxSearchBackNs) {
            val sg = supportG(cursor)
            val rmg = h.mag(cursor) / g
            if (sg < minSupportG) minSupportG = sg
            if (rmg < minRawMagG) minRawMagG = rmg

            if (sg < 0.88f) {
                valleyStart = cursor
                highStartNs = Long.MIN_VALUE
            } else {
                if (highStartNs == Long.MIN_VALUE) {
                    highStartNs = h.t(cursor)
                } else if (highStartNs - h.t(cursor) >= ms(55f)) {
                    // Sustained >= 0.88g for >= 55ms -> reached the takeoff propulsion wall!
                    break
                }
            }
            cursor--
        }

        val approxFlightMs = (h.t(iLand) - h.t(valleyStart)) / 1e6f
        if (approxFlightMs < cfg.minFlightMs - 40f) {
            reject(RejectionReason.FLIGHT_TOO_SHORT, h.t(iLand), approxFlightMs, "valley %.0f ms".format(approxFlightMs))
            return null
        }
        if (approxFlightMs > cfg.maxFlightMs + 120f) {
            reject(RejectionReason.FLIGHT_TOO_LONG, h.t(iLand), approxFlightMs, "valley %.0f ms".format(approxFlightMs))
            return null
        }

        // Step D: Newton's 2nd Law Free-Fall Verification over the central 60% of the valley.
        // While feet are on the ground (dribbling/walking), mean(worldAz) ≈ 1.0g.
        // During true ballistic flight, mean(worldAz) ≈ 0g even with aggressive wrist arm-swing!
        val valleyN = (iLand - valleyStart).toInt()
        if (valleyN < 6) return null
        val coreA = valleyStart + valleyN / 5
        val coreB = iLand - valleyN / 5
        val coreN = (coreB - coreA + 1).toInt().coerceAtLeast(1)
        ensureScratch(coreN)

        var vSum = 0.0
        for (k in 0 until coreN) {
            val v = h.v(coreA + k)
            scratchF[k] = v
            vSum += v
        }
        val vMeanG = (vSum / coreN / g).toFloat()
        val vBaseline = median(scratchF, coreN)
        for (k in 0 until coreN) scratchF[k] = abs(scratchF[k] - vBaseline)
        val vSigma = 1.4826f * median(scratchF, coreN)

        var mSum = 0.0
        for (k in 0 until coreN) {
            val m = h.mag(coreA + k)
            scratchF[k] = m
            mSum += m
        }
        val magMeanG = (mSum / coreN / g).toFloat()
        val magBaseline = median(scratchF, coreN)
        for (k in 0 until coreN) scratchF[k] = abs(scratchF[k] - magBaseline)
        val magSigma = 1.4826f * median(scratchF, coreN)

        // Require true low-gravity ballistic flight (accepts either clean worldAz or clean |a|).
        val cleanWorldFlight = vMeanG < 0.50f && (vBaseline / g) < 0.50f && minSupportG < 0.45f
        val cleanMagFlight = magMeanG < 0.58f && (magBaseline / g) < 0.58f && minRawMagG < 0.45f
        if (!cleanWorldFlight && !cleanMagFlight) {
            reject(
                RejectionReason.DIRTY_FREEFALL,
                h.t(iLand),
                approxFlightMs,
                "vMean=%.2fg magMean=%.2fg minG=%.2fg".format(vMeanG, magMeanG, minSupportG),
            )
            return null
        }

        // Step E: Require a real takeoff propulsion / arm-swing peak in the 450 ms before valleyStart.
        val pushSearchStartNs = h.t(valleyStart) - ms(450f)
        var peakPushG = 0f
        var peakPushIdx = valleyStart
        var p = valleyStart
        while (p > oldest && h.t(p) >= pushSearchStartNs) {
            val pg = max(h.vf(p), h.magF(p)) / g
            if (pg > peakPushG) {
                peakPushG = pg
                peakPushIdx = p
            }
            p--
        }
        if (peakPushG < cfg.minPeakTakeoffG) {
            reject(RejectionReason.NO_TAKEOFF_IMPULSE, h.t(iLand), approxFlightMs, "peakPush %.2fg".format(peakPushG))
            return null
        }

        // Step F: Exact sub-sample takeoff & landing edge measurement.
        // Pick the cleaner channel between worldAz and a_total for edge regression.
        val useTotalMag = !cleanWorldFlight || (abs(vBaseline) > 0.35f * g || vSigma > 0.30f * g)
        fun sig(k: Long): Float = if (useTotalMag) h.mag(k) else h.v(k)
        val baseline = if (useTotalMag) magBaseline else vBaseline
        val sigma = if (useTotalMag) magSigma else vSigma
        val target = if (useTotalMag) baseline.coerceIn(0f, 0.35f * g) else baseline.coerceIn(-0.15f * g, 0.15f * g)

        val refNs = h.t(valleyStart)
        fun sec(k: Long): Double = (h.t(k) - refNs) * 1e-9

        // Landing edge: extrapolate rising shockwave back to freefall plateau.
        val hiL = if (useTotalMag) max(g, baseline + max(0.55f * g, 3.5f * sigma)) else baseline + max(0.50f * g, 4f * sigma)
        var iEdge = iLand
        while (iEdge < nowIdx && sig(iEdge) < hiL) iEdge++
        while (iEdge - 1 > valleyStart && sig(iEdge - 1) >= hiL) iEdge--
        val tLandS: Double = run {
            val t0 = sec(iEdge - 1)
            val t1 = sec(iEdge)
            val v0 = sig(iEdge - 1).toDouble()
            val v1 = sig(iEdge).toDouble()
            val dt = t1 - t0
            val est = if (v1 - v0 > 1e-6) t0 + (target - v0) / (v1 - v0) * dt else t0
            est.coerceIn(t0 - dt, t1)
        }

        // Takeoff edge: after peakPushIdx, find force decay ramp to freefall plateau.
        val tTakeoffS: Double = if (useTotalMag) {
            var cross1g = peakPushIdx
            while (cross1g < iEdge && sig(cross1g) >= g) cross1g++
            val loT = baseline + max(0.15f * g, 2.5f * sigma)
            var crossLo = cross1g
            while (crossLo < iEdge && sig(crossLo) > loT) crossLo++
            if (crossLo > cross1g && crossLo <= iEdge) {
                var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
                var cnt = 0
                var m = max(peakPushIdx, cross1g - 1)
                while (m <= crossLo) {
                    val x = sec(m); val y = sig(m).toDouble()
                    sx += x; sy += y; sxx += x * x; sxy += x * y
                    cnt++
                    m++
                }
                val den = cnt * sxx - sx * sx
                val slope = if (cnt >= 2 && abs(den) > 1e-18) (cnt * sxy - sx * sy) / den else 0.0
                val lo = sec(cross1g)
                val hi = sec(crossLo) + (sec(crossLo) - sec(max(cross1g, crossLo - 1))) * 2
                if (slope < -1e-6) {
                    val icpt = (sy - slope * sx) / cnt
                    ((target - icpt) / slope).coerceIn(lo, hi)
                } else {
                    sec(crossLo)
                }
            } else {
                sec(valleyStart)
            }
        } else {
            val hiT = baseline + 0.60f * g
            val loT = baseline + max(0.15f * g, 3f * sigma)
            var j1 = valleyStart
            while (j1 > oldest && h.v(j1) < hiT && refNs - h.t(j1) < ms(350f)) j1--
            var j2 = j1 + 1
            while (j2 < iEdge && h.v(j2) > loT) j2++
            var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
            var cnt = 0
            var m = j1
            while (m <= j2) {
                val x = sec(m); val y = h.v(m).toDouble()
                sx += x; sy += y; sxx += x * x; sxy += x * y
                cnt++
                m++
            }
            val den = cnt * sxx - sx * sx
            val slope = if (cnt >= 2 && abs(den) > 1e-18) (cnt * sxy - sx * sy) / den else 0.0
            val lo = sec(j1)
            val hi = sec(j2) + (sec(j2) - sec(max(j1, j2 - 1))) * 2
            if (slope < -1e-6) {
                val icpt = (sy - slope * sx) / cnt
                ((target - icpt) / slope).coerceIn(lo, hi)
            } else {
                sec(valleyStart)
            }
        }

        val flightS = tLandS - tTakeoffS
        val flightMs = (flightS * 1000.0).toFloat()
        val landNs = refNs + (tLandS * 1e9).toLong()
        val takeoffNs = refNs + (tTakeoffS * 1e9).toLong()

        if (flightMs < cfg.minFlightMs) {
            reject(RejectionReason.FLIGHT_TOO_SHORT, landNs, flightMs, "flight %.0f ms < %.0f".format(flightMs, cfg.minFlightMs))
            return null
        }
        if (flightMs > cfg.maxFlightMs) {
            reject(RejectionReason.FLIGHT_TOO_LONG, landNs, flightMs, "flight %.0f ms > %.0f".format(flightMs, cfg.maxFlightMs))
            return null
        }

        // Step G: Auto-Jump Classifier (500ms pre-takeoff horizontal acceleration & gyro asymmetry).
        var peakHorizG = 0f
        var sumHorizSq = 0.0
        var horizCnt = 0
        var peakGyro = 0f
        val pre500Ns = takeoffNs - ms(500f)
        run {
            var q = valleyStart
            while (q > oldest && h.t(q) >= pre500Ns) {
                val hg = h.hMag(q) / g
                if (hg > peakHorizG) peakHorizG = hg
                sumHorizSq += hg * hg
                horizCnt++
                val gy = h.gyro(q)
                if (gy > peakGyro) peakGyro = gy
                q--
            }
        }
        val horizRmsG = if (horizCnt > 0) kotlin.math.sqrt(sumHorizSq / horizCnt).toFloat() else 0f
        val jumpType = JumpAnalytics.classifyJumpType(
            mode = cfg.mode,
            peakHorizontalG = peakHorizG,
            horizontalRmsG = horizRmsG,
            peakGyroAsymmetryRadS = peakGyro,
        )

        // Step H: Landing impact impulse + loose-strap detection.
        val winEndNs = landNs + ms(cfg.impactWindowMs)
        var cnt = 0
        run {
            var k = iEdge - 2
            while (k <= nowIdx) {
                if (h.contains(k) && h.t(k) >= landNs - ms(10f) && h.t(k) <= winEndNs) cnt++
                k++
            }
            ensureScratch(cnt)
            var w = 0
            k = iEdge - 2
            while (k <= nowIdx) {
                if (h.contains(k) && h.t(k) >= landNs - ms(10f) && h.t(k) <= winEndNs) {
                    scratchT[w] = h.t(k)
                    scratchF[w] = h.mag(k)
                    w++
                }
                k++
            }
        }
        val impact = ImpactAnalyzer.computeLandingImpact(scratchT, scratchF, cnt, landNs, g, cfg.impactConfig)
        val peakLandingG = max(impact.peakLandingG, postPeakG)
        val looseStrap = JumpAnalytics.isStrapLooseSuspected(
            highFreqRmsG = strapChatterStats.rms,
            peakLandingG = peakLandingG,
            flightSigmaG = sigma / g,
        )

        val effFlightS = (flightS - cfg.tuckCompensationMs / 1000.0).coerceAtLeast(0.0)
        val rawHeightCm = (Physics.heightFromFlightTime(effFlightS) * 100.0).toFloat()
        val heightCm = rawHeightCm * cfg.calibrationFactor
        val vFlight = Physics.takeoffVelocityFromFlightTime(flightS).toFloat()
        val conf = (0.65f + 0.35f * (1f - min(1f, abs(minSupportG) / 0.5f))).clamp01()

        return JumpResult(
            heightCm = heightCm,
            flightTimeMs = flightMs,
            peakTakeoffG = peakPushG,
            peakLandingG = peakLandingG,
            asphaltLoadScore = impact.loadScore,
            confidenceScore = conf,
            mode = cfg.mode,
            timestampMs = landNs / 1_000_000L,
            takeoffTimestampNs = takeoffNs,
            landingTimestampNs = landNs,
            impactImpulseGs = impact.impactImpulseGs,
            impulseTakeoffVelocityMs = vFlight,
            rawHeightCm = rawHeightCm,
            jumpType = jumpType,
            looseStrapSuspected = looseStrap,
        )
    }

    // ---------------------------------------------------------------------------------------------

    private fun isFreefall(vG: Float, magFG: Float): Boolean =
        vG < config.freefallEnterG || (config.useMagnitudeFreefall && magFG < config.freefallEnterG)

    private fun enter(s: JumpState, t: Long) {
        state = s
        stateEnterNs = t
    }

    private fun enterTakeoff(t: Long, vG: Float) {
        enter(JumpState.TAKEOFF, t)
        peakTakeoffG = vG
        lastPushNs = t
    }

    private fun enterCooldown(t: Long, durMs: Float) {
        enter(JumpState.COOLDOWN, t)
        cooldownUntilNs = t + ms(durMs)
    }

    private fun reject(reason: RejectionReason, t: Long, flightMs: Float?, detail: String) {
        val r = JumpRejection(reason, t, flightMs, detail)
        lastRejection = r
        rejectionsCount++
        rejectionListener?.invoke(r)
    }

    /** Retrospective precise measurement + guards. Returns null (and records a rejection) on failure. */
    private fun finalizeCandidate(nowIdx: Long): JumpResult? {
        val h = history
        val cfg = config
        val g = gravity
        val tdet = freefallIdx
        val ldet = landingDetectIdx
        if (!h.contains(tdet) || !h.contains(ldet)) {
            reject(RejectionReason.BUFFER_OVERRUN, h.t(nowIdx), null, "history overrun")
            return null
        }
        val n = (ldet - tdet).toInt()
        if (n < 2) {
            reject(RejectionReason.FLIGHT_TOO_SHORT, h.t(ldet), (h.t(ldet) - h.t(tdet)) / 1e6f, "landing immediately after free-fall entry")
            return null
        }

        // 1) Free-fall plateau (robust): in FREE_APPROACH, automatically pick the cleaner channel
        //    between worldAz (immune to horizontal centripetal arm swing) and a_total (immune to fast
        //    wrist quaternion lag).
        var coreA = tdet + n / 5
        var coreB = ldet - n / 5
        if (coreB <= coreA) { coreA = tdet; coreB = ldet - 1 }
        val coreN = (coreB - coreA + 1).toInt()
        ensureScratch(coreN)

        for (k in 0 until coreN) scratchF[k] = h.v(coreA + k)
        val vBaseline = median(scratchF, coreN)
        for (k in 0 until coreN) scratchF[k] = abs(scratchF[k] - vBaseline)
        val vSigma = 1.4826f * median(scratchF, coreN)

        val useTotalMag = cfg.mode == DetectionMode.FREE_APPROACH &&
            (abs(vBaseline) > 0.35f * g || vSigma > 0.28f * g)
        fun sig(idx: Long): Float = if (useTotalMag) h.mag(idx) else h.v(idx)

        val baseline: Float
        val sigma: Float
        if (useTotalMag) {
            for (k in 0 until coreN) scratchF[k] = h.mag(coreA + k)
            baseline = median(scratchF, coreN)
            for (k in 0 until coreN) scratchF[k] = abs(scratchF[k] - baseline)
            sigma = 1.4826f * median(scratchF, coreN)
        } else {
            baseline = vBaseline
            sigma = vSigma
        }
        val target = if (useTotalMag) {
            baseline.coerceIn(0f, 0.35f * g)
        } else {
            baseline.coerceIn(-0.15f * g, 0.15f * g)
        }

        val refNs = h.t(tdet)
        fun sec(i: Long): Double = (h.t(i) - refNs) * 1e-9

        // 2) Ground contact: sharp rising landing spike.
        val hiL = if (useTotalMag) max(g, baseline + max(0.55f * g, 4f * sigma)) else baseline + max(0.5f * g, 5f * sigma)
        var i = ldet
        while (i < nowIdx && sig(i) < hiL) i++
        while (i - 1 > tdet && sig(i - 1) >= hiL) i--
        val tLandS: Double = run {
            val t0 = sec(i - 1)
            val t1 = sec(i)
            val v0 = sig(i - 1).toDouble()
            val v1 = sig(i).toDouble()
            val dt = t1 - t0
            val est = if (v1 - v0 > 1e-6) t0 + (target - v0) / (v1 - v0) * dt else t0
            est.coerceIn(t0 - dt, t1)
        }

        // 3) Take-off:
        //    - FREE_APPROACH on a_total: locate peak arm-swing spike, cross below 1g (9.81 m/s²),
        //      and extrapolate the decay ramp to the freefall plateau.
        //    - worldAz path: LSQ fit of the final force-decay ramp extrapolated to the plateau.
        val oldest = h.oldestIndex()
        val maxBackNs = ms(450f)
        var j2 = tdet
        val tTakeoffS: Double = if (useTotalMag) {
            var searchStart = tdet
            while (searchStart > oldest && refNs - h.t(searchStart) < maxBackNs) searchStart--
            var peakIdx = searchStart
            var peakVal = sig(searchStart)
            var k = searchStart
            while (k <= tdet) {
                val v = sig(k)
                if (v > peakVal) {
                    peakVal = v
                    peakIdx = k
                }
                k++
            }
            if (peakVal < 1.15f * g) {
                reject(RejectionReason.NO_TAKEOFF_IMPULSE, h.t(ldet), null, "no arm-swing / push peak before free-fall")
                return null
            }
            var cross1g = peakIdx
            while (cross1g < ldet && sig(cross1g) >= g) cross1g++
            val loT = baseline + max(0.15f * g, 2.5f * sigma)
            var crossLo = cross1g
            while (crossLo < ldet && sig(crossLo) > loT) crossLo++
            j2 = crossLo
            if (crossLo > cross1g && crossLo <= ldet) {
                var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
                var cnt = 0
                var m = max(peakIdx, cross1g - 1)
                while (m <= crossLo) {
                    val x = sec(m)
                    val y = sig(m).toDouble()
                    sx += x; sy += y; sxx += x * x; sxy += x * y
                    cnt++
                    m++
                }
                val den = cnt * sxx - sx * sx
                val slope = if (cnt >= 2 && abs(den) > 1e-18) (cnt * sxy - sx * sy) / den else 0.0
                val lo = sec(cross1g)
                val hi = sec(crossLo) + (sec(crossLo) - sec(max(cross1g, crossLo - 1))) * 2
                if (slope < -1e-6) {
                    val icpt = (sy - slope * sx) / cnt
                    ((target - icpt) / slope).coerceIn(lo, hi)
                } else {
                    sec(crossLo)
                }
            } else if (cross1g > peakIdx && cross1g <= ldet) {
                sec(cross1g)
            } else {
                sec(tdet)
            }
        } else {
            val hiT = baseline + 0.6f * g
            val loT = baseline + max(0.15f * g, 3f * sigma)
            var j1 = tdet
            while (j1 > oldest && h.v(j1) < hiT && refNs - h.t(j1) < maxBackNs) j1--
            if (h.v(j1) < hiT) {
                reject(RejectionReason.NO_TAKEOFF_IMPULSE, h.t(ldet), null, "no take-off force ramp before free-fall")
                return null
            }
            j2 = j1 + 1
            while (j2 < ldet && h.v(j2) > loT) j2++
            var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
            var cnt = 0
            var k = j1
            while (k <= j2) {
                val x = sec(k)
                val y = h.v(k).toDouble()
                sx += x; sy += y; sxx += x * x; sxy += x * y
                cnt++
                k++
            }
            val den = cnt * sxx - sx * sx
            val slope = if (cnt >= 2 && abs(den) > 1e-18) (cnt * sxy - sx * sy) / den else 0.0
            val lo = sec(j1)
            val hi = sec(j2) + (sec(j2) - sec(j2 - 1)) * 2
            if (slope < -1e-6) {
                val icpt = (sy - slope * sx) / cnt
                ((target - icpt) / slope).coerceIn(lo, hi)
            } else {
                val mid = baseline + 0.3f * g
                var m = j1
                while (m < j2 && h.v(m + 1) > mid) m++
                val v0 = h.v(m).toDouble()
                val v1 = h.v(m + 1).toDouble()
                if (v0 != v1) sec(m) + (mid - v0) / (v1 - v0) * (sec(m + 1) - sec(m)) else sec(m)
            }
        }

        val flightS = tLandS - tTakeoffS
        val flightMs = (flightS * 1000.0).toFloat()
        val landNs = refNs + (tLandS * 1e9).toLong()
        val takeoffNs = refNs + (tTakeoffS * 1e9).toLong()

        // 4) Flight-time guards.
        if (flightMs < cfg.minFlightMs) {
            reject(RejectionReason.FLIGHT_TOO_SHORT, landNs, flightMs, "flight %.0f ms < %.0f".format(flightMs, cfg.minFlightMs))
            return null
        }
        if (flightMs > cfg.maxFlightMs) {
            reject(RejectionReason.FLIGHT_TOO_LONG, landNs, flightMs, "flight %.0f ms > %.0f".format(flightMs, cfg.maxFlightMs))
            return null
        }

        // 5) Free-fall plateau quality + genuine low-G dip verification.
        val maxAllowedMinG = if (cfg.mode == DetectionMode.FREE_APPROACH) 0.58f else 0.42f
        if (minFlightG > maxAllowedMinG) {
            reject(RejectionReason.DIRTY_FREEFALL, landNs, flightMs, "minFlightG %.2f > %.2f".format(minFlightG, maxAllowedMinG))
            return null
        }
        var inBand = 0
        var total = 0
        run {
            val band = baseline + cfg.freefallQualityBandG * g
            var k = j2
            while (k < i) {
                val ts = sec(k)
                if (ts > tTakeoffS && ts < tLandS) {
                    total++
                    if (sig(k) < band) inBand++
                }
                k++
            }
        }
        val ffFraction = if (total == 0) 0f else inBand.toFloat() / total
        if (ffFraction < cfg.minFreefallFraction || baseline > cfg.maxFreefallBaselineG * g) {
            reject(
                RejectionReason.DIRTY_FREEFALL, landNs, flightMs,
                "free-fall fraction %.2f, plateau %.2fg".format(ffFraction, baseline / g),
            )
            return null
        }

        // 6) Impulse–momentum take-off velocity + peak propulsion + 500ms pre-takeoff Auto-Jump Classifier.
        val prerollIdx = max(oldest, movementStartIdx - (0.15f * max(rate.rateHz, 50f)).toLong())
        var vImp = 0.0
        var peakPush = 0f
        var peakHorizG = 0f
        var sumHorizSq = 0.0
        var horizCnt = 0
        var peakGyro = 0f
        val pre500Ns = takeoffNs - ms(500f)
        run {
            var k = prerollIdx
            while (k < j2 + 2 && k + 1 <= nowIdx) {
                val ta = sec(k)
                val tb = sec(k + 1)
                if (ta >= tTakeoffS) break
                val tbc = min(tb, tTakeoffS)
                val fa = h.v(k) - g
                val fb = h.v(k + 1) - g
                val fbc = if (tb > ta) fa + (fb - fa) * ((tbc - ta) / (tb - ta)) else fb.toDouble()
                vImp += 0.5 * (fa + fbc) * (tbc - ta)
                k++
            }
            var m = movementStartIdx.coerceAtLeast(oldest)
            while (m <= tdet) {
                val vf = max(h.vf(m), h.mag(m)) / g
                if (vf > peakPush) peakPush = vf
                m++
            }
            var p = tdet
            while (p > oldest && h.t(p) >= pre500Ns) {
                val hg = h.hMag(p) / g
                if (hg > peakHorizG) peakHorizG = hg
                sumHorizSq += hg * hg
                horizCnt++
                val gy = h.gyro(p)
                if (gy > peakGyro) peakGyro = gy
                p--
            }
        }
        val horizRmsG = if (horizCnt > 0) kotlin.math.sqrt(sumHorizSq / horizCnt).toFloat() else 0f
        val jumpType = JumpAnalytics.classifyJumpType(
            mode = cfg.mode,
            peakHorizontalG = peakHorizG,
            horizontalRmsG = horizRmsG,
            peakGyroAsymmetryRadS = peakGyro,
        )

        // 7) Landing impact over [contact, contact + window].
        val winEndNs = landNs + ms(cfg.impactWindowMs)
        var cnt = 0
        run {
            var k = i - 2
            while (k <= nowIdx) {
                if (h.contains(k) && h.t(k) >= landNs - ms(10f) && h.t(k) <= winEndNs) cnt++
                k++
            }
            ensureScratch(cnt)
            var w = 0
            k = i - 2
            while (k <= nowIdx) {
                if (h.contains(k) && h.t(k) >= landNs - ms(10f) && h.t(k) <= winEndNs) {
                    scratchT[w] = h.t(k)
                    scratchF[w] = h.mag(k)
                    w++
                }
                k++
            }
        }
        val impact = ImpactAnalyzer.computeLandingImpact(scratchT, scratchF, cnt, landNs, g, cfg.impactConfig)
        val peakLandingG = max(impact.peakLandingG, h.mag(ldet) / g)
        val looseStrap = JumpAnalytics.isStrapLooseSuspected(
            highFreqRmsG = strapChatterStats.rms,
            peakLandingG = peakLandingG,
            flightSigmaG = sigma / g,
        )

        // 8) Height.
        val effFlightS = (flightS - cfg.tuckCompensationMs / 1000.0).coerceAtLeast(0.0)
        val rawHeightCm = (Physics.heightFromFlightTime(effFlightS) * 100.0).toFloat()
        val heightCm = rawHeightCm * cfg.calibrationFactor

        // 9) Confidence.
        val vFlight = Physics.takeoffVelocityFromFlightTime(flightS)
        val conf = confidence(
            ffFraction = ffFraction,
            baselineG = baseline / g,
            peakLandingG = peakLandingG,
            peakTakeoffG = peakPush,
            agreement = (1.0 - abs(vImp - vFlight) / vFlight / 0.5).clamp01().toFloat(),
            flightMs = flightMs,
        )
        if (conf < cfg.minConfidence) {
            reject(RejectionReason.LOW_CONFIDENCE, landNs, flightMs, "confidence %.2f".format(conf))
            return null
        }

        return JumpResult(
            heightCm = heightCm,
            flightTimeMs = flightMs,
            peakTakeoffG = peakPush,
            peakLandingG = peakLandingG,
            asphaltLoadScore = impact.loadScore,
            confidenceScore = conf,
            mode = cfg.mode,
            timestampMs = landNs / 1_000_000L,
            takeoffTimestampNs = takeoffNs,
            landingTimestampNs = landNs,
            impactImpulseGs = impact.impactImpulseGs,
            impulseTakeoffVelocityMs = vImp.toFloat(),
            rawHeightCm = rawHeightCm,
            jumpType = jumpType,
            looseStrapSuspected = looseStrap,
        )
    }

    private fun confidence(
        ffFraction: Float,
        baselineG: Float,
        peakLandingG: Float,
        peakTakeoffG: Float,
        agreement: Float,
        flightMs: Float,
    ): Float {
        val cfg = config
        val q = ((ffFraction - cfg.minFreefallFraction) / (1f - cfg.minFreefallFraction).coerceAtLeast(1e-3f)).clamp01()
        val base = (1f - abs(baselineG) / cfg.maxFreefallBaselineG).clamp01()
        val land = ((peakLandingG - cfg.landingSpikeG) / cfg.landingSpikeG + 0.5f).clamp01()
        val push = (0.5f + 0.5f * (peakTakeoffG - cfg.minPeakTakeoffG) / (cfg.minPeakTakeoffG - 1f).coerceAtLeast(0.1f)).clamp01()
        val edge = 50f
        val range = when {
            flightMs < cfg.minFlightMs + edge -> 0.5f + 0.5f * ((flightMs - cfg.minFlightMs) / edge).clamp01()
            flightMs > cfg.maxFlightMs - edge -> 0.5f + 0.5f * ((cfg.maxFlightMs - flightMs) / edge).clamp01()
            else -> 1f
        }
        return if (cfg.mode == DetectionMode.STRICT_CMJ) {
            0.25f * q + 0.15f * base + 0.20f * land + 0.10f * push + 0.20f * agreement + 0.10f * range
        } else {
            // Arm swing makes impulse integration unreliable → down-weight agreement.
            0.35f * q + 0.15f * base + 0.20f * land + 0.15f * push + 0.05f * agreement + 0.10f * range
        }.clamp01()
    }

    private fun ensureScratch(n: Int) {
        if (scratchF.size < n) {
            scratchF = FloatArray(n * 2)
            scratchT = LongArray(n * 2)
        }
    }

    private companion object {
        fun ms(v: Float): Long = (v * 1_000_000.0).toLong()

        fun capacityFor(cfg: JumpDetectorConfig): Int =
            (cfg.historySeconds * 500f).toInt().coerceAtLeast(512) // up to 500 Hz

        /** Median of the first n values (partially sorts [a] in place). */
        fun median(a: FloatArray, n: Int): Float {
            if (n <= 0) return 0f
            java.util.Arrays.sort(a, 0, n)
            return if (n % 2 == 1) a[n / 2] else 0.5f * (a[n / 2 - 1] + a[n / 2])
        }
    }
}

/** Fixed-capacity circular history indexed by a monotonically increasing absolute sample index. */
internal class WorldHistory(private val capacity: Int) {
    private val ts = LongArray(capacity)
    private val vRaw = FloatArray(capacity)
    private val vFilt = FloatArray(capacity)
    private val magRaw = FloatArray(capacity)
    private val magFilt = FloatArray(capacity)
    private val horizRaw = FloatArray(capacity)
    private val gyroRaw = FloatArray(capacity)

    var count: Long = 0
        private set

    fun push(t: Long, v: Float, vf: Float, mag: Float, mf: Float, hMag: Float, gyro: Float): Long {
        val i = (count % capacity).toInt()
        ts[i] = t; vRaw[i] = v; vFilt[i] = vf; magRaw[i] = mag; magFilt[i] = mf; horizRaw[i] = hMag; gyroRaw[i] = gyro
        return count++
    }

    fun contains(idx: Long): Boolean = idx in oldestIndex() until count
    fun oldestIndex(): Long = max(0L, count - capacity)
    private fun slot(idx: Long) = (idx % capacity).toInt()
    fun t(idx: Long): Long = ts[slot(idx)]
    fun v(idx: Long): Float = vRaw[slot(idx)]
    fun vf(idx: Long): Float = vFilt[slot(idx)]
    fun mag(idx: Long): Float = magRaw[slot(idx)]
    fun magF(idx: Long): Float = magFilt[slot(idx)]
    fun hMag(idx: Long): Float = horizRaw[slot(idx)]
    fun gyro(idx: Long): Float = gyroRaw[slot(idx)]

    fun clear() {
        count = 0
    }
}
