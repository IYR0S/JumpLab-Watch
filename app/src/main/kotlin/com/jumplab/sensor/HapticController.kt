package com.jumplab.sensor

import android.content.Context
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Distinct outdoor-noticeable wrist haptic patterns on Galaxy Watch 7 (Wear OS 5 / API 34).
 *
 * - Normal jump detected: single crisp click.
 * - New Session or All-Time PR: triumphant double-bump crescendo.
 * - Asphalt Tendon Load RED zone crossed: strong double-pulse fatigue warning.
 * - Lateral defense cut detected: sharp agility tick.
 */
class HapticController(context: Context) {

    private val vibrator: Vibrator? =
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    private val alarmAttrs: VibrationAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)

    private val notificationAttrs: VibrationAttributes =
        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_NOTIFICATION)

    fun vibrateJumpDetected() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = VibrationEffect.createOneShot(40L, 210)
        v.vibrate(effect, notificationAttrs)
    }

    fun vibrateNewPr() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        // Triumphant double-bump crescendo
        val timings = longArrayOf(0L, 55L, 65L, 120L)
        val amplitudes = intArrayOf(0, 175, 0, 255)
        val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
        v.vibrate(effect, notificationAttrs)
    }

    fun vibrateRedZoneAlert() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        // Strong double-pulse joint/tendon fatigue warning
        val timings = longArrayOf(0L, 150L, 95L, 190L)
        val amplitudes = intArrayOf(0, 255, 0, 255)
        val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
        v.vibrate(effect, alarmAttrs)
    }

    fun vibrateLateralCut() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = VibrationEffect.createOneShot(28L, 190)
        v.vibrate(effect, notificationAttrs)
    }
}
