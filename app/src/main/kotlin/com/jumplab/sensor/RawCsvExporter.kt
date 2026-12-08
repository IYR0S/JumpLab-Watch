package com.jumplab.sensor

import android.content.Context
import com.jumplab.data.JumpEventEntity
import com.jumplab.data.SessionWithJumps
import com.jumplab.data.WorkoutSessionEntity
import com.jumplab.dsp.ImuSample
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.FileWriter
import java.util.Locale

/**
 * 100% offline CSV & JSON exporter writing to app-scoped external storage:
 * `/sdcard/Android/data/com.jumplab.watch/files/exports/`
 *
 * Requires zero storage permissions on Android 14 / Wear OS 5 and can be pulled directly over
 * Wireless Debugging via `adb pull /sdcard/Android/data/com.jumplab.watch/files/exports/ ./`.
 */
class RawCsvExporter(private val exportDir: File) {

    init {
        if (!exportDir.exists()) {
            exportDir.mkdirs()
        }
    }

    val directoryPath: String get() = exportDir.absolutePath

    /**
     * Streaming 200 Hz raw IMU CSV writer (`timestamp_ns,ax,ay,az,gx,gy,gz`).
     */
    class RawImuStreamWriter internal constructor(val file: File) : Closeable {
        private val writer = BufferedWriter(FileWriter(file, false), 64 * 1024)

        var samplesWritten: Long = 0L
            private set

        init {
            writer.write(RAW_IMU_HEADER)
            writer.newLine()
        }

        fun append(sample: ImuSample) {
            writer.write(sample.timestampNs.toString())
            writer.write(",")
            writer.write(fmt(sample.ax))
            writer.write(",")
            writer.write(fmt(sample.ay))
            writer.write(",")
            writer.write(fmt(sample.az))
            writer.write(",")
            writer.write(fmt(sample.gx))
            writer.write(",")
            writer.write(fmt(sample.gy))
            writer.write(",")
            writer.write(fmt(sample.gz))
            writer.newLine()
            samplesWritten++
        }

        fun flush() {
            writer.flush()
        }

        override fun close() {
            runCatching {
                writer.flush()
                writer.close()
            }
        }
    }

    fun openRawLoggerStream(sessionId: Long, startTimeMs: Long): RawImuStreamWriter {
        if (!exportDir.exists()) exportDir.mkdirs()
        val file = File(exportDir, "raw_imu_s${sessionId}_$startTimeMs.csv")
        return RawImuStreamWriter(file)
    }

    /**
     * Dumps a 10-second raw IMU waveform window from [com.jumplab.dsp.ImuRingBuffer]
     * for offline inspection / Python/MATLAB plot verification.
     */
    fun exportWaveformSnapshot(
        sessionId: Long,
        tag: String,
        samples: List<ImuSample>,
    ): File {
        if (!exportDir.exists()) exportDir.mkdirs()
        val safeTag = tag.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(exportDir, "waveform_s${sessionId}_$safeTag.csv")
        RawImuStreamWriter(file).use { stream ->
            for (s in samples) {
                stream.append(s)
            }
        }
        return file
    }

    data class SessionExportResult(
        val summaryJsonFile: File,
        val jumpsCsvFile: File,
    )

    /**
     * Exports a completed workout session to `session_<id>_summary.json` and `session_<id>_jumps.csv`.
     */
    fun exportSession(bundle: SessionWithJumps): SessionExportResult {
        if (!exportDir.exists()) exportDir.mkdirs()
        val s = bundle.session
        val orderedJumps = bundle.jumps.sortedBy { it.timestampMs }

        val jsonFile = File(exportDir, "session_${s.id}_summary.json")
        jsonFile.writeText(buildSessionSummaryJson(s, orderedJumps))

        val csvFile = File(exportDir, "session_${s.id}_jumps.csv")
        BufferedWriter(FileWriter(csvFile, false)).use { w ->
            w.write(JUMPS_CSV_HEADER)
            w.newLine()
            orderedJumps.forEachIndexed { idx, j ->
                w.write(
                    String.format(
                        Locale.US,
                        "%d,%d,%d,%.2f,%.2f,%.3f,%.3f,%.2f,%.3f",
                        idx + 1,
                        j.id,
                        j.timestampMs,
                        j.heightCm,
                        j.flightTimeMs,
                        j.peakTakeoffG,
                        j.peakLandingG,
                        j.asphaltLoad,
                        j.confidence,
                    ),
                )
                w.newLine()
            }
        }
        return SessionExportResult(summaryJsonFile = jsonFile, jumpsCsvFile = csvFile)
    }

    /**
     * Bulk exports all stored sessions + an `all_sessions_index.json` manifest.
     * @return number of sessions exported and the index manifest [File].
     */
    fun exportAllSessions(allSessions: List<SessionWithJumps>): Pair<Int, File> {
        if (!exportDir.exists()) exportDir.mkdirs()
        for (bundle in allSessions) {
            exportSession(bundle)
        }
        val indexFile = File(exportDir, "all_sessions_index.json")
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"exportedAtMs\": ").append(System.currentTimeMillis()).append(",\n")
        sb.append("  \"sessionCount\": ").append(allSessions.size).append(",\n")
        sb.append("  \"sessions\": [\n")
        allSessions.forEachIndexed { idx, bundle ->
            val s = bundle.session
            sb.append("    {")
            sb.append("\"id\": ").append(s.id).append(", ")
            sb.append("\"mode\": \"").append(escapeJson(s.mode)).append("\", ")
            sb.append("\"startTime\": ").append(s.startTime).append(", ")
            sb.append("\"endTime\": ").append(s.endTime ?: "null").append(", ")
            sb.append("\"jumpCount\": ").append(s.jumpCount).append(", ")
            sb.append("\"bestJumpCm\": ").append(fmt2(s.bestJumpCm)).append(", ")
            sb.append("\"avgJumpCm\": ").append(fmt2(s.avgJumpCm)).append(", ")
            sb.append("\"totalAsphaltLoad\": ").append(fmt2(s.totalAsphaltLoad)).append(", ")
            sb.append("\"cutCount\": ").append(s.cutCount)
            sb.append("}")
            if (idx < allSessions.lastIndex) sb.append(",")
            sb.append("\n")
        }
        sb.append("  ]\n}\n")
        indexFile.writeText(sb.toString())
        return allSessions.size to indexFile
    }

    companion object {
        const val RAW_IMU_HEADER = "timestamp_ns,ax,ay,az,gx,gy,gz"
        const val JUMPS_CSV_HEADER =
            "jump_index,event_id,timestamp_ms,height_cm,flight_time_ms,peak_takeoff_g,peak_landing_g,asphalt_load,confidence"

        fun fromContext(context: Context): RawCsvExporter {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            return RawCsvExporter(File(base, "exports"))
        }

        private fun fmt(v: Float): String = String.format(Locale.US, "%.5f", v)
        private fun fmt2(v: Float): String = String.format(Locale.US, "%.2f", v)

        private fun escapeJson(raw: String): String = buildString(raw.length) {
            for (c in raw) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
        }

        internal fun buildSessionSummaryJson(
            s: WorkoutSessionEntity,
            jumps: List<JumpEventEntity>,
        ): String {
            val sb = StringBuilder()
            sb.append("{\n")
            sb.append("  \"sessionId\": ").append(s.id).append(",\n")
            sb.append("  \"mode\": \"").append(escapeJson(s.mode)).append("\",\n")
            sb.append("  \"startTimeMs\": ").append(s.startTime).append(",\n")
            sb.append("  \"endTimeMs\": ").append(s.endTime ?: "null").append(",\n")
            sb.append("  \"jumpCount\": ").append(s.jumpCount).append(",\n")
            sb.append("  \"bestJumpCm\": ").append(fmt2(s.bestJumpCm)).append(",\n")
            sb.append("  \"avgJumpCm\": ").append(fmt2(s.avgJumpCm)).append(",\n")
            sb.append("  \"totalAsphaltLoad\": ").append(fmt2(s.totalAsphaltLoad)).append(",\n")
            sb.append("  \"cutCount\": ").append(s.cutCount).append(",\n")
            sb.append("  \"bestCutPeakG\": ").append(fmt2(s.bestCutPeakG)).append(",\n")
            sb.append("  \"avgCutSplitMs\": ").append(fmt2(s.avgCutSplitMs)).append(",\n")
            sb.append("  \"notes\": \"").append(escapeJson(s.notes)).append("\",\n")
            sb.append("  \"jumps\": [\n")
            jumps.forEachIndexed { idx, j ->
                sb.append("    {")
                sb.append("\"index\": ").append(idx + 1).append(", ")
                sb.append("\"timestampMs\": ").append(j.timestampMs).append(", ")
                sb.append("\"heightCm\": ").append(fmt2(j.heightCm)).append(", ")
                sb.append("\"flightTimeMs\": ").append(fmt2(j.flightTimeMs)).append(", ")
                sb.append("\"peakTakeoffG\": ").append(String.format(Locale.US, "%.3f", j.peakTakeoffG)).append(", ")
                sb.append("\"peakLandingG\": ").append(String.format(Locale.US, "%.3f", j.peakLandingG)).append(", ")
                sb.append("\"asphaltLoad\": ").append(fmt2(j.asphaltLoad)).append(", ")
                sb.append("\"confidence\": ").append(String.format(Locale.US, "%.3f", j.confidence))
                sb.append("}")
                if (idx < jumps.lastIndex) sb.append(",")
                sb.append("\n")
            }
            sb.append("  ]\n}\n")
            return sb.toString()
        }
    }
}
