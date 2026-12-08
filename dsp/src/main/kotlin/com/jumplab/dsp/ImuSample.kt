package com.jumplab.dsp

/**
 * One fused 6-DOF IMU sample in the **watch (sensor) frame**, Android conventions:
 *
 * - [ax], [ay], [az]: specific force in m/s² (a watch lying flat at rest reads ≈ (0, 0, +9.81)).
 * - [gx], [gy], [gz]: angular rate in rad/s (right-handed, sensor frame).
 * - [timestampNs]: monotonic sensor timestamp (`SensorEvent.timestamp`, elapsed-realtime nanos).
 *
 * All DSP timing is derived from [timestampNs] deltas — never from wall clock.
 */
data class ImuSample(
    val timestampNs: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val gx: Float,
    val gy: Float,
    val gz: Float,
) {
    /** Accelerometer magnitude in m/s². */
    val accelMagnitude: Float
        get() = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
}

/** Physical constants shared across the engine. */
object Physics {
    /** Standard gravity (m/s²). */
    const val G: Float = 9.80665f
    const val G_D: Double = 9.80665

    /**
     * Jump height (m) from flight time (s), assuming take-off and landing at the same COM height:
     * h = g·t² / 8.
     */
    fun heightFromFlightTime(flightTimeS: Double, g: Double = G_D): Double = g * flightTimeS * flightTimeS / 8.0

    /** Inverse of [heightFromFlightTime]: t = √(8h/g). */
    fun flightTimeFromHeight(heightM: Double, g: Double = G_D): Double = kotlin.math.sqrt(8.0 * heightM / g)

    /** Take-off velocity (m/s) for a given flight time: v = g·t / 2. */
    fun takeoffVelocityFromFlightTime(flightTimeS: Double, g: Double = G_D): Double = g * flightTimeS / 2.0
}

internal fun Float.clamp01(): Float = coerceIn(0f, 1f)
internal fun Double.clamp01(): Double = coerceIn(0.0, 1.0)
