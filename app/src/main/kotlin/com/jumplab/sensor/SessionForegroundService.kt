package com.jumplab.sensor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.jumplab.R
import com.jumplab.data.JumpLabRepository
import com.jumplab.dsp.CoachingCue
import com.jumplab.dsp.CutEvent
import com.jumplab.dsp.EngineEvent
import com.jumplab.dsp.HapticTrigger
import com.jumplab.dsp.ImuSample
import com.jumplab.dsp.JumpAnalyticsSummary
import com.jumplab.dsp.JumpLabEngine
import com.jumplab.dsp.JumpResult
import com.jumplab.dsp.JumpState
import com.jumplab.dsp.JumpType
import com.jumplab.dsp.LoadZone
import com.jumplab.dsp.TrainingMode
import com.jumplab.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SessionRunState { IDLE, ACTIVE, PAUSED }

/**
 * Immutable snapshot observed by Wear Compose screens via [SessionForegroundService.liveState].
 */
data class LiveSessionSnapshot(
    val runState: SessionRunState = SessionRunState.IDLE,
    val sessionId: Long? = null,
    val mode: TrainingMode = TrainingMode.CMJ_TEST,
    val startTimeWallMs: Long = 0L,
    val measuredHz: Float = 0f,
    val jumpState: JumpState = JumpState.IDLE,
    // Jump metrics
    val lastJumpCm: Float = 0f,
    val lastFlightMs: Float = 0f,
    val lastPeakLandingG: Float = 0f,
    val lastConfidence: Float = 0f,
    val lastJumpType: JumpType = JumpType.STANDING,
    val sessionBestCm: Float = 0f,
    val avgJumpCm: Float = 0f,
    val allTimeBestCm: Float = 0f,
    val jumpCount: Int = 0,
    val isLastJumpPr: Boolean = false,
    val lastCoachingCue: CoachingCue? = null,
    val lastAnalytics: JumpAnalyticsSummary? = null,
    val recommendedRestSec: Int = 75,
    val looseStrapWarning: Boolean = false,
    val cnsFatigueWarning: Boolean = false,
    val virtualReachGauge: String = "",
    // Asphalt Tendon Load
    val totalAsphaltLoad: Float = 0f,
    val redZoneThreshold: Float = 600f,
    val loadFractionOfRed: Float = 0f,
    val loadZone: LoadZone = LoadZone.GREEN,
    // Lateral defense agility metrics
    val cutCount: Int = 0,
    val burstCount: Int = 0,
    val lastCutPeakG: Float = 0f,
    val bestCutPeakG: Float = 0f,
    val lastSplitMs: Float? = null,
    val avgSplitMs: Float = 0f,
    // Raw 200Hz CSV logger & export status
    val rawSamplesLogged: Long = 0L,
    val activeRawCsvName: String? = null,
    val lastExportMessage: String? = null,
    val sensorAvailable: Boolean = true,
)

/**
 * Standalone Wear OS 5 Foreground Service keeping 200 Hz IMU capture alive when the AMOLED screen
 * dims during outdoor basketball workouts.
 *
 * Foreground-service type rationale (Android 14 / API 34):
 * We use `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` (`subtype = high_rate_imu_biomechanics_workout_tracking`)
 * rather than `FOREGROUND_SERVICE_TYPE_HEALTH`. On API 34, `health` FGS mandates a runtime-granted
 * body/activity recognition permission (`ACTIVITY_RECOGNITION` or `BODY_SENSORS`), even when an app
 * never reads heart rate or step-counter APIs. Accelerometer & gyroscope are unprivileged physics
 * sensors (unlocked above 50 Hz via normal permission `HIGH_SAMPLING_RATE_SENSORS`), so `specialUse`
 * avoids unnecessary runtime permission dialogs or `SecurityException` crashes on Galaxy Watch 7.
 *
 * WakeLock discipline:
 * A `PARTIAL_WAKE_LOCK` is held **strictly** while [SessionRunState.ACTIVE]; it is released
 * immediately on [pauseSession], [stopSession], or [onDestroy].
 */
class SessionForegroundService : LifecycleService() {

    private lateinit var repository: JumpLabRepository
    private lateinit var sensorManager: ImuSensorManager
    private lateinit var haptics: HapticController
    private lateinit var exporter: RawCsvExporter

    private var wakeLock: PowerManager.WakeLock? = null
    private var engine: JumpLabEngine? = null
    private var rawWriter: RawCsvExporter.RawImuStreamWriter? = null
    private var activeSessionId: Long? = null
    private var activeMode: TrainingMode = TrainingMode.CMJ_TEST
    private var bootEpochOffsetMs: Long = 0L
    private var lastTelemetryEmitNs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        repository = JumpLabRepository.getInstance(this)
        sensorManager = ImuSensorManager(this)
        haptics = HapticController(this)
        exporter = RawCsvExporter.fromContext(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val modeName = intent.getStringExtra(EXTRA_MODE) ?: TrainingMode.CMJ_TEST.name
                val mode = runCatching { TrainingMode.valueOf(modeName) }.getOrDefault(TrainingMode.CMJ_TEST)
                startSession(mode)
            }
            ACTION_PAUSE -> pauseSession()
            ACTION_RESUME -> resumeSession()
            ACTION_STOP -> stopSession()
            ACTION_DUMP_WAVEFORM -> dumpRecentWaveform()
        }
        return START_NOT_STICKY
    }

    private fun startSession(mode: TrainingMode) {
        // Clean up any prior active session first.
        if (_liveState.value.runState != SessionRunState.IDLE) {
            teardownRecording(finalizeDb = true)
        }

        activeMode = mode
        bootEpochOffsetMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val nowWallMs = System.currentTimeMillis()

        promoteToForeground(mode, paused = false)
        acquireWakeLock()

        lifecycleScope.launch(Dispatchers.IO) {
            val cal = repository.getOrCreateCalibration()
            val allTimePr = repository.getAllTimeBestJumpCm()
            val standingPr = repository.getBestStandingJumpCm()
            val runningPr = repository.getBestRunningJumpCm()
            val sessionId = repository.startSession(mode = mode, startTimeWallMs = nowWallMs)
            activeSessionId = sessionId

            val newEngine = JumpLabEngine(
                mode = mode,
                calibration = cal.toEngineCalibration(),
                allTimeBestCm = allTimePr,
                standingBestCm = standingPr,
                runningBestCm = runningPr,
            )
            engine = newEngine

            val writer = if (mode == TrainingMode.RAW_LOGGER) {
                runCatching { exporter.openRawLoggerStream(sessionId, nowWallMs) }.getOrNull()
            } else {
                null
            }
            rawWriter = writer

            _liveState.value = LiveSessionSnapshot(
                runState = SessionRunState.ACTIVE,
                sessionId = sessionId,
                mode = mode,
                startTimeWallMs = nowWallMs,
                allTimeBestCm = allTimePr,
                redZoneThreshold = cal.redZoneLoadThreshold,
                activeRawCsvName = writer?.file?.name,
                sensorAvailable = sensorManager.hasRequiredSensors,
            )

            val started = sensorManager.start(::onImuSampleOnDspThread)
            if (!started) {
                releaseWakeLock()
                _liveState.update {
                    it.copy(
                        runState = SessionRunState.PAUSED,
                        sensorAvailable = false,
                        lastExportMessage = "IMU unavailable",
                    )
                }
            }
        }
    }

    private fun pauseSession() {
        if (_liveState.value.runState != SessionRunState.ACTIVE) return
        sensorManager.stop()
        rawWriter?.flush()
        // Immediately release CPU wake lock on pause.
        releaseWakeLock()
        _liveState.update { it.copy(runState = SessionRunState.PAUSED, measuredHz = 0f) }
        promoteToForeground(activeMode, paused = true)
    }

    private fun resumeSession() {
        if (_liveState.value.runState != SessionRunState.PAUSED) return
        acquireWakeLock()
        val ok = sensorManager.start(::onImuSampleOnDspThread)
        _liveState.update {
            it.copy(
                runState = if (ok) SessionRunState.ACTIVE else SessionRunState.PAUSED,
                sensorAvailable = ok,
            )
        }
        if (ok) {
            promoteToForeground(activeMode, paused = false)
        } else {
            releaseWakeLock()
        }
    }

    private fun stopSession() {
        teardownRecording(finalizeDb = true)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun dumpRecentWaveform() {
        val sid = activeSessionId ?: 0L
        val snapshot = sensorManager.dumpRecentWindow()
        if (snapshot.isEmpty()) return
        lifecycleScope.launch(Dispatchers.IO) {
            val file = exporter.exportWaveformSnapshot(
                sessionId = sid,
                tag = "10s_${System.currentTimeMillis()}",
                samples = snapshot,
            )
            _liveState.update { it.copy(lastExportMessage = "Saved ${file.name}") }
        }
    }

    /**
     * Executed strictly on `JumpLabDspThread` (single background thread).
     */
    private fun onImuSampleOnDspThread(sample: ImuSample) {
        val eng = engine ?: return

        rawWriter?.let { writer ->
            writer.append(sample)
            if (writer.samplesWritten % 400L == 0L) {
                writer.flush()
            }
        }

        val event = eng.process(sample)
        when (event) {
            is EngineEvent.Jump -> handleJumpDetected(eng, event)
            is EngineEvent.Cut -> handleCutDetected(eng, event.event)
            is EngineEvent.Rejected, null -> Unit
        }

        // Throttle ambient UI telemetry (Hz, detector state, raw sample count) to ~4 Hz.
        if (sample.timestampNs - lastTelemetryEmitNs >= 250_000_000L) {
            lastTelemetryEmitNs = sample.timestampNs
            val rawCount = rawWriter?.samplesWritten ?: 0L
            _liveState.update { prev ->
                prev.copy(
                    measuredHz = sensorManager.measuredHz,
                    jumpState = eng.jumpState,
                    rawSamplesLogged = rawCount,
                )
            }
        }
    }

    private fun handleJumpDetected(eng: JumpLabEngine, jumpEvent: EngineEvent.Jump) {
        val r: JumpResult = jumpEvent.result
        val load = jumpEvent.load
        val analytics = jumpEvent.analytics

        // Distinct Haptic Feedback priority:
        // 1) Red-zone or CNS fatigue warning -> strong double-pulse warning
        // 2) New PR (>= 1 cm) -> triumphant double-bump pattern
        // 3) Normal jump -> single crisp click
        when {
            analytics.hapticTrigger == HapticTrigger.FATIGUE_WARNING || load.crossedIntoRed ->
                haptics.vibrateRedZoneAlert()
            analytics.hapticTrigger == HapticTrigger.NEW_PR ->
                haptics.vibrateNewPr()
            else -> haptics.vibrateJumpDetected()
        }

        val newAllTime = maxOf(_liveState.value.allTimeBestCm, r.heightCm)
        _liveState.update { prev ->
            prev.copy(
                measuredHz = sensorManager.measuredHz,
                jumpState = eng.jumpState,
                lastJumpCm = r.heightCm,
                lastFlightMs = r.flightTimeMs,
                lastPeakLandingG = r.peakLandingG,
                lastConfidence = r.confidenceScore,
                lastJumpType = r.jumpType,
                sessionBestCm = eng.sessionBestCm,
                avgJumpCm = eng.averageJumpCm,
                allTimeBestCm = newAllTime,
                jumpCount = eng.jumpCount,
                isLastJumpPr = jumpEvent.isSessionBest || jumpEvent.isAllTimeBest,
                lastCoachingCue = jumpEvent.coachingCue,
                lastAnalytics = analytics,
                recommendedRestSec = analytics.recommendedRestSec,
                looseStrapWarning = analytics.looseStrapSuspected,
                cnsFatigueWarning = analytics.cnsFatigueDetected,
                virtualReachGauge = analytics.targetLabel,
                totalAsphaltLoad = load.totalLoad,
                loadFractionOfRed = load.fractionOfRed,
                loadZone = load.zone,
            )
        }

        val sid = activeSessionId ?: return
        val wallMs = bootEpochOffsetMs + r.timestampMs
        val count = eng.jumpCount
        val best = eng.sessionBestCm
        val avg = eng.averageJumpCm
        val totalLoad = load.totalLoad
        lifecycleScope.launch(Dispatchers.IO) {
            repository.recordJump(
                sessionId = sid,
                jump = r,
                wallTimestampMs = wallMs,
                jumpCount = count,
                bestJumpCm = best,
                avgJumpCm = avg,
                totalAsphaltLoad = totalLoad,
            )
        }
    }

    private fun handleCutDetected(eng: JumpLabEngine, cut: CutEvent) {
        haptics.vibrateLateralCut()
        val lat = eng.lateralDetector ?: return
        val cuts = lat.cutCount
        val bursts = lat.burstCount
        val bestG = lat.bestPeakG
        val avgSplit = lat.averageSplitMs

        _liveState.update { prev ->
            prev.copy(
                measuredHz = sensorManager.measuredHz,
                cutCount = cuts,
                burstCount = bursts,
                lastCutPeakG = cut.peakG,
                bestCutPeakG = bestG,
                lastSplitMs = cut.splitMs ?: prev.lastSplitMs,
                avgSplitMs = avgSplit,
            )
        }

        val sid = activeSessionId ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            repository.updateLateralStats(
                sessionId = sid,
                cutCount = cuts,
                bestCutPeakG = bestG,
                avgCutSplitMs = avgSplit,
            )
        }
    }

    private fun teardownRecording(finalizeDb: Boolean) {
        sensorManager.stop()
        releaseWakeLock()

        val writer = rawWriter
        rawWriter = null
        writer?.close()

        val sid = activeSessionId
        val eng = engine
        activeSessionId = null
        engine = null

        val endWallMs = System.currentTimeMillis()
        val jumpCount = eng?.jumpCount ?: 0
        val bestCm = eng?.sessionBestCm ?: 0f
        val avgCm = eng?.averageJumpCm ?: 0f
        val totalLoad = eng?.impact?.totalLoad ?: 0f
        val lat = eng?.lateralDetector
        val cutCount = lat?.cutCount ?: 0
        val bestCutG = lat?.bestPeakG ?: 0f
        val avgSplit = lat?.averageSplitMs ?: 0f
        val rawNote = writer?.let { "raw_csv=${it.file.name} (${it.samplesWritten} samples)" }

        _liveState.update {
            it.copy(
                runState = SessionRunState.IDLE,
                measuredHz = 0f,
                jumpState = JumpState.IDLE,
            )
        }

        if (finalizeDb && sid != null) {
            // Use Global/IO launch carefully because service may stop right after; run on independent IO thread.
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                repository.finishSession(
                    sessionId = sid,
                    endTimeWallMs = endWallMs,
                    jumpCount = jumpCount,
                    bestJumpCm = bestCm,
                    avgJumpCm = avgCm,
                    totalAsphaltLoad = totalLoad,
                    cutCount = cutCount,
                    bestCutPeakG = bestCutG,
                    avgCutSplitMs = avgSplit,
                    notes = rawNote,
                )
                // Auto-export completed session JSON + CSV for instant `adb pull`.
                repository.getSessionWithJumps(sid)?.let { bundle ->
                    runCatching { exporter.exportSession(bundle) }
                }
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            // 2-hour safety ceiling in case user walks away with an active session.
            acquire(2 * 60 * 60 * 1000L)
        }
        wakeLock = wl
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            if (wl.isHeld) {
                runCatching { wl.release() }
            }
        }
        wakeLock = null
    }

    private fun promoteToForeground(mode: TrainingMode, paused: Boolean) {
        val notification = buildNotification(mode, paused)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
    }

    private fun buildNotification(mode: TrainingMode, paused: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val statusLabel = if (paused) "PAUSED" else "REC 200Hz"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("JumpLab • ${mode.shortLabel()}")
            .setContentText(statusLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(pendingOpen)
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "JumpLab Active Session",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps high-rate IMU jump tracking active while watch display dims"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        teardownRecording(finalizeDb = true)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "jumplab_active_workout"
        private const val NOTIFICATION_ID = 7001
        private const val WAKE_LOCK_TAG = "JumpLab::ActiveImuSession"

        const val ACTION_START = "com.jumplab.action.START_SESSION"
        const val ACTION_PAUSE = "com.jumplab.action.PAUSE_SESSION"
        const val ACTION_RESUME = "com.jumplab.action.RESUME_SESSION"
        const val ACTION_STOP = "com.jumplab.action.STOP_SESSION"
        const val ACTION_DUMP_WAVEFORM = "com.jumplab.action.DUMP_WAVEFORM"
        const val EXTRA_MODE = "extra_training_mode"

        private val _liveState = MutableStateFlow(LiveSessionSnapshot())
        val liveState: StateFlow<LiveSessionSnapshot> = _liveState.asStateFlow()

        fun start(context: Context, mode: TrainingMode) {
            val intent = Intent(context, SessionForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            context.startService(
                Intent(context, SessionForegroundService::class.java).apply { action = ACTION_PAUSE },
            )
        }

        fun resume(context: Context) {
            context.startService(
                Intent(context, SessionForegroundService::class.java).apply { action = ACTION_RESUME },
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, SessionForegroundService::class.java).apply { action = ACTION_STOP },
            )
        }

        fun dumpWaveform(context: Context) {
            context.startService(
                Intent(context, SessionForegroundService::class.java).apply { action = ACTION_DUMP_WAVEFORM },
            )
        }
    }
}

fun TrainingMode.shortLabel(): String = when (this) {
    TrainingMode.CMJ_TEST -> "קפיצת CMJ"
    TrainingMode.DUNK_FREE -> "דאנק / חופשי"
    TrainingMode.LATERAL -> "תנועה צידית"
    TrainingMode.RAW_LOGGER -> "הקלטת 200Hz"
}
