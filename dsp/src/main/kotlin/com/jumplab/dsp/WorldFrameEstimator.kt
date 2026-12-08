package com.jumplab.dsp

import kotlin.math.sqrt

/**
 * One IMU sample projected into the world frame (z = up).
 *
 * @property wx,wy,wz world-frame **specific force** (m/s²). At rest wz ≈ +g; in free-fall wz ≈ 0.
 * @property magnitude raw accelerometer magnitude |a| (m/s²) — orientation independent.
 * @property gravity current gravity baseline estimate (m/s²) for this device.
 * @property dtS seconds since the previous sample (0 for the first sample).
 * @property gap true when the stream had a discontinuity (> 100 ms) before this sample.
 */
data class WorldSample(
    val timestampNs: Long,
    val dtS: Float,
    val wx: Float,
    val wy: Float,
    val wz: Float,
    val magnitude: Float,
    val gravity: Float,
    val gap: Boolean,
    val gyroNormRadS: Float = 0f,
) {
    /** Vertical linear acceleration (gravity removed): `worldAz − g`. */
    val linearWorldAz: Float get() = wz - gravity
}

/**
 * Shared front-end: Madgwick orientation + gravity baseline. Converts raw [ImuSample]s into
 * [WorldSample]s for the jump and lateral detectors (one instance per stream).
 */
class WorldFrameEstimator(
    beta: Float = 0.06f,
    private val warmupBeta: Float = 0.6f,
    private val warmupS: Float = 0.5f,
) {
    private val steadyBeta = beta
    val madgwick = MadgwickFilter(beta = warmupBeta)
    val gravityEstimator = GravityBaselineEstimator()
    val rateEstimator = SampleRateEstimator()

    private var startNs = Long.MIN_VALUE
    private val world = FloatArray(3)

    val sampleRateHz: Float get() = rateEstimator.rateHz

    fun update(s: ImuSample): WorldSample {
        val dt = rateEstimator.update(s.timestampNs)
        val gap = dt > 0.1f
        if (startNs == Long.MIN_VALUE) startNs = s.timestampNs

        if (!madgwick.initialized || gap) {
            // (Re)seed from gravity. After a gap we cannot trust gyro integration.
            madgwick.initFromAccel(s.ax, s.ay, s.az)
        } else {
            val elapsedS = (s.timestampNs - startNs) * 1e-9f
            madgwick.beta = if (elapsedS < warmupS) warmupBeta else steadyBeta
            madgwick.update(s.gx, s.gy, s.gz, s.ax, s.ay, s.az, dt)
        }
        madgwick.toWorld(s.ax, s.ay, s.az, world)
        val mag = sqrt(s.ax * s.ax + s.ay * s.ay + s.az * s.az)
        val gyroNorm = sqrt(s.gx * s.gx + s.gy * s.gy + s.gz * s.gz)
        val g = gravityEstimator.update(mag)
        return WorldSample(
            timestampNs = s.timestampNs,
            dtS = if (gap) 0f else dt,
            wx = world[0],
            wy = world[1],
            wz = world[2],
            magnitude = mag,
            gravity = g,
            gap = gap,
            gyroNormRadS = gyroNorm,
        )
    }

    fun reset() {
        madgwick.reset()
        madgwick.beta = warmupBeta
        gravityEstimator.reset()
        rateEstimator.reset()
        startNs = Long.MIN_VALUE
    }
}
