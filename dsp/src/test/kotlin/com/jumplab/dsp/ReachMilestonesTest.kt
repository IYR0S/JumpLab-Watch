package com.jumplab.dsp

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReachMilestonesTest {

    @Test
    fun `173cm barefoot standing reach is 223cm`() {
        val reach = ReachMilestones.standingReachCm(173f)
        assertEquals(223.0f, reach, 0.2f)
    }

    @Test
    fun `50cm vertical at 173cm reaches net, 17cm from backboard, 47cm from dunk`() {
        val p = ReachMilestones.evaluate(jumpHeightCm = 50f, heightBarefootCm = 173f)
        assertTrue(p.reachedNet)
        assertFalse(p.reachedBackboard)
        assertFalse(p.reachedDunk)
        assertEquals(0f, p.netGapCm, 0.1f)
        assertEquals(17.0f, p.backboardGapCm, 0.3f)
        assertEquals(47.0f, p.dunkGapCm, 0.3f)
        assertTrue(p.nextMilestoneSummary().contains("לקרש"))
    }

    @Test
    fun `soft 2_8G landing CMJ is still detected reliably`() {
        val sim = SyntheticImuGenerator.generateJump(
            heightCm = 48.0,
            sampleRateHz = 200,
            landingPeakG = 2.8,
        )
        val detector = JumpDetector(JumpDetectorConfig.strictCmj())
        val hits = sim.samples.mapNotNull { detector.process(it) }
        assertEquals(1, hits.size, "Soft-landing 2.8G CMJ should be detected")
    }
}
