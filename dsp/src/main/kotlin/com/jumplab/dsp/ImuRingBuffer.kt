package com.jumplab.dsp

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray

/**
 * Wait-free single-producer / lock-free multi-reader ring buffer of raw [ImuSample]s
 * (seqlock per slot, zero heap allocations on [write]).
 *
 * Used by the sensor pipeline to keep the last ~10 seconds of raw 200 Hz IMU data in memory
 * so any detected jump can dump its raw waveform window for offline calibration or debugging
 * without ever blocking the high-rate sensor thread.
 */
class ImuRingBuffer(val capacity: Int = 2048) {
    init {
        require(capacity >= 16) { "capacity must be >= 16" }
    }

    // Per-slot sequence counter: odd while writer is mutating slot, even when stable.
    private val seq = AtomicLongArray(capacity)
    private val timestamps = LongArray(capacity)
    private val ax = FloatArray(capacity)
    private val ay = FloatArray(capacity)
    private val az = FloatArray(capacity)
    private val gx = FloatArray(capacity)
    private val gy = FloatArray(capacity)
    private val gz = FloatArray(capacity)

    private val writeCursor = AtomicLong(0L)

    /** Total samples written since construction or [clear]. */
    val totalWritten: Long get() = writeCursor.get()

    /** Current number of readable samples (up to [capacity]). */
    val size: Int get() = minOf(writeCursor.get(), capacity.toLong()).toInt()

    /** Appends a sample (single writer thread). Zero allocations. */
    fun write(sample: ImuSample) {
        write(
            sample.timestampNs,
            sample.ax,
            sample.ay,
            sample.az,
            sample.gx,
            sample.gy,
            sample.gz,
        )
    }

    /** Primitive overload to avoid boxing/allocating on the hot sensor callback path. */
    fun write(
        timestampNs: Long,
        axVal: Float,
        ayVal: Float,
        azVal: Float,
        gxVal: Float,
        gyVal: Float,
        gzVal: Float,
    ) {
        val index = writeCursor.get()
        val slot = (index % capacity).toInt()
        val s0 = seq.get(slot)
        // Odd sequence signals active write.
        seq.set(slot, s0 + 1L)
        timestamps[slot] = timestampNs
        ax[slot] = axVal
        ay[slot] = ayVal
        az[slot] = azVal
        gx[slot] = gxVal
        gy[slot] = gyVal
        gz[slot] = gzVal
        // Even sequence publishes the slot with release semantics.
        seq.set(slot, s0 + 2L)
        writeCursor.lazySet(index + 1L)
    }

    /**
     * Copies up to the most recent [maxSamples] samples (or all samples within
     * `[sinceTimestampNs, untilTimestampNs]`) in chronological order.
     * Any slot overwritten mid-read is skipped cleanly via the seqlock check.
     */
    fun snapshot(
        sinceTimestampNs: Long = Long.MIN_VALUE,
        untilTimestampNs: Long = Long.MAX_VALUE,
        maxSamples: Int = capacity,
    ): List<ImuSample> {
        val head = writeCursor.get()
        if (head <= 0L) return emptyList()
        val count = minOf(head, capacity.toLong(), maxSamples.toLong()).toInt()
        val start = head - count
        val out = ArrayList<ImuSample>(count)
        for (i in 0 until count) {
            val idx = start + i
            val slot = (idx % capacity).toInt()
            val s1 = seq.get(slot)
            if ((s1 and 1L) != 0L) continue // writer active in this slot
            val ts = timestamps[slot]
            val lax = ax[slot]
            val lay = ay[slot]
            val laz = az[slot]
            val lgx = gx[slot]
            val lgy = gy[slot]
            val lgz = gz[slot]
            val s2 = seq.get(slot)
            if (s1 != s2) continue // slot mutated during read
            // Also verify writer hasn't wrapped past idx.
            if (writeCursor.get() - idx > capacity) continue
            if (ts in sinceTimestampNs..untilTimestampNs) {
                out.add(ImuSample(ts, lax, lay, laz, lgx, lgy, lgz))
            }
        }
        return out
    }

    fun clear() {
        writeCursor.set(0L)
    }
}
