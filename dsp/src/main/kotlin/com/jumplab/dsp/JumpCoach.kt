package com.jumplab.dsp

/** Categories of jump biomechanics & technique coaching. */
enum class TipCategory(val label: String) {
    MOMENTUM("MOMENTUM"),
    ARM_SWING("ARM SWING"),
    TAKEOFF("TAKEOFF"),
    LANDING("LANDING"),
    RECOVERY("RECOVERY"),
}

/**
 * Actionable coaching cue tailored for a round Wear OS watch screen.
 *
 * @property shortCue ultra-concise 2–4 word cue for the live jump screen.
 * @property title short card title for the Coach Tips screen.
 * @property detail 1–2 sentence actionable biomechanical explanation.
 */
data class CoachingCue(
    val category: TipCategory,
    val shortCue: String,
    val title: String,
    val detail: String,
    val isWarning: Boolean = false,
)

/**
 * Pure-Kotlin biomechanical jump coach.
 *
 * Evaluates live jump telemetry ([JumpResult], [LoadUpdate], session best & jump count) to produce
 * immediate, data-driven technique cues, and provides a curated offline library of vertical-jump
 * mechanics tips (penultimate step momentum, arm-swing drive, triple extension, asphalt landing).
 */
object JumpCoach {

    /**
     * Generates the single highest-priority coaching cue for a just-completed jump.
     */
    fun analyzeJump(
        jump: JumpResult,
        load: LoadUpdate,
        sessionBestCm: Float,
        jumpCount: Int,
    ): CoachingCue {
        // 1. Safety / fatigue priority: Red-zone asphalt tendon load
        if (load.zone == LoadZone.RED) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "HIGH LOAD • REST",
                title = "Asphalt Red Zone",
                detail = "Tendon load is high. Rest 2-3 min or switch to low-impact footwork.",
                isWarning = true,
            )
        }

        // 2. Stiff / high-impact asphalt landing
        if (jump.peakLandingG >= 6.5f) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "SOFTEN LANDING",
                title = "Absorb Impact",
                detail = "Landing peaked at ${"%.1f".format(jump.peakLandingG)}G. Land on balls of feet and bend knees/hips quietly.",
                isWarning = true,
            )
        }

        // 3. Session power drop (neuromuscular fatigue)
        if (jumpCount >= 3 && sessionBestCm > 0f && jump.heightCm < sessionBestCm * 0.88f) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "REST 60-90s",
                title = "Power Drop Detected",
                detail = "Jump dropped >12% below session PR. Take 60-90s full rest before max-effort reps.",
            )
        }

        // 4. Low concentric push-off impulse -> need faster countermovement & triple extension
        if (jump.peakTakeoffG < 1.85f) {
            return if (jump.mode == DetectionMode.FREE_APPROACH) {
                CoachingCue(
                    category = TipCategory.MOMENTUM,
                    shortCue = "HARDER PENULTIMATE",
                    title = "Convert Approach Speed",
                    detail = "Push-off was ${"%.1f".format(jump.peakTakeoffG)}G. Lengthen your penultimate step and punch the block foot down.",
                )
            } else {
                CoachingCue(
                    category = TipCategory.TAKEOFF,
                    shortCue = "SNAP HIPS FASTER",
                    title = "Faster Dip & Drive",
                    detail = "Push-off was ${"%.1f".format(jump.peakTakeoffG)}G. Drop quickly into a quarter-squat and explode upward with zero pause.",
                )
            }
        }

        // 5. Free-approach arm-swing momentum transfer check
        if (jump.mode == DetectionMode.FREE_APPROACH && jump.peakTakeoffG < 2.35f) {
            return CoachingCue(
                category = TipCategory.ARM_SWING,
                shortCue = "DRIVE ARMS UP",
                title = "Aggressive Arm Swing",
                detail = "Swing both arms back on the penultimate step, then whip them skyward as your hips extend.",
            )
        }

        // 6. Low confidence often indicates mid-air leg tucking or uneven landing
        if (jump.confidenceScore < 0.65f) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "LAND TALL",
                title = "Avoid Early Leg Tuck",
                detail = "Keep legs extended until touchdown for accurate flight height and balanced landings.",
            )
        }

        // 7. Rising yellow-zone load reminder
        if (load.zone == LoadZone.YELLOW) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "STAY SPRINGY",
                title = "Yellow Load Zone",
                detail = "Asphalt load is building. Prioritize soft, springy landings and quality reps.",
            )
        }

        // 8. Strong, clean jump reinforcement
        return if (jump.mode == DetectionMode.FREE_APPROACH) {
            CoachingCue(
                category = TipCategory.MOMENTUM,
                shortCue = "GREAT MOMENTUM!",
                title = "Clean Momentum Transfer",
                detail = "Strong ${"%.1f".format(jump.peakTakeoffG)}G takeoff and controlled ${"%.1f".format(jump.peakLandingG)}G landing. Keep that rhythm.",
            )
        } else {
            CoachingCue(
                category = TipCategory.TAKEOFF,
                shortCue = "EXPLOSIVE PUSH!",
                title = "Strong Triple Extension",
                detail = "Clean ${"%.1f".format(jump.peakTakeoffG)}G drive. Keep ankles, knees, and hips snapping together.",
            )
        }
    }

    /**
     * Generates a personalized summary tip from recent session aggregates (used on the Coach Tips screen).
     */
    fun recommendFromSession(
        bestJumpCm: Float,
        avgJumpCm: Float,
        totalAsphaltLoad: Float,
        redZoneThreshold: Float,
        jumpCount: Int,
    ): CoachingCue {
        if (jumpCount <= 0) {
            return CoachingCue(
                category = TipCategory.MOMENTUM,
                shortCue = "START WITH CMJ",
                title = "Baseline Your Vertical",
                detail = "Run 3-5 strict CMJ jumps first to measure raw leg power, then compare with Dunk/Free arm-swing.",
            )
        }
        if (redZoneThreshold > 0f && totalAsphaltLoad >= redZoneThreshold * 0.85f) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "DELOAD TODAY",
                title = "High Recent Asphalt Load",
                detail = "Your last session hit ${"%.0f".format(totalAsphaltLoad)} load. Warm up calves/patellar tendons and cap max jumps.",
                isWarning = true,
            )
        }
        if (bestJumpCm > 0f && avgJumpCm < bestJumpCm * 0.86f && jumpCount >= 4) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "LONGER REST",
                title = "Consistency Gap",
                detail = "Avg (${"%.1f".format(avgJumpCm)}cm) trailed PR (${"%.1f".format(bestJumpCm)}cm). Rest 60-90s between max attempts.",
            )
        }
        return CoachingCue(
            category = TipCategory.ARM_SWING,
            shortCue = "CHAIN MOMENTUM",
            title = "Unlock +5-10 cm",
            detail = "Pair a long, low penultimate step with a fast double-arm whip to add approach height above your CMJ.",
        )
    }

    /** Curated offline technique library browseable anytime on the watch. */
    val techniqueLibrary: List<CoachingCue> = listOf(
        CoachingCue(
            category = TipCategory.MOMENTUM,
            shortCue = "PENULTIMATE STEP",
            title = "Long Penultimate Step",
            detail = "Take a long, low second-to-last stride to drop your hips while carrying horizontal speed into the plant.",
        ),
        CoachingCue(
            category = TipCategory.MOMENTUM,
            shortCue = "BLOCK & CONVERT",
            title = "Punch The Block Foot",
            detail = "Plant your final foot slightly ahead of your hips with a stiff ankle to convert forward speed straight up.",
        ),
        CoachingCue(
            category = TipCategory.ARM_SWING,
            shortCue = "DOUBLE ARM WHIP",
            title = "Time The Arm Swing",
            detail = "Swing arms behind your hips during the penultimate step, then whip them forcefully upward as you push off.",
        ),
        CoachingCue(
            category = TipCategory.TAKEOFF,
            shortCue = "NO BOTTOM PAUSE",
            title = "Use Stretch-Shortening",
            detail = "In CMJ, reverse from dip to jump immediately. Pausing at the bottom leaks elastic tendon energy.",
        ),
        CoachingCue(
            category = TipCategory.TAKEOFF,
            shortCue = "TRIPLE EXTENSION",
            title = "Full Triple Extension",
            detail = "Extend hips, knees, and ankles completely through the toes before leaving the asphalt.",
        ),
        CoachingCue(
            category = TipCategory.LANDING,
            shortCue = "QUIET LANDING",
            title = "Protect Knees On Asphalt",
            detail = "Touch down forefoot-first and sink into hips. Quiet landings cut peak G-force and patellar tendon load.",
        ),
        CoachingCue(
            category = TipCategory.RECOVERY,
            shortCue = "QUALITY OVER VOLUME",
            title = "Rest 60-90s For Max Vert",
            detail = "Vertical power uses the ATP-PC system. Rest 60-90s between max jumps to train peak explosiveness.",
        ),
    )
}
