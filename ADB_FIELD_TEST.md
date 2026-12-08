# JumpLab Watch — Galaxy Watch 7 Field-Testing & Calibration Guide

**Target Hardware:** Samsung Galaxy Watch 7 (40mm / 44mm, Exynos W1000, One UI 6 Watch / Wear OS 5, API 34)  
**Application ID:** `com.jumplab.watch`

---

## 1. Build & Run the Offline JVM Physics Verification Suite

From the repository root:

```bash
./gradlew test assembleDebug
```

- **Unit test report:** `dsp/build/reports/tests/test/index.html`
- **Installable Wear OS 5 APK:** `app/build/outputs/apk/debug/app-debug.apk`

---

## 2. Install APK on Galaxy Watch 7 over Wireless Debugging

Wear OS 5 uses **Wireless Debugging (TLS pairing)** rather than legacy TCP port 5555. Your computer and Galaxy Watch 7 must temporarily join the same 2.4 GHz / 5 GHz Wi-Fi network (or your phone's local hotspot) solely for the `adb install` step.

### Step 2.1 — Enable Developer Options on Galaxy Watch 7
1. Open **Settings** (gear icon) on the watch.
2. Scroll to **About watch** → **Software information**.
3. Tap **Software version** rapidly **7 times** until *"Developer mode turned on"* appears.
4. Swipe back to **Settings** → open **Developer options** (near the bottom).

### Step 2.2 — Pair & Connect via Wireless Debugging
1. In **Developer options**, toggle **ADB debugging** ON, then tap **Wireless debugging** and toggle it **ON** (*Allow on this network*).
2. Tap **Pair new device**. The watch displays:
   - **Wi-Fi pairing code** (6 digits, e.g. `482913`)
   - **IP address & Pairing Port** (e.g. `192.168.1.45:39127`)
3. On your computer, run:
   ```bash
   adb pair 192.168.1.45:39127
   # Enter pairing code when prompted: 482913
   ```
4. Once paired, swipe back one screen on the watch to the main **Wireless debugging** page and read the **Connect IP & Port** shown under *IP address & port* (note: **this port differs from the pairing port**, e.g. `192.168.1.45:41855`):
   ```bash
   adb connect 192.168.1.45:41855
   adb devices -l
   ```

### Step 2.3 — Install & Launch JumpLab Watch
```bash
adb -s 192.168.1.45:41855 install -r app/build/outputs/apk/debug/app-debug.apk

# Optional: launch directly from terminal
adb -s 192.168.1.45:41855 shell am start -n com.jumplab.watch/com.jumplab.ui.MainActivity
```

> **Outdoor Battery Tip:** Turn **Wireless debugging OFF** on the watch before heading to the court. JumpLab Watch runs 100% offline with Wi-Fi, LTE, and Bluetooth completely disabled.

---

## 3. Verify 200 Hz Sensor Sampling & WakeLock Discipline via ADB

While a `CMJ TEST` session is actively recording (`REC 200Hz`):

```bash
# 1. Confirm accelerometer & gyroscope active sampling rate (~200 Hz / 5.0 ms period)
adb shell dumpsys sensorservice | grep -i -E "JumpLab|accelerometer|gyroscope" -A 4

# 2. Confirm PARTIAL_WAKE_LOCK is held ONLY while recording is ACTIVE
adb shell dumpsys power | grep -i "JumpLab::ActiveImuSession"
```

Tap **PAUSE** or **STOP** on the watch and re-run the `dumpsys power` command: the output must be **empty** (WakeLock released immediately).

---

## 4. Pull Recorded Raw 200 Hz CSVs & Session Exports Offline

JumpLab writes all session summaries, jump tables, 10-second ring-buffer snapshots, and 200 Hz raw IMU streams to app-scoped external storage (`/sdcard/Android/data/com.jumplab.watch/files/exports/`), requiring zero internet or cloud sync.

### Pull All Exported Files to Your Computer
```bash
mkdir -p ./jumplab_exports

# List files currently stored on the watch
adb shell ls -lh /sdcard/Android/data/com.jumplab.watch/files/exports/

# Pull the entire exports directory
adb pull /sdcard/Android/data/com.jumplab.watch/files/exports/. ./jumplab_exports/
```

### Exported File Reference
| Filename Pattern | Produced When | Schema / Contents |
|---|---|---|
| `session_<id>_summary.json` | Session stopped or **EXPORT CSV / JSON** tapped | Session totals (`bestJumpCm`, `avgJumpCm`, `totalAsphaltLoad`, `cutCount`) + full jump array |
| `session_<id>_jumps.csv` | Session stopped or **EXPORT CSV / JSON** tapped | `jump_index,event_id,timestamp_ms,height_cm,flight_time_ms,peak_takeoff_g,peak_landing_g,asphalt_load,confidence` |
| `raw_imu_s<id>_<epoch>.csv` | **RAW LOGGER** mode session recorded | `timestamp_ns,ax,ay,az,gx,gy,gz` at full hardware ODR (~200 Hz) |
| `waveform_s<id>_10s_<epoch>.csv` | **CSV** ring-buffer button tapped on Live screen | Last 10 seconds of raw 200 Hz 6-DOF IMU samples from the lock-free ring buffer |
| `all_sessions_index.json` | **EXPORT ALL CSV** tapped in History or Calibrate | Master JSON index of every session on the watch |

---

## 5. 5-Jump 240 fps Slow-Motion Court Calibration Protocol

Flight-time physics ($h = \frac{1}{8} g t_{\text{air}}^2$) is exact when center-of-mass height at touchdown matches toe-off, but individual athletes exhibit small systematic offsets from ankle plantarflexion at toe-off vs. knee flexion ("leg tuck") at landing. A 5-minute slow-motion check locks your watch within **±1.0–1.5 cm** of optical ground truth.

### Step 5.1 — Watch Strap Placement
- Fasten the Galaxy Watch 7 **snugly** 1 finger-width above the wrist bone (ulnar styloid). A loose band adds parasitic slap shockwaves on asphalt landings.

### Step 5.2 — Capture 5 Reference Jumps at 240 fps
1. Set your smartphone camera to **Slow Motion — 240 fps** (`4.1667 ms` per frame) at ground/shoe level, perpendicular to your jump spot on flat asphalt.
2. On the watch, open **JumpLab →CALIBRATE → RESET DEFAULTS** (`CMJ FACTOR = 1.00x`, `TUCK COMP = 0 ms`).
3. Start **CMJ TEST** (hands on hips throughout jump & landing), wait 2 seconds standing still, and perform **5 sub-maximal to maximal vertical jumps** (~40 cm to 100% effort) with 10 seconds of quiet standing between jumps.
4. Tap **STOP** on the watch.

### Step 5.3 — Compute True Flight Time & Height from Video Frames
For each jump $k \in \{1..5\}$, scrub frame-by-frame in your phone's video player:
- $F_{\text{off},k}$: **first frame** where both shoe soles completely leave the asphalt.
- $F_{\text{on},k}$: **first frame** where either shoe sole makes initial contact with the asphalt.

Compute video flight time and ground-truth height:

$$t_{\text{video},k}\text{ (ms)} = \frac{F_{\text{on},k} - F_{\text{off},k}}{240.0} \times 1000, \qquad h_{\text{video},k}\text{ (cm)} = 100 \times \frac{9.80665 \times (t_{\text{video},k} / 1000)^2}{8}$$

### Step 5.4 — Dial In `TUCK COMP` and `CMJ / FREE FACTOR`
Pull `session_<id>_jumps.csv` (or inspect the 5 jumps directly on the watch under **HISTORY & PR**):

1. **Tuck Compensation (`TUCK COMP` in ms):**
   - Compute the average flight-time difference:
     $$\Delta t_{\text{tuck}} = \frac{1}{5} \sum_{k=1}^{5} \left(t_{\text{watch},k} - t_{\text{video},k}\right)$$
   - If you slightly bend your knees on landing, $t_{\text{watch}}$ will typically exceed $t_{\text{video}}$ by `+10` to `+25 ms`. Set **TUCK COMP** on the watch to the nearest `5 ms` increment.
2. **Multiplicative Scale Factor (`CMJ FACTOR` or `FREE FACTOR`):**
   - If you prefer pure linear scaling (or after setting `TUCK COMP`), compute:
     $$\text{Factor} = \frac{\sum_{k=1}^{5} h_{\text{video},k}}{\sum_{k=1}^{5} h_{\text{watch},k}}$$
   - Enter this value (`0.75x` – `1.25x`, step `0.01x`) under **CALIBRATE → CMJ FACTOR**.
   - Repeat 5 dunk-approach jumps with arm swing to tune **FREE FACTOR** independently for **DUNK / FREE** sessions.
