package com.jumplab.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JumpLabDao {

    // --- Sessions ---

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions ORDER BY startTime DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 50): Flow<List<WorkoutSessionEntity>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    fun observeSessionWithJumps(sessionId: Long): Flow<SessionWithJumps?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionWithJumps(sessionId: Long): SessionWithJumps?

    @Transaction
    @Query("SELECT * FROM workout_sessions ORDER BY startTime DESC")
    suspend fun getAllSessionsWithJumps(): List<SessionWithJumps>

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    // --- Jump Events & PRs ---

    @Insert
    suspend fun insertJumpEvent(event: JumpEventEntity): Long

    @Query("SELECT * FROM jump_events WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    suspend fun getJumpsForSession(sessionId: Long): List<JumpEventEntity>

    @Query("SELECT COALESCE(MAX(heightCm), 0.0) FROM jump_events")
    fun observeAllTimeBestJumpCm(): Flow<Float>

    @Query("SELECT COALESCE(MAX(heightCm), 0.0) FROM jump_events")
    suspend fun getAllTimeBestJumpCm(): Float

    @Query("SELECT COALESCE(MAX(heightCm), 0.0) FROM jump_events WHERE jumpType = :jumpType")
    fun observeBestJumpByType(jumpType: String): Flow<Float>

    @Query("SELECT COALESCE(MAX(heightCm), 0.0) FROM jump_events WHERE jumpType = :jumpType")
    suspend fun getBestJumpByType(jumpType: String): Float

    @Query("SELECT COALESCE(MAX(heightCm), 0.0) FROM jump_events WHERE jumpType IN ('ONE_FOOT', 'TWO_FOOT')")
    suspend fun getBestRunningJumpCm(): Float

    @Query("SELECT COALESCE(SUM(asphaltLoad), 0.0) FROM jump_events WHERE timestampMs >= :sinceMs")
    fun observeWeeklyAsphaltLoad(sinceMs: Long): Flow<Float>

    @Query("SELECT COUNT(*) FROM jump_events WHERE timestampMs >= :sinceMs")
    fun observeWeeklyJumpCount(sinceMs: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM jump_events")
    fun observeTotalLifetimeJumps(): Flow<Int>

    // --- Calibration Profile ---

    @Query("SELECT * FROM user_calibration WHERE id = 1 LIMIT 1")
    fun observeCalibration(): Flow<UserCalibrationEntity?>

    @Query("SELECT * FROM user_calibration WHERE id = 1 LIMIT 1")
    suspend fun getCalibration(): UserCalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalibration(calibration: UserCalibrationEntity)
}
