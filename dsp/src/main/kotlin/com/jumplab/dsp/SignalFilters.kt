package com.jumplab.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 2nd-order (biquad) Butterworth filter designed with the bilinear transform (pre-warped cut-off).
 * Transposed Direct Form II, double-precision state.
 *
 * - Sample rate can be re-configured on the fly ([configure]) when the measured IMU rate drifts;
 *   the internal state is preserved so there is no glitch.
 * - If the cut-off is at/above 0.45·fs the filter degrades to a pass-through ("unfiltered / high
 *   cut-off" mode used for landing-shockwave detection).
 */
class ButterworthFilter private constructor(
    private val highPass: Boolean,
    cutoffHz: Float,
    sampleRateHz: Float,
) {
    var cutoffHz: Float = cutoffHz
        private set
    var sampleRateHz: Float = sampleRateHz
        private set
    var isPassThrough: Boolean = false
        private set

    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0
    private var primed = false

    init {
        configure(cutoffHz, sampleRateHz)
    }

    fun configure(cutoffHz: Float, sampleRateHz: Float) {
        require(sampleRateHz > 0f) { "sampleRateHz must be > 0" }
        require(cutoffHz > 0f) { "cutoffHz must be > 0" }
        this.cutoffHz = cutoffHz
        this.sampleRateHz = sampleRateHz
        isPassThrough = !highPass && cutoffHz >= 0.45f * sampleRateHz
        val fc = cutoffHz.toDouble().coerceAtMost(0.45 * sampleRateHz)
        val k = tan(PI * fc / sampleRateHz)
        val k2 = k * k
        val sqrt2 = sqrt(2.0)
        val norm = 1.0 / (1.0 + sqrt2 * k + k2)
        if (highPass) {
            b0 = norm
            b1 = -2.0 * norm
            b2 = norm
        } else {
            b0 = k2 * norm
            b1 = 2.0 * b0
            b2 = b0
        }
        a1 = 2.0 * (k2 - 1.0) * norm
        a2 = (1.0 - sqrt2 * k + k2) * norm
    }

    /** Re-configures only if [newRateHz] differs from the current rate by more than [tolerance] (fraction). */
    fun adaptSampleRate(newRateHz: Float, tolerance: Float = 0.1f): Boolean {
        if (newRateHz <= 0f) return false
        if (abs(newRateHz - sampleRateHz) / sampleRateHz <= tolerance) return false
        configure(cutoffHz, newRateHz)
        return true
    }

    /**
     * Sets the internal state to the steady-state response for a constant input [value]
     * (avoids a start-up transient, e.g. LPF of gravity starting at 0).
     */
    fun reset(value: Float = 0f) {
        val x = value.toDouble()
        // DF-II-T steady state for constant input x with output y: z1 = y − b0·x, z2 = b2·x − a2·y
        val y = if (highPass) 0.0 else x
        z1 = y - b0 * x
        z2 = b2 * x - a2 * y
        primed = true
    }

    fun filter(input: Float): Float {
        if (!primed) reset(input)
        if (isPassThrough) return input
        val x = input.toDouble()
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y.toFloat()
    }

    companion object {
        fun lowPass(cutoffHz: Float, sampleRateHz: Float) = ButterworthFilter(false, cutoffHz, sampleRateHz)
        fun highPass(cutoffHz: Float, sampleRateHz: Float) = ButterworthFilter(true, cutoffHz, sampleRateHz)
    }
}

/**
 * O(1) sliding-window mean / variance / RMS over the last [window] values.
 * Running sums are recomputed from the ring every `window` insertions to bound FP drift.
 */
class SlidingWindowStats(val window: Int) {
    init {
        require(window >= 2) { "window must be >= 2" }
    }

    private val ring = DoubleArray(window)
    private var head = 0
    private var count = 0
    private var sum = 0.0
    private var sumSq = 0.0
    private var sinceRecompute = 0

    val size: Int get() = count
    val isFull: Boolean get() = count == window

    fun add(value: Float) {
        val v = value.toDouble()
        if (count == window) {
            val old = ring[head]
            sum -= old
            sumSq -= old * old
        } else {
            count++
        }
        ring[head] = v
        sum += v
        sumSq += v * v
        head = (head + 1) % window
        if (++sinceRecompute >= window) recompute()
    }

    private fun recompute() {
        var s = 0.0
        var s2 = 0.0
        for (i in 0 until count) {
            val idx = (head - 1 - i + window) % window
            s += ring[idx]
            s2 += ring[idx] * ring[idx]
        }
        sum = s
        sumSq = s2
        sinceRecompute = 0
    }

    val mean: Float get() = if (count == 0) 0f else (sum / count).toFloat()

    /** Population variance. */
    val variance: Float
        get() {
            if (count == 0) return 0f
            val m = sum / count
            return (sumSq / count - m * m).coerceAtLeast(0.0).toFloat()
        }

    val stdDev: Float get() = sqrt(variance)

    val rms: Float get() = if (count == 0) 0f else sqrt(sumSq / count).toFloat()

    fun clear() {
        head = 0; count = 0; sum = 0.0; sumSq = 0.0; sinceRecompute = 0
    }
}

/**
 * Estimates the local gravity magnitude as actually reported by *this* accelerometer
 * (absorbs per-device scale error, typically ±1–2 %). Updates only while the wrist is still
 * (low |a| variance), using a slow EMA.
 */
class GravityBaselineEstimator(
    window: Int = 128,
    private val stillStdDevMs2: Float = 0.45f,
    private val maxDeviationMs2: Float = 0.8f,
    private val emaAlpha: Float = 0.05f,
) {
    private val stats = SlidingWindowStats(window)

    var gravity: Float = Physics.G
        private set

    var isStill: Boolean = false
        private set

    fun update(accelMagnitude: Float): Float {
        stats.add(accelMagnitude)
        isStill = false
        if (stats.isFull) {
            val m = stats.mean
            if (stats.stdDev < stillStdDevMs2 && abs(m - Physics.G) < maxDeviationMs2) {
                isStill = true
                gravity += emaAlpha * (m - gravity)
            }
        }
        return gravity
    }

    fun reset() {
        stats.clear()
        gravity = Physics.G
        isStill = false
    }
}

/**
 * Measures the true delivered IMU rate from timestamp deltas (Android treats `SENSOR_DELAY_FASTEST`
 * as a hint; Galaxy Watch typically delivers ~100–200 Hz depending on load and permissions).
 */
class SampleRateEstimator(private val alpha: Double = 0.02) {
    private var lastTs = Long.MIN_VALUE
    private var meanDtS = 0.0

    var sampleCount: Long = 0
        private set

    val rateHz: Float get() = if (meanDtS <= 0.0) 0f else (1.0 / meanDtS).toFloat()

    /** Feeds a timestamp; returns dt in seconds (0 for the first sample or non-monotonic stamps). */
    fun update(timestampNs: Long): Float {
        sampleCount++
        if (lastTs == Long.MIN_VALUE) {
            lastTs = timestampNs
            return 0f
        }
        val dt = (timestampNs - lastTs) * 1e-9
        lastTs = timestampNs
        if (dt <= 0.0) return 0f
        // Ignore gaps (screen-off batching, sensor restarts) for the rate estimate.
        if (dt < 0.1) {
            meanDtS = if (meanDtS == 0.0) dt else meanDtS + alpha * (dt - meanDtS)
        }
        return dt.toFloat()
    }

    fun reset() {
        lastTs = Long.MIN_VALUE
        meanDtS = 0.0
        sampleCount = 0
    }
}
