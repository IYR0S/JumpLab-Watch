package com.jumplab.dsp

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScienceTrainingProgramsTest {

    @Test
    fun `weekly program contains 3 distinct 7-minute science-based days ending in summary`() {
        assertEquals(3, ScienceTrainingPrograms.weeklyPrograms.size)
        for (program in ScienceTrainingPrograms.allPrograms) {
            assertEquals(7, program.durationMin, "Program ${program.id} should be 7 minutes")
            assertTrue(program.steps.size >= 5, "Program ${program.id} should have multiple structured steps")
            assertEquals(WorkoutStage.WARMUP, program.steps.first().stage)
            assertEquals(WorkoutStage.SUMMARY, program.steps.last().stage)
            assertTrue(program.steps.any { it.isRest && it.durationSeconds in 45..75 })
        }
    }

    @Test
    fun `byId resolves every program and falls back to guided plyo`() {
        assertEquals(
            ScienceTrainingPrograms.ID_DAY_1_POWER,
            ScienceTrainingPrograms.byId(ScienceTrainingPrograms.ID_DAY_1_POWER).id,
        )
        assertEquals(
            ScienceTrainingPrograms.ID_GUIDED_PLYO,
            ScienceTrainingPrograms.byId("unknown_id").id,
        )
    }
}
