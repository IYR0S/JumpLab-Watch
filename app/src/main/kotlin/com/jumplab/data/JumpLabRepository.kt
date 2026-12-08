package com.jumplab.data

import android.content.Context
import com.jumplab.dsp.JumpResult
import com.jumplab.dsp.TrainingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Offline persistence repository backed by [JumpLabDatabase].
 */
class JumpLabRepository(private val dao: JumpLabDao) {

    val recentSessions: Flow<List<WorkoutSessionEntity>> = dao.observeRecentSessions(limit = 50)

    val allTimeBestJumpCm: Flow<Float> = dao.observeAllTimeBestJumpCm()

    val standingBestJumpCm: Flow<Float> = dao.observeBestJumpByType("STANDING")
    val oneFootBestJumpCm: Flow<Float> = dao.observeBestJumpByType("ONE_FOOT")
    val twoFootBestJumpCm: Flow<Float> = dao.observeBestJumpByType("TWO_FOOT")

    fun observeWeeklyAsphaltLoad(sinceMs: Long): Flow<Float> = dao.observeWeeklyAsphaltLoad(sinceMs)
    fun observeWeeklyJumpCount(sinceMs: Long): Flow<Int> = dao.observeWeeklyJumpCount(sinceMs)

    suspend fun getBestStandingJumpCm(): Float = dao.getBestJumpByType("STANDING")
    suspend fun getBestRunningJumpCm(): Float = dao.getBestRunningJumpCm()

    val totalLifetimeJumps: Flow<Int> = dao.observeTotalLifetimeJumps()

    val calibration: Flow<UserCalibrationEntity> =
        dao.observeCalibration().map { it ?: UserCalibrationEntity() }

    fun observeSessionWithJumps(sessionId: Long): Flow<SessionWithJumps?> =
        dao.observeSessionWithJumps(sessionId)

    suspend fun getOrCreateCalibration(): UserCalibrationEntity {
        val existing = dao.getCalibration()
        if (existing != null) return existing
        val defaults = UserCalibrationEntity()
        dao.upsertCalibration(defaults)
        return defaults
    }

    suspend fun saveCalibration(entity: UserCalibrationEntity) {
        dao.upsertCalibration(entity.copy(id = UserCalibrationEntity.SINGLETON_ID))
    }

    suspend fun getAllTimeBestJumpCm(): Float = dao.getAllTimeBestJumpCm()

    suspend fun startSession(mode: TrainingMode, startTimeWallMs: Long, notes: String = ""): Long =
        dao.insertSession(
            WorkoutSessionEntity(
                startTime = startTimeWallMs,
                mode = mode.name,
                notes = notes,
            ),
        )

    suspend fun recordJump(
        sessionId: Long,
        jump: JumpResult,
        wallTimestampMs: Long,
        jumpCount: Int,
        bestJumpCm: Float,
        avgJumpCm: Float,
        totalAsphaltLoad: Float,
    ) {
        dao.insertJumpEvent(
            JumpEventEntity(
                sessionId = sessionId,
                timestampMs = wallTimestampMs,
                heightCm = jump.heightCm,
                flightTimeMs = jump.flightTimeMs,
                peakTakeoffG = jump.peakTakeoffG,
                peakLandingG = jump.peakLandingG,
                asphaltLoad = jump.asphaltLoadScore,
                confidence = jump.confidenceScore,
                jumpType = jump.jumpType.name,
            ),
        )
        val existing = dao.getSessionById(sessionId) ?: return
        dao.updateSession(
            existing.copy(
                jumpCount = jumpCount,
                bestJumpCm = bestJumpCm,
                avgJumpCm = avgJumpCm,
                totalAsphaltLoad = totalAsphaltLoad,
            ),
        )
    }

    suspend fun updateLateralStats(
        sessionId: Long,
        cutCount: Int,
        bestCutPeakG: Float,
        avgCutSplitMs: Float,
    ) {
        val existing = dao.getSessionById(sessionId) ?: return
        dao.updateSession(
            existing.copy(
                cutCount = cutCount,
                bestCutPeakG = bestCutPeakG,
                avgCutSplitMs = avgCutSplitMs,
            ),
        )
    }

    suspend fun finishSession(
        sessionId: Long,
        endTimeWallMs: Long,
        jumpCount: Int,
        bestJumpCm: Float,
        avgJumpCm: Float,
        totalAsphaltLoad: Float,
        cutCount: Int,
        bestCutPeakG: Float,
        avgCutSplitMs: Float,
        notes: String? = null,
    ): WorkoutSessionEntity? {
        val existing = dao.getSessionById(sessionId) ?: return null
        val updated = existing.copy(
            endTime = endTimeWallMs,
            jumpCount = jumpCount,
            bestJumpCm = bestJumpCm,
            avgJumpCm = avgJumpCm,
            totalAsphaltLoad = totalAsphaltLoad,
            cutCount = cutCount,
            bestCutPeakG = bestCutPeakG,
            avgCutSplitMs = avgCutSplitMs,
            notes = notes ?: existing.notes,
        )
        dao.updateSession(updated)
        return updated
    }

    suspend fun getSessionWithJumps(sessionId: Long): SessionWithJumps? =
        dao.getSessionWithJumps(sessionId)

    suspend fun getAllSessionsWithJumps(): List<SessionWithJumps> =
        dao.getAllSessionsWithJumps()

    suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    companion object {
        @Volatile
        private var instance: JumpLabRepository? = null

        fun getInstance(context: Context): JumpLabRepository =
            instance ?: synchronized(this) {
                instance ?: JumpLabRepository(JumpLabDatabase.getInstance(context).dao())
                    .also { instance = it }
            }
    }
}
