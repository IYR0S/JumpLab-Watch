package com.jumplab.dsp

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class JumpLabDspTest {

    // =============================================================================================
    // 1. Clean CMJ Jumps (40 cm, 60 cm, 80 cm @ 200 Hz -> within ±2.0 cm)
    // =============================================================================================
    @Nested
    @DisplayName("1. Clean CMJ Height Accuracy (±2.0 cm)")
    inner class CleanCmjTests {

        @ParameterizedTest(name = "Clean CMJ at {0} cm (200 Hz) within ±2.0 cm")
        @ValueSource(doubles = [40.0, 60.0, 80.0])
        fun `clean CMJ detected within 2_0 cm of ground truth`(targetHeightCm: Double) {
            val sim = SyntheticImuGenerator.generateJump(
                heightCm = targetHeightCm,
                sampleRateHz = 200,
                landingPeakG = 6.0,
            )
            val detector = JumpDetector(JumpDetectorConfig.strictCmj())
            val results = sim.samples.mapNotNull { detector.process(it) }

            assertEquals(1, results.size, "Expected exactly 1 detected CMJ jump for $targetHeightCm cm")
            val r = results.single()
            val errCm = abs(r.heightCm - targetHeightCm)
            assertTrue(
                errCm <= 2.0,
                "Expected |${r.heightCm} - $targetHeightCm| <= 2.0 cm (err=${"%.2f".format(errCm)} cm, flight=${r.flightTimeMs} ms vs true ${"%.1f".format(sim.trueFlightTimeMs)} ms)",
            )
            assertTrue(r.peakLandingG >= 5.0f, "Expected ~6G landing peak, got ${r.peakLandingG}G")
            assertTrue(r.peakTakeoffG >= 1.8f, "Expected strong concentric takeoff push, got ${r.peakTakeoffG}G")
            assertTrue(r.asphaltLoadScore > 0f, "Expected positive asphalt load score")
            assertTrue(r.confidenceScore in 0.5f..1.0f, "Expected high confidence, got ${r.confidenceScore}")
            assertEquals(DetectionMode.STRICT_CMJ, r.mode)
        }

        @Test
        fun `calibrationFactor and tuckCompensationMs scale height deterministically`() {
            val sim = SyntheticImuGenerator.generateJump(heightCm = 60.0, sampleRateHz = 200)
            val baseResult = sim.samples.mapNotNull {
                JumpDetector(JumpDetectorConfig.strictCmj(calibrationFactor = 1.0f, tuckCompensationMs = 0f)).let { _ -> null }
            }
            assertTrue(baseResult.isEmpty())

            val d1 = JumpDetector(JumpDetectorConfig.strictCmj(calibrationFactor = 1.0f, tuckCompensationMs = 0f))
            val r1 = sim.samples.mapNotNull { d1.process(it) }.single()

            val d2 = JumpDetector(JumpDetectorConfig.strictCmj(calibrationFactor = 0.95f, tuckCompensationMs = 20f))
            val r2 = sim.samples.mapNotNull { d2.process(it) }.single()

            assertEquals(r1.rawHeightCm * 1.0f, r1.heightCm, 0.01f)
            assertTrue(r2.rawHeightCm < r1.rawHeightCm, "Positive tuck compensation must reduce raw height")
            assertEquals(r2.rawHeightCm * 0.95f, r2.heightCm, 0.01f)
        }

        @Test
        fun `100 Hz fallback sensor rate still measures 60 cm CMJ within 2_0 cm`() {
            val sim = SyntheticImuGenerator.generateJump(heightCm = 60.0, sampleRateHz = 100)
            val detector = JumpDetector(JumpDetectorConfig.strictCmj())
            val results = sim.samples.mapNotNull { detector.process(it) }
            assertEquals(1, results.size)
            val errCm = abs(results.single().heightCm - 60.0)
            assertTrue(errCm <= 2.0, "100 Hz CMJ error ${"%.2f".format(errCm)} cm exceeded 2.0 cm")
        }
    }

    // =============================================================================================
    // 2. Rotated Wrist Orientations (45°, 90°, and rotating mid-jump -> within ±3.0 cm)
    // =============================================================================================
    @Nested
    @DisplayName("2. Rotated & Dynamic Wrist Orientations via Madgwick AHRS (±3.0 cm)")
    inner class RotatedWristTests {

        @Test
        fun `watch tilted 45 degrees keeps height within 3_0 cm`() {
            val tilt45 = Quaternion.fromAxisAngle(1.0, 0.5, 0.0, Math.toRadians(45.0))
            val sim = SyntheticImuGenerator.generateJump(
                heightCm = 60.0,
                initialOrientation = tilt45,
            )
            val detector = JumpDetector(JumpDetectorConfig.strictCmj())
            val r = sim.samples.mapNotNull { detector.process(it) }.single()
            val errCm = abs(r.heightCm - 60.0)
            assertTrue(errCm <= 3.0, "45° tilt error ${"%.2f".format(errCm)} cm exceeded ±3.0 cm")
        }

        @Test
        fun `watch tilted 90 degrees vertical-wrist keeps height within 3_0 cm`() {
            val tilt90 = Quaternion.fromAxisAngle(0.0, 1.0, 0.0, Math.toRadians(90.0))
            val sim = SyntheticImuGenerator.generateJump(
                heightCm = 65.0,
                initialOrientation = tilt90,
            )
            val detector = JumpDetector(JumpDetectorConfig.strictCmj())
            val r = sim.samples.mapNotNull { detector.process(it) }.single()
            val errCm = abs(r.heightCm - 65.0)
            assertTrue(errCm <= 3.0, "90° tilt error ${"%.2f".format(errCm)} cm exceeded ±3.0 cm")
        }

        @Test
        fun `watch actively rotating during takeoff and flight keeps height within 3_0 cm`() {
            val initial = Quaternion.fromAxisAngle(1.0, 0.0, 0.0, Math.toRadians(35.0))
            val sim = SyntheticImuGenerator.generateJump(
                heightCm = 55.0,
                initialOrientation = initial,
                bodyAngularVelocityFn = { t ->
                    // Continuous multi-axis wrist rotation (~140 deg/s pitch + 80 deg/s roll) during jump
                    if (t in 0.7..2.3) {
                        doubleArrayOf(
                            2.4 * sin(2 * PI * 1.3 * t),
                            1.4 * cos(2 * PI * 0.9 * t),
                            0.8 * sin(2 * PI * 0.7 * t),
                        )
                    } else {
                        doubleArrayOf(0.0, 0.0, 0.0)
                    }
                },
            )
            val detector = JumpDetector(JumpDetectorConfig.strictCmj())
            val r = sim.samples.mapNotNull { detector.process(it) }.single()
            val errCm = abs(r.heightCm - 55.0)
            assertTrue(errCm <= 3.0, "Rotating-wrist jump error ${"%.2f".format(errCm)} cm exceeded ±3.0 cm")
        }
    }

    // =============================================================================================
    // 3. Arm-Swing Noise in FREE_APPROACH Mode
    // =============================================================================================
    @Nested
    @DisplayName("3. Arm-Swing / Dunk Approach Noise Tolerance")
    inner class ArmSwingApproachTests {

        @ParameterizedTest(name = "FREE_APPROACH jump at {0} cm with sinusoidal arm-swing & wrist rotation")
        @ValueSource(doubles = [50.0, 75.0])
        fun `FREE_APPROACH detects jump accurately despite sinusoidal arm-swing during takeoff`(targetCm: Double) {
            val g = Physics.G_D
            val sim = SyntheticImuGenerator.generateJump(
                heightCm = targetCm,
                includeCountermovement = false, // 1-foot/2-foot approach plant without quiet unweighting dip
                initialOrientation = Quaternion.fromAxisAngle(1.0, 0.2, 0.0, Math.toRadians(50.0)),
                bodyAngularVelocityFn = { t ->
                    // Fast upward arm swing rotation around takeoff
                    if (t in 0.6..1.8) doubleArrayOf(3.2 * sin(2 * PI * 2.0 * t), 1.1, 0.5)
                    else doubleArrayOf(0.0, 0.0, 0.0)
                },
                wristOverlayWorldFn = { relToTakeoff, relToLanding ->
                    when {
                        // Strong 5.5 Hz sinusoidal wrist swing acceleration overlaid during approach & takeoff
                        relToTakeoff in -0.32..-0.03 -> {
                            val env = sin(PI * (relToTakeoff + 0.32) / 0.29)
                            doubleArrayOf(
                                1.6 * g * sin(2 * PI * 5.5 * relToTakeoff) * env,
                                0.7 * g * cos(2 * PI * 5.5 * relToTakeoff) * env,
                                0.9 * g * sin(2 * PI * 5.5 * relToTakeoff) * env,
                            )
                        }
                        // Minor residual arm motion in air (centripetal / rim reach)
                        relToTakeoff > 0.02 && relToLanding < -0.02 -> {
                            doubleArrayOf(0.35 * g * sin(2 * PI * 3.0 * relToTakeoff), 0.2 * g, 0.12 * g * sin(2 * PI * 4.0 * relToTakeoff))
                        }
                        else -> doubleArrayOf(0.0, 0.0, 0.0)
                    }
                },
            )

            val detector = JumpDetector(JumpDetectorConfig.freeApproach())
            val results = sim.samples.mapNotNull { detector.process(it) }

            assertEquals(1, results.size, "Expected 1 jump in FREE_APPROACH with arm-swing")
            val r = results.single()
            val errCm = abs(r.heightCm - targetCm)
            assertTrue(
                errCm <= 3.0,
                "FREE_APPROACH arm-swing jump error ${"%.2f".format(errCm)} cm exceeded ±3.0 cm (got ${r.heightCm} cm vs $targetCm cm)",
            )
            assertEquals(DetectionMode.FREE_APPROACH, r.mode)
        }
    }

    // =============================================================================================
    // 4. False-Positive Stress Tests (30s Running, Dribbling, Walking -> 0 False Detections)
    // =============================================================================================
    @Nested
    @DisplayName("4. False-Positive Stress Tests (30s @ 200 Hz -> 0 detections)")
    inner class FalsePositiveStressTests {

        @Test
        fun `30 seconds of running triggers ZERO false jumps in both STRICT_CMJ and FREE_APPROACH`() {
            val running = SyntheticImuGenerator.generateRunning(durationS = 30.0, sampleRateHz = 200)
            assertEquals(6000, running.size)

            val strict = JumpDetector(JumpDetectorConfig.strictCmj())
            val free = JumpDetector(JumpDetectorConfig.freeApproach())

            val strictHits = running.mapNotNull { strict.process(it) }
            val freeHits = running.mapNotNull { free.process(it) }

            assertEquals(0, strictHits.size, "Running produced false jumps in STRICT_CMJ: $strictHits")
            assertEquals(0, freeHits.size, "Running produced false jumps in FREE_APPROACH: $freeHits")
            assertTrue(
                free.rejectionsCount > 0,
                "Expected running strides (~120 ms flight) to be actively caught & rejected by the <200ms guard",
            )
        }

        @Test
        fun `30 seconds of rhythmic 2_4 Hz basketball dribbling triggers ZERO false jumps`() {
            val dribbling = SyntheticImuGenerator.generateBasketballDribbling(durationS = 30.0, sampleRateHz = 200)

            val strict = JumpDetector(JumpDetectorConfig.strictCmj())
            val free = JumpDetector(JumpDetectorConfig.freeApproach())

            assertEquals(0, dribbling.mapNotNull { strict.process(it) }.size)
            assertEquals(0, dribbling.mapNotNull { free.process(it) }.size)
        }

        @Test
        fun `30 seconds of brisk walking with 4_5g watch taps triggers ZERO false jumps`() {
            val walking = SyntheticImuGenerator.generateWalkingWithWatchTaps(durationS = 30.0, sampleRateHz = 200)

            val strict = JumpDetector(JumpDetectorConfig.strictCmj())
            val free = JumpDetector(JumpDetectorConfig.freeApproach())

            assertEquals(0, walking.mapNotNull { strict.process(it) }.size)
            assertEquals(0, walking.mapNotNull { free.process(it) }.size)
        }

        @Test
        fun `artificially excessive flight time above 950 ms is rejected`() {
            // 130 cm jump -> flight time ~1030 ms > 950 ms guard (e.g., hanging on rim)
            val rimHang = SyntheticImuGenerator.generateJump(heightCm = 130.0, sampleRateHz = 200)
            val detector = JumpDetector(JumpDetectorConfig.freeApproach())
            val hits = rimHang.samples.mapNotNull { detector.process(it) }
            assertEquals(0, hits.size, "Rim-hang (>950 ms flight) must be rejected")
            assertEquals(RejectionReason.FLIGHT_TOO_LONG, detector.lastRejection?.reason)
        }
    }

    // =============================================================================================
    // 5. Asphalt Impact Load & Zone Progression + Supporting DSP Subsystems
    // =============================================================================================
    @Nested
    @DisplayName("5. Asphalt Impact Load, Lateral Agility, Filters & Engine Flow")
    inner class ImpactAndSubsystemsTests {

        @Test
        fun `ImpactAnalyzer monotonically accumulates tendon load and triggers YELLOW then RED exactly once`() {
            val threshold = 100f
            val analyzer = ImpactAnalyzer(
                ImpactConfig(redZoneThreshold = threshold, yellowFraction = 0.6f),
            )
            assertEquals(LoadZone.GREEN, analyzer.zone)

            var prevTotal = 0f
            var yellowCrossings = 0
            var redCrossings = 0

            // Simulate repeated 6G asphalt landings (~15..25 load points each) until well past 100
            val sim = SyntheticImuGenerator.generateJump(heightCm = 60.0, landingPeakG = 6.5)
            val singleJump = run {
                val d = JumpDetector(JumpDetectorConfig.strictCmj())
                sim.samples.mapNotNull { d.process(it) }.single()
            }
            assertTrue(singleJump.asphaltLoadScore > 5f, "Expected substantial per-jump asphalt load, got ${singleJump.asphaltLoadScore}")

            repeat(25) {
                val update = analyzer.registerLoad(singleJump.asphaltLoadScore)
                assertTrue(update.totalLoad > prevTotal, "Cumulative load must increase monotonically")
                prevTotal = update.totalLoad
                if (update.crossedIntoYellow) yellowCrossings++
                if (update.crossedIntoRed) redCrossings++
            }

            assertEquals(LoadZone.RED, analyzer.zone)
            assertTrue(analyzer.totalLoad >= threshold)
            assertEquals(1, yellowCrossings, "crossedIntoYellow should fire once on GREEN->YELLOW")
            assertEquals(1, redCrossings, "crossedIntoRed should fire exactly once on <RED->RED (for haptic alert)")
        }

        @Test
        fun `LateralAgilityDetector detects perimeter cuts above 2_2g and measures split interval`() {
            val expectedSplitMs = 900.0
            val samples = SyntheticImuGenerator.generateLateralDefenseDrill(
                sampleRateHz = 200,
                expectedCutSplitMs = expectedSplitMs,
            )
            val detector = LateralAgilityDetector()
            val events = samples.mapNotNull { detector.process(it) }

            val cuts = events.filter { it.type == CodType.CUT }
            assertEquals(2, cuts.size, "Expected 2 hard lateral cuts after initial burst, got $events")
            assertTrue(cuts.all { it.peakG >= 2.2f })
            val split = cuts[1].splitMs
            assertNotNull(split)
            assertTrue(
                abs(split!! - expectedSplitMs) <= 45.0,
                "Expected COD split ~${expectedSplitMs}ms, got ${split}ms",
            )
        }

        @Test
        fun `Butterworth 20 Hz low-pass passes 2 Hz signal and attenuates 60 Hz noise by over 15 dB`() {
            val fs = 200f
            val lpf = ButterworthFilter.lowPass(cutoffHz = 20f, sampleRateHz = fs)
            lpf.reset(0f)

            var lowRms = 0.0
            var highRms = 0.0
            val n = 600
            // 2 Hz test
            for (k in 0 until n) {
                val y = lpf.filter(sin(2 * PI * 2.0 * k / fs).toFloat())
                if (k >= 200) lowRms += y * y
            }
            lpf.reset(0f)
            // 60 Hz test
            for (k in 0 until n) {
                val y = lpf.filter(sin(2 * PI * 60.0 * k / fs).toFloat())
                if (k >= 200) highRms += y * y
            }
            val gain2Hz = kotlin.math.sqrt(lowRms / (400 * 0.5))
            val gain60Hz = kotlin.math.sqrt(highRms / (400 * 0.5))
            assertTrue(gain2Hz > 0.98, "2 Hz passband gain should be ~1.0, got $gain2Hz")
            assertTrue(gain60Hz < 0.15, "60 Hz stopband gain should be <0.15, got $gain60Hz")
        }

        @Test
        fun `ImuRingBuffer wraps cleanly and preserves chronological window`() {
            val ring = ImuRingBuffer(capacity = 64)
            for (i in 0 until 200) {
                ring.write(ImuSample(i * 5_000_000L, i.toFloat(), 0f, 9.81f, 0f, 0f, 0f))
            }
            assertEquals(64, ring.size)
            val snap = ring.snapshot()
            assertEquals(64, snap.size)
            assertEquals(136f, snap.first().ax, 1e-4f)
            assertEquals(199f, snap.last().ax, 1e-4f)

            val win = ring.snapshot(sinceTimestampNs = 180 * 5_000_000L, untilTimestampNs = 189 * 5_000_000L)
            assertEquals(10, win.size)
        }

        @Test
        fun `JumpLabEngine processes multi-jump coroutine Flow and tracks session PR + all-time PR`() = runTest {
            val j1 = SyntheticImuGenerator.generateJump(heightCm = 45.0, startTimestampNs = 1_000_000_000L)
            val nextStart = j1.samples.last().timestampNs + 5_000_000L
            val j2 = SyntheticImuGenerator.generateJump(heightCm = 62.0, startTimestampNs = nextStart)

            val engine = JumpLabEngine(
                mode = TrainingMode.CMJ_TEST,
                calibration = EngineCalibration(redZoneLoadThreshold = 500f),
                allTimeBestCm = 55f,
            )
            val events = (j1.samples + j2.samples).asFlow().jumpLabEvents(engine).toList()
            val jumps = events.filterIsInstance<EngineEvent.Jump>()

            assertEquals(2, jumps.size)
            assertEquals(1, jumps[0].jumpIndex)
            assertTrue(jumps[0].isSessionBest)
            assertFalse(jumps[0].isAllTimeBest, "45 cm should not beat 55 cm all-time PR")

            assertEquals(2, jumps[1].jumpIndex)
            assertTrue(jumps[1].isSessionBest)
            assertTrue(jumps[1].isAllTimeBest, "62 cm must flag new all-time PR")
            assertEquals(2, engine.jumpCount)
            assertTrue(engine.sessionBestCm > 60f)
        }

        @Test
        fun `dsp main sources contain ZERO Android imports`() {
            val srcDir = java.io.File("src/main/kotlin")
            assertTrue(srcDir.isDirectory, "Expected dsp/src/main/kotlin directory")
            val ktFiles = srcDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
            assertTrue(ktFiles.isNotEmpty())
            for (file in ktFiles) {
                val offending = file.readLines().filter { line ->
                    val trimmed = line.trim()
                    trimmed.startsWith("import android.") || trimmed.startsWith("import androidx.")
                }
                assertTrue(offending.isEmpty(), "Forbidden Android import in ${file.name}: $offending")
            }
        }
    }
}
