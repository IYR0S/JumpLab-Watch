package com.jumplab.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.jumplab.dsp.EngineCalibration

/**
 * Recorded workout session summary.
 *
 * [mode] stores [com.jumplab.dsp.TrainingMode.name] (`CMJ_TEST`, `DUNK_FREE`, `LATERAL`, `RAW_LOGGER`).
 */
@Entity(tableName = "workout_sessions")
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startTime: Long,
    val endTime: Long? = null,
    val mode: String,
    val jumpCount: Int = 0,
    val bestJumpCm: Float = 0f,
    val avgJumpCm: Float = 0f,
    val totalAsphaltLoad: Float = 0f,
    val notes: String = "",
    val cutCount: Int = 0,
    val bestCutPeakG: Float = 0f,
    val avgCutSplitMs: Float = 0f,
)

/**
 * Individual detected vertical jump within a [WorkoutSessionEntity].
 */
@Entity(
    tableName = "jump_events",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["sessionId"])],
)
data class JumpEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sessionId: Long,
    val timestampMs: Long,
    val heightCm: Float,
    val flightTimeMs: Float,
    val peakTakeoffG: Float,
    val peakLandingG: Float,
    val asphaltLoad: Float,
    val confidence: Float,
    val jumpType: String = "STANDING",
)

/**
 * Singleton user calibration & dunk target profile (always stored at [SINGLETON_ID] = 1).
 */
@Entity(tableName = "user_calibration")
data class UserCalibrationEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val targetDunkJumpCm: Float = 92.0f,
    val strictCalibrationFactor: Float = 1.0f,
    val freeApproachCalibrationFactor: Float = 1.0f,
    val redZoneLoadThreshold: Float = 600.0f,
    val tuckCompensationMs: Float = 0.0f,
) {
    fun toEngineCalibration(): EngineCalibration = EngineCalibration(
        strictCalibrationFactor = strictCalibrationFactor,
        freeApproachCalibrationFactor = freeApproachCalibrationFactor,
        tuckCompensationMs = tuckCompensationMs,
        redZoneLoadThreshold = redZoneLoadThreshold,
    )

    companion object {
        const val SINGLETON_ID: Int = 1
    }
}

/** Session header + all ordered jump events for detail inspection and offline CSV export. */
data class SessionWithJumps(
    @Embedded
    val session: WorkoutSessionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId",
    )
    val jumps: List<JumpEventEntity>,
)
