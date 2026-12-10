package com.jumplab.dsp

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JumpAnalyticsTest {

    @Test
    fun `approach efficiency warns below 10 percent and rewards 15-25 percent`() {
        val low = JumpAnalytics.computeApproachEfficiency(standingBestCm = 50f, runningBestCm = 53f)
        assertNotNull(low)
        assertTrue(low!!.isLowEfficiency)
        assertEquals(6f, low.efficiencyPct, 0.1f)

        val ideal = JumpAnalytics.computeApproachEfficiency(standingBestCm = 50f, runningBestCm = 60f)
        assertNotNull(ideal)
        assertFalse(ideal!!.isLowEfficiency)
        assertEquals(20f, ideal.efficiencyPct, 0.1f)
    }

    @Test
    fun `adaptive CNS rest scales by intensity relative to PR`() {
        assertEquals(90, JumpAnalytics.recommendedRestSeconds(jumpHeightCm = 60f, referenceBestCm = 60f))
        assertEquals(75, JumpAnalytics.recommendedRestSeconds(jumpHeightCm = 55f, referenceBestCm = 60f))
        assertEquals(60, JumpAnalytics.recommendedRestSeconds(jumpHeightCm = 51f, referenceBestCm = 60f))
        assertEquals(45, JumpAnalytics.recommendedRestSeconds(jumpHeightCm = 46f, referenceBestCm = 60f))
        assertEquals(25, JumpAnalytics.recommendedRestSeconds(jumpHeightCm = 35f, referenceBestCm = 60f))
    }

    @Test
    fun `virtual reach gauge formats total reach and gap to backboard at 223cm baseline`() {
        val (label, gap) = JumpAnalytics.formatVirtualReachGauge(jumpHeightCm = 42f)
        // 223 + 42 = 265 cm -> 2.65m | -25 cm to backboard (290 cm)
        assertEquals(25f, gap, 0.5f)
        assertTrue(label.contains("2.65m"), "Expected 2.65m in $label")
        assertTrue(label.contains("לקרש"), "Expected backboard target in $label")
    }

    @Test
    fun `loose strap detector flags severe chatter or artificial slap spikes`() {
        assertFalse(JumpAnalytics.isStrapLooseSuspected(highFreqRmsG = 0.4f, peakLandingG = 5.5f, flightSigmaG = 0.1f))
        assertTrue(JumpAnalytics.isStrapLooseSuspected(highFreqRmsG = 1.6f, peakLandingG = 5.5f, flightSigmaG = 0.1f))
        assertTrue(JumpAnalytics.isStrapLooseSuspected(highFreqRmsG = 0.4f, peakLandingG = 12.2f, flightSigmaG = 0.1f))
    }

    @Test
    fun `FREE_APPROACH still detects jump with 0_45g mid-air centripetal arm acceleration and soft 2_4G landing`() {
        val g = Physics.G_D
        val sim = SyntheticImuGenerator.generateJump(
            heightCm = 52.0,
            includeCountermovement = false,
            landingPeakG = 2.4,
            wristOverlayWorldFn = { relToTakeoff, relToLanding ->
                if (relToTakeoff > 0.02 && relToLanding < -0.02) {
                    // Realistic mid-air arm-reach centripetal acceleration (~0.45g horizontal)
                    doubleArrayOf(0.45 * g, 0.15 * g, 0.05 * g)
                } else {
                    doubleArrayOf(0.0, 0.0, 0.0)
                }
            },
        )
        val detector = JumpDetector(JumpDetectorConfig.freeApproach())
        val hits = sim.samples.mapNotNull { detector.process(it) }
        assertEquals(1, hits.size, "Expected jump with 0.45g mid-air arm swing + 2.4G soft landing to be detected")
    }

    @Test
    fun `FREE_APPROACH detects real dunk jump immediately following 3 running approach steps`() {
        // 1.1 seconds of running approach steps (3 full strides @ 2.9 Hz) immediately followed by a 60 cm dunk jump!
        val approachRun = SyntheticImuGenerator.generateRunning(durationS = 1.3, sampleRateHz = 200)
        val nextStartNs = approachRun.last().timestampNs + 5_000_000L
        val dunkJump = SyntheticImuGenerator.generateJump(
            heightCm = 60.0,
            sampleRateHz = 200,
            startTimestampNs = nextStartNs,
            preStandS = 0.05, // ZERO pause between running approach and jump!
            includeCountermovement = false,
            landingPeakG = 4.5,
        )
        val combined = approachRun + dunkJump.samples
        val detector = JumpDetector(JumpDetectorConfig.freeApproach())
        val hits = combined.mapNotNull { detector.process(it) }

        assertEquals(1, hits.size, "Approach run immediately into jump MUST detect exactly 1 jump, got $hits")
        val err = kotlin.math.abs(hits.single().heightCm - 60.0)
        assertTrue(err <= 3.5, "Approach-run dunk height error ${"%.2f".format(err)} cm too high (got ${hits.single().heightCm} cm)")
    }

    @Test
    fun `FREE_APPROACH ignores brief mid-air backboard slap and still measures full jump height`() {
        val g = Physics.G_D
        val sim = SyntheticImuGenerator.generateJump(
            heightCm = 65.0,
            includeCountermovement = false,
            landingPeakG = 5.5,
            wristOverlayWorldFn = { relToTakeoff, relToLanding ->
                // Simulate a sharp 3.2G, 15ms backboard tap right at the apex (~360ms into flight)
                if (relToTakeoff in 0.355..0.370 && relToLanding < -0.20) {
                    doubleArrayOf(1.2 * g, 0.5 * g, 2.8 * g)
                } else {
                    doubleArrayOf(0.0, 0.0, 0.0)
                }
            },
        )
        val detector = JumpDetector(JumpDetectorConfig.freeApproach())
        val hits = sim.samples.mapNotNull { detector.process(it) }
        assertEquals(1, hits.size, "Mid-air backboard slap must NOT split or abort the real jump")
        val err = kotlin.math.abs(hits.single().heightCm - 65.0)
        assertTrue(err <= 4.0, "Backboard-slap jump error ${"%.2f".format(err)} cm exceeded tolerance (got ${hits.single().heightCm} cm)")
    }
}
