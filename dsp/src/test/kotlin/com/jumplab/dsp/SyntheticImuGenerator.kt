package com.jumplab.dsp

import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Physically grounded 6-DOF IMU waveform synthesizer for deterministic JVM verification.
 *
 * Orientation q(t) (sensor -> world) is integrated forward from prescribed body-frame angular
 * velocity ω(t) via the exact quaternion exponential map, and world specific force
 * f_world(t) = a_linear_world(t) + (0, 0, g) is rotated into the watch frame via q*(t) ⊗ f_world ⊗ q(t).
 * This guarantees 100% physical consistency between accelerometer and gyroscope channels.
 */
object SyntheticImuGenerator {

    data class GeneratedJump(
        val samples: List<ImuSample>,
        val trueHeightCm: Double,
        val trueFlightTimeMs: Double,
        val trueTakeoffNs: Long,
        val trueLandingNs: Long,
    )

    /**
     * Synthesizes a biomechanically realistic Countermovement Jump (CMJ) with exact impulse-momentum
     * balance (net vertical impulse prior to toe-off equals v_TO = sqrt(2*g*h)) and an exact free-fall
     * window of t_air = sqrt(8*h/g), followed by a sharp asphalt landing shockwave.
     *
     * @param heightCm ground-truth vertical jump height in cm.
     * @param sampleRateHz IMU sampling rate (100..500 Hz).
     * @param initialOrientation initial sensor->world watch attitude (e.g. tilted 45° or 90°).
     * @param bodyAngularVelocityFn optional body-frame angular velocity ω(t) (rad/s) as a function of elapsed seconds.
     * @param wristOverlayWorldFn optional extra wrist acceleration in world frame (m/s²) as a function of (t - t_takeoff).
     * @param includeCountermovement if false, simulates a pure concentric/approach push without unweighting dip.
     * @param landingPeakG peak specific force (in g) of the asphalt landing impact spike.
     * @param accelNoiseStdMs2 white Gaussian noise std-dev on each accelerometer axis (m/s²).
     * @param gyroNoiseStdRadS white Gaussian noise std-dev on each gyroscope axis (rad/s).
     */
    fun generateJump(
        heightCm: Double,
        sampleRateHz: Int = 200,
        startTimestampNs: Long = 1_000_000_000L,
        preStandS: Double = 0.85,
        dipS: Double = 0.20,
        pushS: Double = 0.28,
        postStandS: Double = 0.65,
        landingPeakG: Double = 6.0,
        includeCountermovement: Boolean = true,
        initialOrientation: Quaternion = Quaternion.IDENTITY,
        bodyAngularVelocityFn: (Double) -> DoubleArray = { doubleArrayOf(0.0, 0.0, 0.0) },
        wristOverlayWorldFn: (Double, Double) -> DoubleArray = { _, _ -> doubleArrayOf(0.0, 0.0, 0.0) },
        accelNoiseStdMs2: Double = 0.04,
        gyroNoiseStdRadS: Double = 0.005,
        seed: Long = 42L,
    ): GeneratedJump {
        val g = Physics.G_D
        val heightM = heightCm / 100.0
        val flightS = Physics.flightTimeFromHeight(heightM, g)
        val vTakeoff = Physics.takeoffVelocityFromFlightTime(flightS, g)

        val effDipS = if (includeCountermovement) dipS else 0.0
        val dipAmp = if (includeCountermovement) 0.55 else 0.0
        // Downward velocity magnitude lost during unweighting dip: ∫ g*dipAmp*sin²(π τ) dt = 0.5 * g * dipAmp * dipS
        val dipImpulse = 0.5 * g * dipAmp * effDipS

        // Concentric push specific force profile for τ in [0, 1]:
        //   f_z(τ) = g*(1 - τ²) + P*sin(π τ)
        // Continuous at τ=0 (f_z = g) and drops smoothly to f_z = 0 at toe-off (τ = 1).
        // Net impulse over pushS is pushS * ((2/π)*P - g/3) = vTakeoff + dipImpulse.
        val pushPeakP = (PI / 2.0) * ((vTakeoff + dipImpulse) / pushS + g / 3.0)

        val tDipStart = preStandS
        val tPushStart = tDipStart + effDipS
        val tTakeoff = tPushStart + pushS
        val tLanding = tTakeoff + flightS
        val shockS = 0.036
        val cushionS = 0.20
        val totalS = tLanding + shockS + cushionS + postStandS

        val dt = 1.0 / sampleRateHz
        val dtNs = (1_000_000_000.0 / sampleRateHz).toLong()
        val totalSamples = (totalS * sampleRateHz).toInt() + 1

        val rng = Random(seed)
        var q = initialOrientation.normalized()
        val out = ArrayList<ImuSample>(totalSamples)

        for (k in 0 until totalSamples) {
            val tNs = startTimestampNs + k * dtNs
            val t = (tNs - startTimestampNs) * 1e-9

            val fz: Double = when {
                t < tDipStart -> g
                t < tPushStart -> {
                    val tau = (t - tDipStart) / effDipS
                    g * (1.0 - dipAmp * sin(PI * tau).pow(2.0))
                }
                t < tTakeoff -> {
                    val tau = (t - tPushStart) / pushS
                    g * (1.0 - tau * tau) + pushPeakP * sin(PI * tau)
                }
                t < tLanding -> {
                    // Pure ballistic free-fall: zero ground reaction specific force.
                    0.0
                }
                t < tLanding + shockS -> {
                    // Sharp asphalt impact shockwave rising from 0 at contact to landingPeakG * g,
                    // blending into 1.8 g eccentric braking plateau.
                    val tau = (t - tLanding) / shockS
                    val brakeBase = 1.8 * g * minOf(1.0, tau * 2.5)
                    val spike = (landingPeakG * g - 1.8 * g) * sin(PI * tau.pow(0.75))
                    max(0.0, brakeBase + spike)
                }
                t < tLanding + shockS + cushionS -> {
                    val tau = (t - (tLanding + shockS)) / cushionS
                    g + 0.8 * g * (1.0 - tau) * cos(0.5 * PI * tau)
                }
                else -> g
            }

            val relToTakeoff = t - tTakeoff
            val relToLanding = t - tLanding
            val overlay = wristOverlayWorldFn(relToTakeoff, relToLanding)
            val wx = overlay[0]
            val wy = overlay[1]
            val wz = fz + overlay[2]

            val sensorForce = q.inverseRotate(wx, wy, wz)
            val omega = bodyAngularVelocityFn(t)

            val ax = (sensorForce[0] + rng.nextGaussian() * accelNoiseStdMs2).toFloat()
            val ay = (sensorForce[1] + rng.nextGaussian() * accelNoiseStdMs2).toFloat()
            val az = (sensorForce[2] + rng.nextGaussian() * accelNoiseStdMs2).toFloat()
            val gx = (omega[0] + rng.nextGaussian() * gyroNoiseStdRadS).toFloat()
            val gy = (omega[1] + rng.nextGaussian() * gyroNoiseStdRadS).toFloat()
            val gz = (omega[2] + rng.nextGaussian() * gyroNoiseStdRadS).toFloat()

            out.add(ImuSample(tNs, ax, ay, az, gx, gy, gz))

            // Exact rigid-body attitude update for next sample.
            val wMag = sqrt(omega[0] * omega[0] + omega[1] * omega[1] + omega[2] * omega[2])
            if (wMag > 1e-9) {
                val dq = Quaternion.fromAxisAngle(omega[0], omega[1], omega[2], wMag * dt)
                q = (q * dq).normalized()
            }
        }

        return GeneratedJump(
            samples = out,
            trueHeightCm = heightCm,
            trueFlightTimeMs = flightS * 1000.0,
            trueTakeoffNs = startTimestampNs + (tTakeoff * 1e9).toLong(),
            trueLandingNs = startTimestampNs + (tLanding * 1e9).toLong(),
        )
    }

    /**
     * Simulates continuous running (default 30s @ 200Hz):
     * 2.9 Hz step cadence (~345 ms/step) with ~225 ms stance (2.6g push + 3.8g heel-strike)
     * and ~120 ms aerial phase (real flight, < 200 ms guard!) plus vigorous arm swing.
     */
    fun generateRunning(
        durationS: Double = 30.0,
        sampleRateHz: Int = 200,
        stepFreqHz: Double = 2.9,
        seed: Long = 101L,
    ): List<ImuSample> {
        val g = Physics.G_D
        val dt = 1.0 / sampleRateHz
        val dtNs = (1_000_000_000.0 / sampleRateHz).toLong()
        val n = (durationS * sampleRateHz).toInt()
        val rng = Random(seed)
        var q = Quaternion.fromAxisAngle(1.0, 0.3, 0.0, Math.toRadians(35.0))
        val out = ArrayList<ImuSample>(n)
        val stepPeriod = 1.0 / stepFreqHz

        for (k in 0 until n) {
            val tNs = 1_000_000_000L + k * dtNs
            val t = k * dt
            val phase = (t % stepPeriod) / stepPeriod // 0..1 per step
            val fz = when {
                t < 0.5 -> g // brief initial stance
                phase < 0.10 -> {
                    // Foot-strike impact peak ~3.8g
                    val u = phase / 0.10
                    3.8 * g * sin(PI * u) + 1.2 * g * u
                }
                phase < 0.65 -> {
                    // Mid-stance propulsion bell peaking ~2.5g
                    val u = (phase - 0.10) / 0.55
                    2.5 * g * sin(PI * u)
                }
                else -> {
                    // Short running aerial phase: 0.35 * 345 ms ≈ 121 ms (< 200 ms!)
                    0.05 * g
                }
            }
            val armSwingX = 0.9 * g * sin(PI * stepFreqHz * t)
            val omega = doubleArrayOf(2.2 * cos(PI * stepFreqHz * t), 0.6 * sin(2 * PI * stepFreqHz * t), 0.3)
            val sf = q.inverseRotate(armSwingX, 0.2 * g * cos(2 * PI * stepFreqHz * t), fz)
            out.add(
                ImuSample(
                    tNs,
                    (sf[0] + rng.nextGaussian() * 0.15).toFloat(),
                    (sf[1] + rng.nextGaussian() * 0.15).toFloat(),
                    (sf[2] + rng.nextGaussian() * 0.15).toFloat(),
                    (omega[0] + rng.nextGaussian() * 0.02).toFloat(),
                    (omega[1] + rng.nextGaussian() * 0.02).toFloat(),
                    (omega[2] + rng.nextGaussian() * 0.02).toFloat(),
                ),
            )
            val wMag = sqrt(omega[0] * omega[0] + omega[1] * omega[1] + omega[2] * omega[2])
            q = (q * Quaternion.fromAxisAngle(omega[0], omega[1], omega[2], wMag * dt)).normalized()
        }
        return out
    }

    /**
     * Simulates 30s of outdoor basketball dribbling (2.4 Hz rhythmic wrist snaps & ball-return
     * palm slaps reaching ~3.6g with brief hand recoil dips, feet remaining grounded).
     */
    fun generateBasketballDribbling(
        durationS: Double = 30.0,
        sampleRateHz: Int = 200,
        dribbleHz: Double = 2.4,
        seed: Long = 202L,
    ): List<ImuSample> {
        val g = Physics.G_D
        val dt = 1.0 / sampleRateHz
        val dtNs = (1_000_000_000.0 / sampleRateHz).toLong()
        val n = (durationS * sampleRateHz).toInt()
        val rng = Random(seed)
        var q = Quaternion.fromAxisAngle(0.0, 1.0, 0.0, Math.toRadians(20.0))
        val out = ArrayList<ImuSample>(n)
        val period = 1.0 / dribbleHz

        for (k in 0 until n) {
            val tNs = 1_000_000_000L + k * dtNs
            val t = k * dt
            val phase = (t % period) / period
            val fz = when {
                t < 0.5 -> g
                phase < 0.12 -> {
                    // Downward wrist push: vertical specific force dips to ~0.25g briefly (~50ms)
                    val u = phase / 0.12
                    g * (1.0 - 0.75 * sin(PI * u))
                }
                phase < 0.24 -> {
                    // Wrist snap deceleration ~2.2g
                    val u = (phase - 0.12) / 0.12
                    g + 1.2 * g * sin(PI * u)
                }
                phase in 0.55..0.64 -> {
                    // Ball returns and slaps hand upward: sharp 3.6g spike (~37ms)
                    val u = (phase - 0.55) / 0.09
                    g + 2.6 * g * sin(PI * u)
                }
                else -> g + 0.15 * g * sin(2 * PI * 1.5 * t)
            }
            val omega = doubleArrayOf(0.0, 3.0 * sin(2 * PI * dribbleHz * t), 0.4 * cos(2 * PI * dribbleHz * t))
            val sf = q.inverseRotate(0.3 * g * sin(2 * PI * dribbleHz * t), 0.2 * g, fz)
            out.add(
                ImuSample(
                    tNs,
                    (sf[0] + rng.nextGaussian() * 0.1).toFloat(),
                    (sf[1] + rng.nextGaussian() * 0.1).toFloat(),
                    (sf[2] + rng.nextGaussian() * 0.1).toFloat(),
                    omega[0].toFloat(),
                    omega[1].toFloat(),
                    omega[2].toFloat(),
                ),
            )
            val wMag = sqrt(omega[0] * omega[0] + omega[1] * omega[1] + omega[2] * omega[2])
            if (wMag > 1e-9) {
                q = (q * Quaternion.fromAxisAngle(omega[0], omega[1], omega[2], wMag * dt)).normalized()
            }
        }
        return out
    }

    /**
     * Simulates 30s of brisk walking (1.85 Hz cadence) plus occasional sharp watch-screen taps.
     */
    fun generateWalkingWithWatchTaps(
        durationS: Double = 30.0,
        sampleRateHz: Int = 200,
        seed: Long = 303L,
    ): List<ImuSample> {
        val g = Physics.G_D
        val dt = 1.0 / sampleRateHz
        val dtNs = (1_000_000_000.0 / sampleRateHz).toLong()
        val n = (durationS * sampleRateHz).toInt()
        val rng = Random(seed)
        var q = Quaternion.fromAxisAngle(1.0, 0.0, 0.0, Math.toRadians(60.0))
        val out = ArrayList<ImuSample>(n)

        for (k in 0 until n) {
            val tNs = 1_000_000_000L + k * dtNs
            val t = k * dt
            var fz = g + 0.45 * g * sin(2 * PI * 1.85 * t) + 0.15 * g * sin(4 * PI * 1.85 * t)
            // Every 5 seconds, simulate a sharp 4.5g finger tap on the watch bezel lasting 15ms.
            val tapPhase = t % 5.0
            if (t > 1.0 && tapPhase < 0.015) {
                fz += 3.5 * g * sin(PI * (tapPhase / 0.015))
            }
            val omega = doubleArrayOf(1.1 * cos(PI * 1.85 * t), 0.3 * sin(PI * 1.85 * t), 0.0)
            val sf = q.inverseRotate(0.35 * g * sin(PI * 1.85 * t), 0.1 * g, fz)
            out.add(
                ImuSample(
                    tNs,
                    (sf[0] + rng.nextGaussian() * 0.05).toFloat(),
                    (sf[1] + rng.nextGaussian() * 0.05).toFloat(),
                    (sf[2] + rng.nextGaussian() * 0.05).toFloat(),
                    omega[0].toFloat(),
                    omega[1].toFloat(),
                    omega[2].toFloat(),
                ),
            )
            val wMag = sqrt(omega[0] * omega[0] + omega[1] * omega[1] + omega[2] * omega[2])
            if (wMag > 1e-9) {
                q = (q * Quaternion.fromAxisAngle(omega[0], omega[1], omega[2], wMag * dt)).normalized()
            }
        }
        return out
    }

    /**
     * Simulates a perimeter defense agility drill:
     * initial explosive burst (+X), followed by two sharp lateral reversal cuts (-X then +X)
     * separated by [expectedCutSplitMs].
     */
    fun generateLateralDefenseDrill(
        sampleRateHz: Int = 200,
        expectedCutSplitMs: Double = 900.0,
    ): List<ImuSample> {
        val g = Physics.G_D
        val dt = 1.0 / sampleRateHz
        val dtNs = (1_000_000_000.0 / sampleRateHz).toLong()
        val totalS = 3.6
        val n = (totalS * sampleRateHz).toInt()
        val q = Quaternion.fromAxisAngle(1.0, 0.0, 0.0, Math.toRadians(30.0))
        val out = ArrayList<ImuSample>(n)

        val tBurst = 0.60
        val burstDur = 0.18
        val tCut1 = 1.35
        val cutDur = 0.22
        val tCut2 = tCut1 + expectedCutSplitMs / 1000.0

        for (k in 0 until n) {
            val tNs = 1_000_000_000L + k * dtNs
            val t = k * dt
            val axWorld = when {
                // Burst right (+X): peak 2.6g
                t in tBurst..(tBurst + burstDur) -> 2.6 * g * sin(PI * (t - tBurst) / burstDur)
                // Hard lateral plant & reversal left (-X): peak 3.0g opposing +X velocity
                t in tCut1..(tCut1 + cutDur) -> -3.0 * g * sin(PI * (t - tCut1) / cutDur)
                // Hard lateral plant & reversal right (+X): peak 3.2g opposing -X velocity
                t in tCut2..(tCut2 + cutDur) -> +3.2 * g * sin(PI * (t - tCut2) / cutDur)
                else -> 0.0
            }
            val sf = q.inverseRotate(axWorld, 0.0, g)
            out.add(ImuSample(tNs, sf[0].toFloat(), sf[1].toFloat(), sf[2].toFloat(), 0f, 0f, 0f))
        }
        return out
    }
}
