package com.jumplab.sensor

import com.jumplab.data.JumpEventEntity
import com.jumplab.data.SessionWithJumps
import com.jumplab.data.WorkoutSessionEntity
import com.jumplab.dsp.ImuSample
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class RawCsvExporterTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `raw 200Hz logger writes header and exact sample rows`() {
        val exporter = RawCsvExporter(tempDir)
        val writer = exporter.openRawLoggerStream(sessionId = 7L, startTimeMs = 1700000000000L)
        writer.use { w ->
            w.append(ImuSample(1_000_000L, 0.1f, -0.2f, 9.81f, 0.01f, 0.02f, -0.03f))
            w.append(ImuSample(6_000_000L, 0.2f, -0.1f, 9.80f, 0.00f, 0.01f, 0.00f))
            assertEquals(2L, w.samplesWritten)
        }

        val lines = writer.file.readLines()
        assertEquals(3, lines.size)
        assertEquals(RawCsvExporter.RAW_IMU_HEADER, lines[0])
        assertTrue(lines[1].startsWith("1000000,0.10000,-0.20000,9.81000,"))
    }

    @Test
    fun `session export creates summary JSON and per-jump CSV`() {
        val exporter = RawCsvExporter(tempDir)
        val session = WorkoutSessionEntity(
            id = 42L,
            startTime = 1000L,
            endTime = 5000L,
            mode = "CMJ_TEST",
            jumpCount = 2,
            bestJumpCm = 63.4f,
            avgJumpCm = 59.2f,
            totalAsphaltLoad = 48.5f,
            notes = "Outdoor court",
        )
        val jumps = listOf(
            JumpEventEntity(1L, 42L, 2000L, 55.0f, 670f, 2.5f, 5.8f, 22.0f, 0.91f),
            JumpEventEntity(2L, 42L, 3500L, 63.4f, 719f, 2.8f, 6.3f, 26.5f, 0.95f),
        )

        val result = exporter.exportSession(SessionWithJumps(session, jumps))
        assertTrue(result.summaryJsonFile.exists())
        assertTrue(result.jumpsCsvFile.exists())

        val json = result.summaryJsonFile.readText()
        assertTrue(json.contains("\"sessionId\": 42"))
        assertTrue(json.contains("\"bestJumpCm\": 63.40"))

        val csvLines = result.jumpsCsvFile.readLines()
        assertEquals(3, csvLines.size)
        assertEquals(RawCsvExporter.JUMPS_CSV_HEADER, csvLines[0])
        assertTrue(csvLines[2].contains("63.40"))
    }
}
