package com.jumplab.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jumplab.data.JumpLabRepository
import com.jumplab.data.SessionWithJumps
import com.jumplab.data.UserCalibrationEntity
import com.jumplab.data.WorkoutSessionEntity
import com.jumplab.dsp.TrainingMode
import com.jumplab.sensor.LiveSessionSnapshot
import com.jumplab.sensor.RawCsvExporter
import com.jumplab.sensor.SessionForegroundService
import com.jumplab.sensor.SessionRunState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class JumpLabViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = JumpLabRepository.getInstance(appContext)
    private val exporter = RawCsvExporter.fromContext(appContext)

    val liveSession: StateFlow<LiveSessionSnapshot> = SessionForegroundService.liveState

    val calibration: StateFlow<UserCalibrationEntity> = repository.calibration
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserCalibrationEntity())

    val allTimeBestCm: StateFlow<Float> = repository.allTimeBestJumpCm
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val standingBestCm: StateFlow<Float> = repository.standingBestJumpCm
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val oneFootBestCm: StateFlow<Float> = repository.oneFootBestJumpCm
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val twoFootBestCm: StateFlow<Float> = repository.twoFootBestJumpCm
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    private val sevenDaysAgoMs: Long = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L

    val weeklyAsphaltLoad: StateFlow<Float> = repository.observeWeeklyAsphaltLoad(sevenDaysAgoMs)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val weeklyJumpCount: StateFlow<Int> = repository.observeWeeklyJumpCount(sevenDaysAgoMs)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val totalLifetimeJumps: StateFlow<Int> = repository.totalLifetimeJumps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val recentSessions: StateFlow<List<WorkoutSessionEntity>> = repository.recentSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val exportDirectoryPath: String get() = exporter.directoryPath

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.getOrCreateCalibration()
        }
    }

    fun observeSessionDetail(sessionId: Long): Flow<SessionWithJumps?> =
        repository.observeSessionWithJumps(sessionId)

    // --- Live Workout Controls ---

    fun startWorkout(mode: TrainingMode) {
        SessionForegroundService.start(appContext, mode)
    }

    fun togglePauseResume() {
        when (liveSession.value.runState) {
            SessionRunState.ACTIVE -> SessionForegroundService.pause(appContext)
            SessionRunState.PAUSED -> SessionForegroundService.resume(appContext)
            SessionRunState.IDLE -> Unit
        }
    }

    fun stopWorkout() {
        SessionForegroundService.stop(appContext)
    }

    fun dump10sWaveform() {
        SessionForegroundService.dumpWaveform(appContext)
        _statusMessage.value = "10s waveform saved"
    }

    // --- Calibration Adjustments ---

    fun adjustTargetDunkCm(deltaCm: Float) {
        updateCal { cur ->
            cur.copy(targetDunkJumpCm = (cur.targetDunkJumpCm + deltaCm).coerceIn(30f, 140f))
        }
    }

    fun adjustStrictFactor(delta: Float) {
        updateCal { cur ->
            val rounded = ((cur.strictCalibrationFactor + delta) * 100f).roundToInt() / 100f
            cur.copy(strictCalibrationFactor = rounded.coerceIn(0.75f, 1.25f))
        }
    }

    fun adjustFreeFactor(delta: Float) {
        updateCal { cur ->
            val rounded = ((cur.freeApproachCalibrationFactor + delta) * 100f).roundToInt() / 100f
            cur.copy(freeApproachCalibrationFactor = rounded.coerceIn(0.75f, 1.25f))
        }
    }

    fun adjustTuckCompensationMs(deltaMs: Float) {
        updateCal { cur ->
            cur.copy(tuckCompensationMs = (cur.tuckCompensationMs + deltaMs).coerceIn(-60f, 80f))
        }
    }

    fun adjustRedZoneThreshold(deltaLoad: Float) {
        updateCal { cur ->
            cur.copy(redZoneLoadThreshold = (cur.redZoneLoadThreshold + deltaLoad).coerceIn(150f, 2000f))
        }
    }

    fun resetCalibrationDefaults() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveCalibration(UserCalibrationEntity())
            _statusMessage.value = "Defaults restored"
        }
    }

    private fun updateCal(transform: (UserCalibrationEntity) -> UserCalibrationEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = repository.getOrCreateCalibration()
            repository.saveCalibration(transform(current))
        }
    }

    // --- Offline CSV / JSON Exports ---

    fun exportSessionCsv(sessionId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val bundle = repository.getSessionWithJumps(sessionId)
            if (bundle == null) {
                _statusMessage.value = "Session not found"
                return@launch
            }
            runCatching {
                exporter.exportSession(bundle)
            }.onSuccess { res ->
                _statusMessage.value = "Exported ${res.jumpsCsvFile.name}"
            }.onFailure { err ->
                _statusMessage.value = "Export err: ${err.message?.take(18)}"
            }
        }
    }

    fun exportAllSessionsCsv() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val all = repository.getAllSessionsWithJumps()
                exporter.exportAllSessions(all)
            }.onSuccess { (count, _) ->
                _statusMessage.value = "Exported $count sessions"
            }.onFailure { err ->
                _statusMessage.value = "Export err: ${err.message?.take(18)}"
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}
