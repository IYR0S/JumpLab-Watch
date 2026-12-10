package com.jumplab.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.jumplab.dsp.JumpCoach
import com.jumplab.dsp.ScienceTrainingPrograms
import com.jumplab.ui.screens.CalibrateScreen
import com.jumplab.ui.screens.CoachTipsScreen
import com.jumplab.ui.screens.GuidedWorkoutScreen
import com.jumplab.ui.screens.HistoryScreen
import com.jumplab.ui.screens.HomeScreen
import com.jumplab.ui.screens.LiveSessionScreen
import com.jumplab.ui.screens.SessionDetailScreen
import com.jumplab.ui.screens.TrainingPlanScreen
import com.jumplab.ui.theme.JumpLabTheme

private object Routes {
    const val HOME = "home"
    const val LIVE = "live"
    const val GUIDED = "guided/{programId}"
    const val TRAINING_PLAN = "training_plan"
    const val HISTORY = "history"
    const val COACH_TIPS = "coach_tips"
    const val SESSION_DETAIL = "session/{sessionId}"
    const val CALIBRATE = "calibrate"

    fun guided(programId: String = ScienceTrainingPrograms.ID_GUIDED_PLYO): String = "guided/$programId"
    fun sessionDetail(sessionId: Long): String = "session/$sessionId"
}

/**
 * Main Wear OS 5 entry point hosting the swipe-dismissable navigation graph for JumpLab Watch.
 */
class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* non-blocking */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        setContent {
            JumpLabTheme {
                JumpLabWatchApp()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
fun JumpLabWatchApp(vm: JumpLabViewModel = viewModel()) {
    val navController = rememberSwipeDismissableNavController()

    val liveSnapshot by vm.liveSession.collectAsStateWithLifecycle()
    val calibration by vm.calibration.collectAsStateWithLifecycle()
    val allTimeBestCm by vm.allTimeBestCm.collectAsStateWithLifecycle()
    val standingBestCm by vm.standingBestCm.collectAsStateWithLifecycle()
    val oneFootBestCm by vm.oneFootBestCm.collectAsStateWithLifecycle()
    val twoFootBestCm by vm.twoFootBestCm.collectAsStateWithLifecycle()
    val weeklyAsphaltLoad by vm.weeklyAsphaltLoad.collectAsStateWithLifecycle()
    val weeklyJumpCount by vm.weeklyJumpCount.collectAsStateWithLifecycle()
    val lifetimeJumps by vm.totalLifetimeJumps.collectAsStateWithLifecycle()
    val recentSessions by vm.recentSessions.collectAsStateWithLifecycle()
    val statusMessage by vm.statusMessage.collectAsStateWithLifecycle()

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                allTimeBestCm = allTimeBestCm,
                targetDunkCm = calibration.targetDunkJumpCm,
                activeRunState = liveSnapshot.runState,
                activeMode = liveSnapshot.mode,
                onStartMode = { mode ->
                    vm.clearStatusMessage()
                    vm.startWorkout(mode)
                    navController.navigate(Routes.LIVE)
                },
                onResumeActive = {
                    navController.navigate(Routes.LIVE)
                },
                onOpenGuided = {
                    vm.clearStatusMessage()
                    navController.navigate(Routes.guided(ScienceTrainingPrograms.ID_GUIDED_PLYO))
                },
                onOpenTrainingPlan = {
                    vm.clearStatusMessage()
                    navController.navigate(Routes.TRAINING_PLAN)
                },
                onOpenHistory = {
                    vm.clearStatusMessage()
                    navController.navigate(Routes.HISTORY)
                },
                onOpenCoachTips = {
                    vm.clearStatusMessage()
                    navController.navigate(Routes.COACH_TIPS)
                },
                onOpenCalibrate = {
                    vm.clearStatusMessage()
                    navController.navigate(Routes.CALIBRATE)
                },
            )
        }

        composable(Routes.TRAINING_PLAN) {
            TrainingPlanScreen(
                onStartProgram = { programId ->
                    navController.navigate(Routes.guided(programId))
                },
            )
        }

        composable(Routes.GUIDED) { backStackEntry ->
            val programId = backStackEntry.arguments?.getString("programId")
                ?: ScienceTrainingPrograms.ID_GUIDED_PLYO
            GuidedWorkoutScreen(
                programId = programId,
                snapshot = liveSnapshot,
                onStartSensorMode = { mode -> vm.startWorkout(mode) },
                onStopSensor = vm::stopWorkout,
                onExit = {
                    navController.popBackStack(Routes.HOME, inclusive = false)
                },
            )
        }

        composable(Routes.COACH_TIPS) {
            val latestJumpSession = recentSessions.firstOrNull { it.jumpCount > 0 }
            val personalized = JumpCoach.recommendFromSession(
                bestJumpCm = latestJumpSession?.bestJumpCm ?: 0f,
                avgJumpCm = latestJumpSession?.avgJumpCm ?: 0f,
                totalAsphaltLoad = latestJumpSession?.totalAsphaltLoad ?: 0f,
                redZoneThreshold = calibration.redZoneLoadThreshold,
                jumpCount = latestJumpSession?.jumpCount ?: 0,
            )
            CoachTipsScreen(personalizedCue = personalized)
        }

        composable(Routes.LIVE) {
            LiveSessionScreen(
                snapshot = liveSnapshot,
                onTogglePause = vm::togglePauseResume,
                onDumpWaveform = vm::dump10sWaveform,
                onStopAndExit = {
                    vm.stopWorkout()
                    navController.popBackStack(Routes.HOME, inclusive = false)
                },
            )
        }

        composable(Routes.HISTORY) {
            HistoryScreen(
                allTimeBestCm = allTimeBestCm,
                targetDunkCm = calibration.targetDunkJumpCm,
                totalLifetimeJumps = lifetimeJumps,
                standingBestCm = standingBestCm,
                oneFootBestCm = oneFootBestCm,
                twoFootBestCm = twoFootBestCm,
                weeklyAsphaltLoad = weeklyAsphaltLoad,
                weeklyJumpCount = weeklyJumpCount,
                sessions = recentSessions,
                statusMessage = statusMessage,
                onSelectSession = { sessionId ->
                    vm.clearStatusMessage()
                    navController.navigate(Routes.sessionDetail(sessionId))
                },
                onExportAll = vm::exportAllSessionsCsv,
            )
        }

        composable(Routes.SESSION_DETAIL) { backStackEntry ->
            val sessionId = backStackEntry.arguments
                ?.getString("sessionId")
                ?.toLongOrNull() ?: 0L
            val detail by vm.observeSessionDetail(sessionId).collectAsState(initial = null)
            SessionDetailScreen(
                bundle = detail,
                statusMessage = statusMessage,
                onExportCsv = vm::exportSessionCsv,
            )
        }

        composable(Routes.CALIBRATE) {
            CalibrateScreen(
                calibration = calibration,
                statusMessage = statusMessage,
                onAdjustTargetCm = vm::adjustTargetDunkCm,
                onAdjustStrictFactor = vm::adjustStrictFactor,
                onAdjustFreeFactor = vm::adjustFreeFactor,
                onAdjustTuckMs = vm::adjustTuckCompensationMs,
                onAdjustRedLoad = vm::adjustRedZoneThreshold,
                onExportAll = vm::exportAllSessionsCsv,
                onResetDefaults = vm::resetCalibrationDefaults,
            )
        }
    }
}
