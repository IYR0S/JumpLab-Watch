package com.jumplab.dsp

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 6-DOF (accelerometer + gyroscope) Madgwick gradient-descent AHRS.
 *
 * Estimates the sensor→world orientation quaternion at sensor rate (100–200 Hz+) and projects raw
 * accelerometer vectors onto the **world vertical axis** so jump physics is independent of wrist angle.
 *
 * Jump-specific hardening vs. the textbook filter:
 * - **Accelerometer gating:** the gravity correction step is faded out when |a| deviates from 1 g
 *   (take-off push ≈ 2–3 g, free-fall ≈ 0 g, asphalt landing ≈ 4–8 g). During those phases the
 *   accelerometer does *not* point at gravity, so the filter coasts on the gyroscope alone.
 * - **Gravity-seeded initialisation:** [initFromAccel] aligns the estimate with the first
 *   at-rest accelerometer reading so there is no multi-second convergence transient.
 *
 * @param beta gradient-descent gain (rad/s). ~0.04–0.1 is typical at 100–200 Hz.
 * @param gateInnerG |‖a‖/g − 1| below which the correction runs at full gain.
 * @param gateOuterG |‖a‖/g − 1| above which the correction is fully disabled (linear fade between).
 */
class MadgwickFilter(
    var beta: Float = 0.06f,
    private val gateInnerG: Float = 0.10f,
    private val gateOuterG: Float = 0.35f,
    private val gravity: Float = Physics.G,
) {
    private var q0 = 1.0
    private var q1 = 0.0
    private var q2 = 0.0
    private var q3 = 0.0

    var initialized: Boolean = false
        private set

    val quaternion: Quaternion get() = Quaternion(q0, q1, q2, q3)

    /** Last applied accelerometer-correction weight in [0, 1] (diagnostics). */
    var lastGate: Float = 0f
        private set

    /** Clears the estimate; the next [update] re-seeds orientation from the accelerometer. */
    fun reset() {
        q0 = 1.0; q1 = 0.0; q2 = 0.0; q3 = 0.0
        initialized = false
    }

    /** Forces a known orientation (e.g. restored state or tests). */
    fun setOrientation(q: Quaternion) {
        val n = q.normalized()
        q0 = n.w; q1 = n.x; q2 = n.y; q3 = n.z
        initialized = true
    }

    /** Seeds orientation from a (quasi-static) accelerometer reading. */
    fun initFromAccel(ax: Float, ay: Float, az: Float) {
        val q = Quaternion.fromGravity(ax.toDouble(), ay.toDouble(), az.toDouble())
        q0 = q.w; q1 = q.x; q2 = q.y; q3 = q.z
        initialized = true
    }

    /**
     * Advances the filter by [dtS] seconds.
     * @param gx,gy,gz gyroscope (rad/s, sensor frame)
     * @param ax,ay,az accelerometer (m/s², sensor frame)
     */
    fun update(gx: Float, gy: Float, gz: Float, ax: Float, ay: Float, az: Float, dtS: Float) {
        if (!initialized) {
            initFromAccel(ax, ay, az)
            return
        }
        if (dtS <= 0f) return

        val wx = gx.toDouble()
        val wy = gy.toDouble()
        val wz = gz.toDouble()

        // Rate of change of quaternion from gyroscope: q̇ = ½ q ⊗ (0, ω)
        var qDot0 = 0.5 * (-q1 * wx - q2 * wy - q3 * wz)
        var qDot1 = 0.5 * (q0 * wx + q2 * wz - q3 * wy)
        var qDot2 = 0.5 * (q0 * wy - q1 * wz + q3 * wx)
        var qDot3 = 0.5 * (q0 * wz + q1 * wy - q2 * wx)

        val aNorm = sqrt(ax.toDouble() * ax + ay.toDouble() * ay + az.toDouble() * az)
        val gate = accelGate(aNorm)
        lastGate = gate.toFloat()

        if (gate > 0.0 && aNorm > 1e-6) {
            val axn = ax / aNorm
            val ayn = ay / aNorm
            val azn = az / aNorm

            val _2q0 = 2.0 * q0
            val _2q1 = 2.0 * q1
            val _2q2 = 2.0 * q2
            val _2q3 = 2.0 * q3
            val _4q0 = 4.0 * q0
            val _4q1 = 4.0 * q1
            val _4q2 = 4.0 * q2
            val _8q1 = 8.0 * q1
            val _8q2 = 8.0 * q2
            val q0q0 = q0 * q0
            val q1q1 = q1 * q1
            val q2q2 = q2 * q2
            val q3q3 = q3 * q3

            // Gradient of f(q) = q* ⊗ (0,0,0,1) ⊗ q − â   (objective: predicted vs measured gravity)
            var s0 = _4q0 * q2q2 + _2q2 * axn + _4q0 * q1q1 - _2q1 * ayn
            var s1 = _4q1 * q3q3 - _2q3 * axn + 4.0 * q0q0 * q1 - _2q0 * ayn - _4q1 + _8q1 * q1q1 + _8q1 * q2q2 + _4q1 * azn
            var s2 = 4.0 * q0q0 * q2 + _2q0 * axn + _4q2 * q3q3 - _2q3 * ayn - _4q2 + _8q2 * q1q1 + _8q2 * q2q2 + _4q2 * azn
            var s3 = 4.0 * q1q1 * q3 - _2q1 * axn + 4.0 * q2q2 * q3 - _2q2 * ayn
            val sNorm = sqrt(s0 * s0 + s1 * s1 + s2 * s2 + s3 * s3)
            if (sNorm > 1e-12) {
                s0 /= sNorm; s1 /= sNorm; s2 /= sNorm; s3 /= sNorm
                val b = beta * gate
                qDot0 -= b * s0
                qDot1 -= b * s1
                qDot2 -= b * s2
                qDot3 -= b * s3
            }
        }

        val dt = dtS.toDouble()
        q0 += qDot0 * dt
        q1 += qDot1 * dt
        q2 += qDot2 * dt
        q3 += qDot3 * dt
        val n = sqrt(q0 * q0 + q1 * q1 + q2 * q2 + q3 * q3)
        q0 /= n; q1 /= n; q2 /= n; q3 /= n
    }

    private fun accelGate(aNorm: Double): Double {
        val dev = abs(aNorm / gravity - 1.0)
        return when {
            dev <= gateInnerG -> 1.0
            dev >= gateOuterG -> 0.0
            else -> 1.0 - (dev - gateInnerG) / (gateOuterG - gateInnerG)
        }
    }

    /** Projects a sensor-frame vector into the world frame, writing (x, y, z) into [out]. */
    fun toWorld(ax: Float, ay: Float, az: Float, out: FloatArray) {
        val x = ax.toDouble()
        val y = ay.toDouble()
        val z = az.toDouble()
        out[0] = ((1 - 2 * (q2 * q2 + q3 * q3)) * x + 2 * (q1 * q2 - q0 * q3) * y + 2 * (q1 * q3 + q0 * q2) * z).toFloat()
        out[1] = (2 * (q1 * q2 + q0 * q3) * x + (1 - 2 * (q1 * q1 + q3 * q3)) * y + 2 * (q2 * q3 - q0 * q1) * z).toFloat()
        out[2] = (2 * (q1 * q3 - q0 * q2) * x + 2 * (q2 * q3 + q0 * q1) * y + (1 - 2 * (q1 * q1 + q2 * q2)) * z).toFloat()
    }

    /** World-vertical component of a sensor-frame specific-force vector (m/s²). */
    fun worldAz(ax: Float, ay: Float, az: Float): Float =
        (2 * (q1 * q3 - q0 * q2) * ax + 2 * (q2 * q3 + q0 * q1) * ay + (1 - 2 * (q1 * q1 + q2 * q2)) * az).toFloat()

    /** Vertical *linear* acceleration (gravity removed): worldAz − g. */
    fun linearWorldAz(ax: Float, ay: Float, az: Float, g: Float = gravity): Float = worldAz(ax, ay, az) - g
}
