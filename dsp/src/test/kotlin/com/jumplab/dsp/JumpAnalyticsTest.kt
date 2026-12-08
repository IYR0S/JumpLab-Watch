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
}
