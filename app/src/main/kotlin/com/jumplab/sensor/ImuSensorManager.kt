package com.jumplab.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import com.jumplab.dsp.ImuRingBuffer
import com.jumplab.dsp.ImuSample
import com.jumplab.dsp.SampleRateEstimator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * High-rate (100–200 Hz+) hardware IMU pipeline for Galaxy Watch 7.
 *
 * Architecture:
 * 1. Hardware `SensorEvent` callbacks arrive on a dedicated `HandlerThread` (`JumpLabImuCallback`),
 *    never touching the UI main thread.
 * 2. Latest gyroscope readings `(gx, gy, gz)` are paired lock-free with each accelerometer sample
 *    using the monotonic `SensorEvent.timestamp` (nanoseconds), written into a 10-second lock-free
 *    [ImuRingBuffer], and pushed into a non-blocking [Channel].
 * 3. A dedicated single-thread background DSP dispatcher (`JumpLabDspThread`) drains the channel
 *    and invokes [onSample] in strict timestamp order.
 */
class ImuSensorManager(
    context: Context,
    ringCapacitySamples: Int = 2048, // >10s at 200 Hz
) {
    private val sensorManager: SensorManager? =
        context.getSystemService(SensorManager::class.java)

    private val accelSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val gyroSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    val hasRequiredSensors: Boolean
        get() = accelSensor != null && gyroSensor != null

    /** Lock-free 10-second raw waveform ring buffer for instant jump window dumps. */
    val ringBuffer = ImuRingBuffer(capacity = ringCapacitySamples)

    private val rateEstimator = SampleRateEstimator()
    private val running = AtomicBoolean(false)

    @Volatile
    var measuredHz: Float = 0f
        private set

    @Volatile
    private var latestGx: Float = 0f

    @Volatile
    private var latestGy: Float = 0f

    @Volatile
    private var latestGz: Float = 0f

    private var callbackThread: HandlerThread? = null
    private var dspDispatcher: ExecutorCoroutineDispatcher? = null
    private var dspScope: CoroutineScope? = null
    private var sampleChannel: Channel<ImuSample>? = null

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> {
                    latestGx = event.values[0]
                    latestGy = event.values[1]
                    latestGz = event.values[2]
                }

                Sensor.TYPE_ACCELEROMETER -> {
                    val ts = event.timestamp
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    val gx = latestGx
                    val gy = latestGy
                    val gz = latestGz

                    rateEstimator.update(ts)
                    measuredHz = rateEstimator.rateHz

                    // Zero-allocation write to the 10s lock-free seqlock ring buffer.
                    ringBuffer.write(ts, ax, ay, az, gx, gy, gz)

                    sampleChannel?.trySend(ImuSample(ts, ax, ay, az, gx, gy, gz))
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Starts IMU sampling at `SENSOR_DELAY_FASTEST` (with graceful fallback to `SENSOR_DELAY_GAME`
     * if fastest rate registration is rejected by OEM policy) and streams samples to [onSample]
     * on the dedicated DSP thread.
     *
     * @return true if sensors were registered successfully.
     */
    fun start(onSample: (ImuSample) -> Unit): Boolean {
        val sm = sensorManager ?: return false
        val accel = accelSensor ?: return false
        if (!running.compareAndSet(false, true)) return true

        rateEstimator.reset()
        measuredHz = 0f
        latestGx = 0f
        latestGy = 0f
        latestGz = 0f

        val channel = Channel<ImuSample>(
            capacity = 1024,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        sampleChannel = channel

        val dispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "JumpLabDspThread").apply {
                priority = Thread.NORM_PRIORITY + 1
            }
        }.asCoroutineDispatcher()
        dspDispatcher = dispatcher

        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        dspScope = scope
        scope.launch {
            for (sample in channel) {
                onSample(sample)
            }
        }

        val ht = HandlerThread("JumpLabImuCallback").apply { start() }
        callbackThread = ht
        val handler = Handler(ht.looper)

        val accelOk = registerWithFallback(sm, accel, handler)
        gyroSensor?.let { registerWithFallback(sm, it, handler) }

        if (!accelOk) {
            stop()
            return false
        }
        return true
    }

    private fun registerWithFallback(sm: SensorManager, sensor: Sensor, handler: Handler): Boolean {
        val fastestOk = runCatching {
            sm.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_FASTEST, handler)
        }.getOrDefault(false)
        if (fastestOk) return true
        return runCatching {
            sm.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_GAME, handler)
        }.getOrDefault(false)
    }

    /** Unregisters hardware listeners and shuts down background threads cleanly. */
    fun stop() {
        if (!running.compareAndSet(true, false)) return
        sensorManager?.unregisterListener(sensorListener)
        sampleChannel?.close()
        sampleChannel = null
        dspScope?.cancel()
        dspScope = null
        dspDispatcher?.close()
        dspDispatcher = null
        callbackThread?.quitSafely()
        callbackThread = null
        measuredHz = 0f
    }

    /**
     * Snapshots the last 10 seconds (or window `[sinceNs, untilNs]`) from the lock-free ring buffer.
     */
    fun dumpRecentWindow(
        sinceNs: Long = Long.MIN_VALUE,
        untilNs: Long = Long.MAX_VALUE,
    ): List<ImuSample> = ringBuffer.snapshot(sinceTimestampNs = sinceNs, untilTimestampNs = untilNs)
}
