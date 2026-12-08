# JumpLab Watch — Offline Vertical Jump & Asphalt Impact Lab

Standalone, 100% offline **Wear OS 5 (Android 14 / API 34)** biomechanics training lab for the **Samsung Galaxy Watch 7**, engineered for outdoor basketball vertical jump testing, perimeter defense agility drills, and cumulative asphalt tendon-load monitoring.

## Module Architecture

- **`:dsp` (`com.jumplab.dsp` — Pure Kotlin/JVM, ZERO Android imports)**
  - `ImuSample.kt` & `Quaternion.kt`: Monotonic nanosecond 6-DOF sensor vectors & exact sensor→world quaternion algebra.
  - `MadgwickFilter.kt` & `WorldFrameEstimator.kt`: 6-DOF Madgwick AHRS with dynamic accelerometer magnitude gating (coasts on gyro during high-G push-off, 0G free-fall, and 6G+ asphalt shockwaves) to isolate true world-vertical acceleration (`linearWorldAz = worldAz - g`) at any wrist tilt.
  - `SignalFilters.kt`: Pre-warped bilinear 2nd-order Butterworth Low-Pass / High-Pass filters with runtime sample-rate adaptation, O(1) sliding-window RMS/variance stats, and device gravity baseline estimator.
  - `JumpDetector.kt`: Real-time state machine (`IDLE → UNWEIGHTING → TAKEOFF → AIRBORNE → LANDING_IMPACT → COOLDOWN`) supporting `STRICT_CMJ` and `FREE_APPROACH` modes with retrospective sub-sample takeoff/landing edge regression and false-positive rejection guards (`[200 ms, 950 ms]` flight window, propulsion impulse check, free-fall plateau quality, landing shockwave requirement).
  - `ImpactAnalyzer.kt`: Per-landing peak G, 80 ms >2.0G impact impulse integration, and monotonic session **Asphalt Tendon Load Score** (`GREEN`, `YELLOW`, `RED`).
  - `LateralAgilityDetector.kt`: World-horizontal plane Change-of-Direction (`>2.2G`) cut & burst detector with split timing.
  - `ImuRingBuffer.kt`: Wait-free seqlock ring buffer holding the last 10+ seconds of 200 Hz raw IMU samples.
- **`:app` (`com.jumplab.*` — Wear OS 5 Compose + Room + Foreground Service)**
  - `com.jumplab.sensor`: `ImuSensorManager` (dedicated `HandlerThread` + single-thread DSP worker), `SessionForegroundService` (`specialUse` FGS + strict active-only `PARTIAL_WAKE_LOCK`), `HapticController` (`VibrationEffect` patterns for normal jump, PR crescendo, and Red-Zone warning), and `RawCsvExporter`.
  - `com.jumplab.data`: Room SQLite persistence (`WorkoutSessionEntity`, `JumpEventEntity`, `UserCalibrationEntity`).
  - `com.jumplab.ui`: Sunlight-readable `#000000` AMOLED Jetpack Compose for Wear OS screens with rotary bezel/crown support.

## Quick Commands

```bash
./gradlew test assembleDebug
```

See [`ADB_FIELD_TEST.md`](ADB_FIELD_TEST.md) for Wireless Debugging installation on Galaxy Watch 7, `adb pull` offline CSV export commands, and the 5-jump 240 fps slow-motion calibration protocol.
