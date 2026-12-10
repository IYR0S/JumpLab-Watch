package com.jumplab.dsp

/** The 4 structured stages of a Samsung Health-style guided vertical jump workout. */
enum class WorkoutStage(val stepNumber: Int, val hebrewLabel: String) {
    WARMUP(1, "חימום דינמי"),
    TECHNIQUE(2, "תרגול טכניקה"),
    PLYO_MAIN(3, "בלוק פליאומטרי"),
    SUMMARY(4, "סיכום ביצועים"),
}

/**
 * One step inside a guided vertical jump workout.
 * All texts are concise (<= 20 words) for glanceable Wear OS reading and offline TTS.
 */
data class GuidedStep(
    val id: String,
    val stage: WorkoutStage,
    val title: String,
    val technicalGoal: String,
    val prescription: String,
    val sensorCheck: String,
    val ttsCue: String,
    /** Countdown duration in seconds (0 = rep-based / manual advance). */
    val durationSeconds: Int = 0,
    /** Target jump count for active plyo sets (0 = timed or drill). */
    val targetJumps: Int = 0,
    /** True when this step is a neural recovery rest interval. */
    val isRest: Boolean = false,
    /** Which detector mode should run during this step, if any. */
    val trainingMode: TrainingMode? = null,
)

/**
 * Compact 7-minute 4-stage guided vertical jump workout:
 * 1. Dynamic Warm-up (60s)
 * 2. Technique Drills (Arm Swing + Penultimate Step, ~90s)
 * 3. Main Plyo Block (2 sets × 4 max jumps + 75s CNS rest, ~4 min)
 * 4. Post-Workout Summary
 */
object GuidedWorkoutPlan {

    val defaultSteps: List<GuidedStep> = listOf(
        // Stage 1: Dynamic Warm-up (60s)
        GuidedStep(
            id = "warmup_pogo",
            stage = WorkoutStage.WARMUP,
            title = "חימום פוגו וקרסוליים",
            technicalGoal = "קפיציות קלה על כריות כף הרגל והנפות רגליים",
            prescription = "60 שניות חימום",
            sensorCheck = "הכנת גידים",
            ttsCue = "אימון שבע דקות. מתחילים בדקה חימום פוגו קל על כריות כף הרגל.",
            durationSeconds = 60,
        ),

        // Stage 2: Focused Technique Drills (~90s)
        GuidedStep(
            id = "tech_arm_swing",
            stage = WorkoutStage.TECHNIQUE,
            title = "1. תנופת ידיים + SSC",
            technicalGoal = "משיכת ידיים לאחור בירידה והנפה מתפרצת למעלה",
            prescription = "3 קפיצות טכניקה",
            sensorCheck = "סנכרון זרוע עם הניתוק",
            ttsCue = "שלוש קפיצות טכניקה: משוך ידיים אחורה בירידה והנף חזק למעלה בלי לעצור למטה.",
            targetJumps = 3,
            trainingMode = TrainingMode.DUNK_FREE,
        ),
        GuidedStep(
            id = "tech_penultimate",
            stage = WorkoutStage.TECHNIQUE,
            title = "2. צעד Penultimate",
            technicalGoal = "צעד לפני-אחרון ארוך ונמוך + בלימה מהירה",
            prescription = "3 קפיצות הרצה",
            sensorCheck = "המרת מהירות אופקית לגובה",
            ttsCue = "שלוש קפיצות הרצה: צעד לפני אחרון ארוך ונמוך ובלימה חדה לתוך הקרקע.",
            targetJumps = 3,
            trainingMode = TrainingMode.DUNK_FREE,
        ),

        // Stage 3: Main Plyo Block (2 max sets + 75s CNS recovery)
        GuidedStep(
            id = "plyo_set_1",
            stage = WorkoutStage.PLYO_MAIN,
            title = "סט 1 • קפיצות שיא",
            technicalGoal = "מקסימום גובה • נחיתה שקטה ורכה",
            prescription = "4 קפיצות שיא",
            sensorCheck = "מדידת שיא ועומס נחיתה",
            ttsCue = "סט ראשון: ארבע קפיצות שיא. תן הכל בכל קפיצה ונחת רך.",
            targetJumps = 4,
            trainingMode = TrainingMode.DUNK_FREE,
        ),
        GuidedStep(
            id = "plyo_rest_1",
            stage = WorkoutStage.PLYO_MAIN,
            title = "מנוחה עצבית",
            technicalGoal = "התאוששות מערכת העצבים (ATP-PC)",
            prescription = "75 שניות מנוחה",
            sensorCheck = "המתנה לסט אחרון",
            ttsCue = "עבודה מעולה. שבעים וחמש שניות מנוחה מלאה לפני הסט האחרון.",
            durationSeconds = 75,
            isRest = true,
        ),
        GuidedStep(
            id = "plyo_set_2",
            stage = WorkoutStage.PLYO_MAIN,
            title = "סט 2 • סיום שיא",
            technicalGoal = "פשיטה משולשת מלאה • הנפת ידיים לשיא",
            prescription = "4 קפיצות שיא",
            sensorCheck = "שבירת שיא ומרחק לקרש",
            ttsCue = "סט אחרון: ארבע קפיצות מקסימליות. דחוף חזק דרך הבהונות!",
            targetJumps = 4,
            trainingMode = TrainingMode.DUNK_FREE,
        ),

        // Stage 4: Summary
        GuidedStep(
            id = "summary",
            stage = WorkoutStage.SUMMARY,
            title = "סיכום אימון (7 דק׳)",
            technicalGoal = "השוואת שיא, ממוצע ומרחק לסל",
            prescription = "האימון הושלם",
            sensorCheck = "נתוני האימון נשמרו אופליין",
            ttsCue = "כל הכבוד! סיימת אימון שבע דקות והנתונים נשמרו.",
        ),
    )

    /** Computes a 0..100 technique score from session consistency and landing control. */
    fun techniqueScore(bestCm: Float, avgCm: Float, peakLandingG: Float, jumpCount: Int): Int {
        if (jumpCount <= 0 || bestCm <= 0f) return 0
        val consistency = (avgCm / bestCm).coerceIn(0f, 1f)
        val landingControl = when {
            peakLandingG <= 0f -> 0.85f
            peakLandingG <= 5.5f -> 1.0f
            peakLandingG <= 6.8f -> 0.82f
            else -> 0.65f
        }
        return ((consistency * 0.65f + landingControl * 0.35f) * 100f).toInt().coerceIn(40, 100)
    }
}
