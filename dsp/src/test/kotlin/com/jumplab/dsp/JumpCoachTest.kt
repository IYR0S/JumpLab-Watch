package com.jumplab.dsp

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JumpCoachTest {

    private fun sampleJump(
        heightCm: Float = 60f,
        peakTakeoffG: Float = 2.6f,
        peakLandingG: Float = 5.2f,
        confidence: Float = 0.9f,
        mode: DetectionMode = DetectionMode.STRICT_CMJ,
    ) = JumpResult(
        heightCm = heightCm,
        flightTimeMs = 700f,
        peakTakeoffG = peakTakeoffG,
        peakLandingG = peakLandingG,
        asphaltLoadScore = 25f,
        confidenceScore = confidence,
        mode = mode,
        timestampMs = 1000L,
        takeoffTimestampNs = 1_000_000_000L,
        landingTimestampNs = 1_700_000_000L,
        impactImpulseGs = 0.25f,
        impulseTakeoffVelocityMs = 3.4f,
        rawHeightCm = heightCm,
    )

    private fun sampleLoad(zone: LoadZone = LoadZone.GREEN) = LoadUpdate(
        jumpLoad = 25f,
        totalLoad = when (zone) {
            LoadZone.GREEN -> 100f
            LoadZone.YELLOW -> 400f
            LoadZone.RED -> 650f
        },
        zone = zone,
        previousZone = zone,
        crossedIntoRed = false,
        crossedIntoYellow = false,
        fractionOfRed = when (zone) {
            LoadZone.GREEN -> 0.16f
            LoadZone.YELLOW -> 0.67f
            LoadZone.RED -> 1.08f
        },
    )

    @Test
    fun `red zone load takes top priority with warning cue`() {
        val cue = JumpCoach.analyzeJump(sampleJump(), sampleLoad(LoadZone.RED), 60f, 5)
        assertEquals(TipCategory.RECOVERY, cue.category)
        assertTrue(cue.isWarning)
    }

    @Test
    fun `stiff landing above 6_5G recommends softer absorption`() {
        val cue = JumpCoach.analyzeJump(sampleJump(peakLandingG = 7.2f), sampleLoad(), 60f, 2)
        assertEquals(TipCategory.LANDING, cue.category)
        assertTrue(cue.isWarning)
        assertEquals("SOFTEN LANDING", cue.shortCue)
    }

    @Test
    fun `free approach with moderate takeoff recommends aggressive arm swing`() {
        val cue = JumpCoach.analyzeJump(
            sampleJump(peakTakeoffG = 2.1f, mode = DetectionMode.FREE_APPROACH),
            sampleLoad(),
            60f,
            2,
        )
        assertEquals(TipCategory.ARM_SWING, cue.category)
        assertFalse(cue.isWarning)
    }

    @Test
    fun `power drop over 12 percent after 3 jumps recommends rest`() {
        val cue = JumpCoach.analyzeJump(
            sampleJump(heightCm = 50f),
            sampleLoad(),
            sessionBestCm = 62f,
            jumpCount = 4,
        )
        assertEquals(TipCategory.RECOVERY, cue.category)
    }

    @Test
    fun `technique library covers momentum, arm swing, takeoff, landing, and recovery`() {
        val categories = JumpCoach.techniqueLibrary.map { it.category }.toSet()
        assertEquals(TipCategory.entries.toSet(), categories)
        assertTrue(JumpCoach.techniqueLibrary.all { it.shortCue.isNotBlank() && it.detail.isNotBlank() })
    }
}
