package com.jumplab.dsp

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Unit quaternion (w, x, y, z) describing the rotation **from the sensor frame to the world frame**
 * (world: z = up, opposite to gravity). A sensor-frame vector v maps to world as v' = q ⊗ v ⊗ q*.
 */
data class Quaternion(val w: Double, val x: Double, val y: Double, val z: Double) {

    val norm: Double get() = sqrt(w * w + x * x + y * y + z * z)

    fun normalized(): Quaternion {
        val n = norm
        return if (n < 1e-12) IDENTITY else Quaternion(w / n, x / n, y / n, z / n)
    }

    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    operator fun times(o: Quaternion): Quaternion = Quaternion(
        w * o.w - x * o.x - y * o.y - z * o.z,
        w * o.x + x * o.w + y * o.z - z * o.y,
        w * o.y - x * o.z + y * o.w + z * o.x,
        w * o.z + x * o.y - y * o.x + z * o.w,
    )

    /** Rotates a sensor-frame vector into the world frame. Returns (x, y, z). */
    fun rotate(vx: Double, vy: Double, vz: Double): DoubleArray {
        val r = DoubleArray(3)
        rotateInto(vx, vy, vz, r)
        return r
    }

    /** Allocation-free variant of [rotate]. */
    fun rotateInto(vx: Double, vy: Double, vz: Double, out: DoubleArray) {
        out[0] = (1 - 2 * (y * y + z * z)) * vx + 2 * (x * y - w * z) * vy + 2 * (x * z + w * y) * vz
        out[1] = 2 * (x * y + w * z) * vx + (1 - 2 * (x * x + z * z)) * vy + 2 * (y * z - w * x) * vz
        out[2] = 2 * (x * z - w * y) * vx + 2 * (y * z + w * x) * vy + (1 - 2 * (x * x + y * y)) * vz
    }

    /** Rotates a world-frame vector into the sensor frame (inverse rotation). */
    fun inverseRotate(vx: Double, vy: Double, vz: Double): DoubleArray = conjugate().rotate(vx, vy, vz)

    /** Smallest rotation angle (rad) between this and [o]. */
    fun angleTo(o: Quaternion): Double {
        val d = abs(w * o.w + x * o.x + y * o.y + z * o.z).coerceAtMost(1.0)
        return 2.0 * acos(d)
    }

    companion object {
        val IDENTITY = Quaternion(1.0, 0.0, 0.0, 0.0)

        fun fromAxisAngle(ax: Double, ay: Double, az: Double, angleRad: Double): Quaternion {
            val n = sqrt(ax * ax + ay * ay + az * az)
            if (n < 1e-12) return IDENTITY
            val s = sin(angleRad / 2) / n
            return Quaternion(cos(angleRad / 2), ax * s, ay * s, az * s)
        }

        /**
         * Rotation that maps the measured gravity direction (accelerometer at rest, sensor frame) onto
         * world +z. Yaw is unobservable without a magnetometer and is left at zero.
         */
        fun fromGravity(ax: Double, ay: Double, az: Double): Quaternion {
            val n = sqrt(ax * ax + ay * ay + az * az)
            if (n < 1e-9) return IDENTITY
            val ux = ax / n
            val uy = ay / n
            val uz = az / n
            // axis = u × ez = (uy, -ux, 0); angle = acos(u · ez)
            val dot = uz.coerceIn(-1.0, 1.0)
            if (dot > 1 - 1e-12) return IDENTITY
            if (dot < -1 + 1e-12) return Quaternion(0.0, 1.0, 0.0, 0.0) // 180° about x
            return fromAxisAngle(uy, -ux, 0.0, acos(dot))
        }
    }
}
