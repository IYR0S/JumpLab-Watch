#!/usr/bin/env python3
"""
Offline CLI helper for inspecting raw 200 Hz IMU CSV recordings pulled via `adb pull`
from JumpLab Watch (/sdcard/Android/data/com.jumplab.watch/files/exports/).

Usage:
    python3 tools/analyze_raw_csv.py ./jumplab_exports/raw_imu_s1_*.csv
"""

import csv
import math
import sys
from pathlib import Path

G = 9.80665


def summarize_raw_csv(path: Path) -> None:
    timestamps = []
    mags_g = []
    with path.open("r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            ts = int(row["timestamp_ns"])
            ax = float(row["ax"])
            ay = float(row["ay"])
            az = float(row["az"])
            mag = math.sqrt(ax * ax + ay * ay + az * az) / G
            timestamps.append(ts)
            mags_g.append(mag)

    n = len(timestamps)
    if n < 2:
        print(f"{path.name}: {n} samples (too short)")
        return

    dur_s = (timestamps[-1] - timestamps[0]) * 1e-9
    mean_hz = (n - 1) / dur_s if dur_s > 0 else 0.0
    dts_ms = [(timestamps[i] - timestamps[i - 1]) * 1e-6 for i in range(1, n)]
    max_gap_ms = max(dts_ms)
    peak_g = max(mags_g)
    min_g = min(mags_g)

    print(f"=== {path.name} ===")
    print(f"  Samples      : {n:,}")
    print(f"  Duration     : {dur_s:.2f} s")
    print(f"  Measured ODR : {mean_hz:.1f} Hz (max inter-sample gap: {max_gap_ms:.2f} ms)")
    print(f"  Min |a|      : {min_g:.3f} g  (<0.25 g indicates clean free-fall)")
    print(f"  Peak |a|     : {peak_g:.2f} g  (>3.50 g indicates asphalt landing shockwave)")


def main(argv: list[str]) -> int:
    if len(argv) < 2:
        print(__doc__.strip())
        return 1
    for arg in argv[1:]:
        summarize_raw_csv(Path(arg))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
