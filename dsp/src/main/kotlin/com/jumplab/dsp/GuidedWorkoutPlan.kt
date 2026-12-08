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
 * Offline 4-stage guided vertical jump workout plan:
 * 1. Dynamic Warm-up (3 min)
 * 2. Technique Drills (Arm Swing, SSC Load, Penultimate Step)
 * 3. Main Plyo Block (3 sets × 4 max jumps with 75s neural recovery rest)
 * 4. Post-Workout Performance Summary
 */
object GuidedWorkoutPlan {

    val defaultSteps: List<GuidedStep> = listOf(
        // Stage 1: Dynamic Warm-up (3 min total)
        GuidedStep(
            id = "warmup_pogo",
            stage = WorkoutStage.WARMUP,
            title = "קפיצות פוגו קלות",
            technicalGoal = "חימום גיד אכילס וקפיציות קרסוליים",
            prescription = "3 דקות חימום דינמי",
            sensorCheck = "זיהוי קצב קפיציות קל",
            ttsCue = "מתחילים חימום דינמי לשלוש דקות. קפיצות קלות על כריות כף הרגל והנפות רגליים.",
            durationSeconds = 180,
        ),

        // Stage 2: Technique Drills (3 steps + sensor check)
        GuidedStep(
            id = "tech_arm_swing",
            stage = WorkoutStage.TECHNIQUE,
            title = "1. תנופת ידיים",
            technicalGoal = "משיכת ידיים לאחור ב-45° והנפה מתפרצת למעלה",
            prescription = "3 חזרות תרגול",
            sensorCheck = "סנכרון שיא תאוצת זרוע עם הניתוק",
            ttsCue = "תרגיל טכניקה ראשון: תנופת ידיים. משוך ידיים אחורה בירידה והנף חזק למעלה בניתוק.",
            targetJumps = 3,
            trainingMode = TrainingMode.DUNK_FREE,
        ),
        GuidedStep(
            id = "tech_ssc_load",
            stage = WorkoutStage.TECHNIQUE,
            title = "2. טעינת קפיץ (SSC)",
            technicalGoal = "כיפוף ברכיים מהיר ללא עצירה בתחתית",
            prescription = "3 קפיצות CMJ",
            sensorCheck = "דחיפת המראה חדה ללא השהייה",
            ttsCue = "תרגיל שני: טעינת קפיץ. רד מהר לרבע סקוואט וזנק מיד למעלה בלי לעצור למטה.",
            targetJumps = 3,
            trainingMode = TrainingMode.CMJ_TEST,
        ),
        GuidedStep(
            id = "tech_penultimate",
            stage = WorkoutStage.TECHNIQUE,
            title = "3. צעד Penultimate",
            technicalGoal = "צעד לפני-אחרון ארוך ונמוך + בלימה מהירה",
            prescription = "3 קפיצות הרצה",
            sensorCheck = "המרת מהירות אופקית לגובה אנכי",
            ttsCue = "תרגיל שלישי: צעד לפני אחרון ארוך ונמוך, ואז בלימה קצרה וזינוק ישר למעלה.",
            targetJumps = 3,
            trainingMode = TrainingMode.DUNK_FREE,
        ),

        // Stage 3: Main Plyo Block (3 sets x 4 max jumps + 75s neural recovery)
        GuidedStep(
            id = "plyo_set_1",
            stage = WorkoutStage.PLYO_MAIN,
            title = "סט 1 • קפיצות שיא",
            technicalGoal = "מקסימום גובה • נחיתה שקטה ורכה",
            prescription = "4 קפיצות שיא",
            sensorCheck = "מדידת גובה, זמן אוויר ועומס נחיתה",
            ttsCue = "סט ראשון: ארבע קפיצות שיא. תן הכל בכל קפיצה ונחת רך על האספלט.",
            targetJumps = 4,
            trainingMode = TrainingMode.DUNK_FREE,
        ),
        GuidedStep(
            id = "plyo_rest_1",
            stage = WorkoutStage.PLYO_MAIN,
            title = "מנוחה עצבית",
            technicalGoal = "התאוששות מערכת העצבים (ATP-PC)",
            prescription = "75 שניות מנוחה",
            sensorCheck = "המתנה לסט הבא",
            ttsCue = "עבודה מעולה. קח שבעים וחמש שניות מנוחה מלאה להתאוששות מערכת העצבים.",
            durationSeconds = 75,
            isRest = true,
        ),
        GuidedStep(
            id = "plyo_set_2",
            stage = WorkoutStage.PLYO_MAIN,
            title = "סט 2 • קפיצות שיא",
            technicalGoal = "שמור על שיא הגובה • הנפת ידיים מלאה",
            prescription = "4 קפיצות שיא",
            sensorCheck = "מעקב עקביות ושבירת שיא אישי",
            ttsCue = "סט שני: ארבע קפיצות שיא. תזמן את הנפת הידיים עם פשיטת האגן.",
            targetJumps = 4,
            trainingMode = TrainingMode.DUNK_FREE,
        ),
        GuidedStep(
            id = "plyo_rest_2",
            stage = WorkoutStage.PLYO_MAIN,
            title = "מנוחה עצבית",
            technicalGoal = "התאוששות מלאה לפני הסט האחרון",
            prescription = "75 שניות מנוחה",
            sensorCheck = "המתנה לסט אחרון",
            ttsCue = "סט אחרון מתקרב. נוח שבעים וחמש שניות, שחרר רגליים והתכונן לשיא.",
            durationSeconds = 75,
            isRest = true,
        ),
        GuidedStep(
            id = "plyo_set_3",
            stage = WorkoutStage.PLYO_MAIN,
            title = "סט 3 • סיום שיא",
            technicalGoal = "פשיטה משולשת מלאה • נחיתה קפיצית",
            prescription = "4 קפיצות שיא",
            sensorCheck = "בדיקת שיא אימון ועומס גידים",
            ttsCue = "סט שלישי ואחרון: ארבע קפיצות מקסימליות. דחוף חזק דרך הבהונות!",
            targetJumps = 4,
            trainingMode = TrainingMode.DUNK_FREE,
        ),

        // Stage 4: Summary
        GuidedStep(
            id = "summary",
            stage = WorkoutStage.SUMMARY,
            title = "סיכום אימון",
            technicalGoal = "השוואת שיא, ממוצע ומרחק לסל",
            prescription = "האימון הושלם",
            sensorCheck = "נתוני האימון נשמרו אופליין",
            ttsCue = "כל הכבוד! האימון הושלם והנתונים נשמרו בשעון.",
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
