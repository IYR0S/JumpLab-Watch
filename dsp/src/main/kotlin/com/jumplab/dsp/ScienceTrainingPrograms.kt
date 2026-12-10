package com.jumplab.dsp

/**
 * 7-minute Micro-Dose Science-Based Vertical Jump Fitness Program descriptor.
 *
 * Tailored specifically for a lean athlete profile (1.73m / ~59 kg, standing reach 223 cm):
 * - Corrects Force Deficit via Complex/Contrast training (Resistance + Plyo = ~15.9% vs 8.9% plyo-only)
 * - Develops Reactive Strength Index (RSI < 200ms ground contact) & Achilles stiffness
 * - Maximizes Approach Efficiency (+15%–25%) & arm-swing transfer (+10%–15%)
 */
data class ScienceProgram(
    val id: String,
    val dayBadge: String,
    val title: String,
    val subtitle: String,
    val scienceBasis: String,
    val durationMin: Int,
    val steps: List<GuidedStep>,
)

object ScienceTrainingPrograms {

    const val ID_GUIDED_PLYO = "guided_plyo"
    const val ID_DAY_1_POWER = "day1_power_plyo"
    const val ID_DAY_2_STRENGTH = "day2_strength_force"
    const val ID_DAY_3_SPEED_TENDON = "day3_speed_tendon"

    private fun restStep(id: String, seconds: Int, goal: String) = GuidedStep(
        id = id,
        stage = WorkoutStage.PLYO_MAIN,
        title = "מנוחה עצבית",
        technicalGoal = goal,
        prescription = "$seconds שניות מנוחה",
        sensorCheck = "המתנה להתאוששות ATP-PC",
        ttsCue = "מנוחה של $seconds שניות להתאוששות.",
        durationSeconds = seconds,
        isRest = true,
    )

    private val summaryStep = GuidedStep(
        id = "summary",
        stage = WorkoutStage.SUMMARY,
        title = "סיכום אימון (7 דק׳)",
        technicalGoal = "השוואת שיא, ממוצע ומרחק לסל",
        prescription = "האימון הושלם",
        sensorCheck = "הנתונים נשמרו בשעון",
        ttsCue = "כל הכבוד! סיימת אימון שבע דקות בהצלחה.",
    )

    /**
     * Day 1 (7 min): Complex Contrast (PAP) — Heavy isometric/unilateral force paired immediately
     * with max-effort vertical jumps to maximize fast-twitch IIX recruitment.
     */
    val day1PowerPlyo = ScienceProgram(
        id = ID_DAY_1_POWER,
        dayBadge = "יום א׳ • 7 דק׳",
        title = "כוח מתפרץ (Complex)",
        subtitle = "חימום • בולגרי נפיץ • 4 שיא • Drop",
        scienceBasis = "אימון משולב (כוח+פליאו) הוכח כיעיל כמעט פי 2 (PAP) מפליאו בלבד",
        durationMin = 7,
        steps = listOf(
            GuidedStep(
                id = "d1_warm",
                stage = WorkoutStage.WARMUP,
                title = "חימום פוגו מהיר",
                technicalGoal = "קפיציות קלה על כריות כף הרגל והנפות אגן",
                prescription = "60 שניות",
                sensorCheck = "חימום גידים",
                ttsCue = "יום ראשון, שבע דקות כוח מתפרץ. דקה חימום פוגו קל.",
                durationSeconds = 60,
            ),
            GuidedStep(
                id = "d1_contrast_load",
                stage = WorkoutStage.TECHNIQUE,
                title = "טעינת כוח (PAP)",
                technicalGoal = "דחיפת קיר/סקוואט בולגרי חזק — 5 חזרות לכל רגל להדלקת CNS",
                prescription = "45 שניות",
                sensorCheck = "הפעלת יחידות מוטוריות",
                ttsCue = "ארבעים וחמש שניות סקוואט בולגרי חזק, חמש חזרות לכל רגל להדלקת השרירים.",
                durationSeconds = 45,
            ),
            restStep("d1_rest_1", 60, "חלון PAP לשיא כוח (60 שנ׳)"),
            GuidedStep(
                id = "d1_max_approach",
                stage = WorkoutStage.PLYO_MAIN,
                title = "4 קפיצות שיא בהרצה",
                technicalGoal = "צעד Penultimate ארוך + הנפת ידיים מלאה לשיא גובה",
                prescription = "4 קפיצות שיא",
                sensorCheck = "מדידת שיא ומרחק לקרש",
                ttsCue = "ארבע קפיצות שיא בהרצה. נצל את התנופה והנף ידיים חזק!",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d1_rest_2", 75, "התאוששות CNS לפני Drop (75 שנ׳)"),
            GuidedStep(
                id = "d1_drop_jump",
                stage = WorkoutStage.PLYO_MAIN,
                title = "קפיצות עומק (RSI)",
                technicalGoal = "מגע קרקע קצר (<200ms) וזינוק מיידי למעלה",
                prescription = "4 קפיצות קפיציות",
                sensorCheck = "קפיציות ועומס נחיתה",
                ttsCue = "סיום: ארבע קפיצות עומק מהירות. גע ברצפה וקפוץ מיד כמו קפיץ.",
                targetJumps = 4,
                trainingMode = TrainingMode.CMJ_TEST,
            ),
            summaryStep,
        ),
    )

    /**
     * Day 2 (7 min): Relative Lower-Body Strength & Achilles/Patellar Armor — directly attacks
     * the Force Deficit typical of a 59 kg / 1.73m frame.
     */
    val day2StrengthForce = ScienceProgram(
        id = ID_DAY_2_STRENGTH,
        dayBadge = "יום ג׳ • 7 דק׳",
        title = "כוח רגליים יחסי (F0)",
        subtitle = "בולגרי • אגן רגל 1 • אכילס אקסצנטרי",
        scienceBasis = "אצל 59 ק״ג המגבלה העיקרית היא כוח מרבי יחסי (יחס כוח-משקל)",
        durationMin = 7,
        steps = listOf(
            GuidedStep(
                id = "d2_warm",
                stage = WorkoutStage.WARMUP,
                title = "מוביליטי אגן וקרסול",
                technicalGoal = "לאנג׳ים דינמיים וסיבובי קרסול",
                prescription = "50 שניות",
                sensorCheck = "פתיחת טווח תנועה",
                ttsCue = "יום שלישי, שבע דקות כוח רגליים יחסי. חמישים שניות לאנג׳ים וחימום.",
                durationSeconds = 50,
            ),
            GuidedStep(
                id = "d2_bulgarian",
                stage = WorkoutStage.PLYO_MAIN,
                title = "סקוואט בולגרי (F0)",
                technicalGoal = "ירידה איטית 3 שנ׳ + עלייה נפיצה — 6 חזרות לכל רגל",
                prescription = "60 שניות",
                sensorCheck = "כוח רגל אחת",
                ttsCue = "סקוואט בולגרי: שש חזרות לכל רגל, ירידה איטית ועלייה מתפרצת.",
                durationSeconds = 60,
            ),
            restStep("d2_rest_1", 45, "מנוחה קצרה (45 שנ׳)"),
            GuidedStep(
                id = "d2_glute_bridge",
                stage = WorkoutStage.PLYO_MAIN,
                title = "דחיפת אגן רגל אחת",
                technicalGoal = "פשיטת ירך חזקה (גלוטס והמסטרינג) — 8 לכל צד",
                prescription = "55 שניות",
                sensorCheck = "כוח פושטי ירך",
                ttsCue = "דחיפת אגן על רגל אחת: שמונה חזרות לכל רגל עם כיווץ מלא למעלה.",
                durationSeconds = 55,
            ),
            restStep("d2_rest_2", 45, "מנוחה לפני גידים (45 שנ׳)"),
            GuidedStep(
                id = "d2_ecc_calf",
                stage = WorkoutStage.PLYO_MAIN,
                title = "תאומים אקסצנטרי + קיר",
                technicalGoal = "30 שנ׳ ירידות עקב איטיות (אכילס) + 30 שנ׳ ישיבת קיר (פיקה)",
                prescription = "60 שניות",
                sensorCheck = "שריון גידים לאספלט",
                ttsCue = "דקה אחרונה: שלושים שניות תאומים אקסצנטרי איטי ושלושים שניות ישיבת קיר.",
                durationSeconds = 60,
            ),
            summaryStep,
        ),
    )

    /**
     * Day 3 (7 min): Approach Speed Conversion & Elastic Stiffness — targets +15–25% running jump
     * bonus over CMJ and single-leg explosiveness.
     */
    val day3SpeedTendon = ScienceProgram(
        id = ID_DAY_3_SPEED_TENDON,
        dayBadge = "יום ה׳ • 7 דק׳",
        title = "תנופה וקפיציות (RSI)",
        subtitle = "Penultimate • רגל אחת • פוגו מהיר",
        scienceBasis = "המרת מהירות אופקית (+20%) וקשיחות גיד אכילס לניתור בגובה 1.73 מ׳",
        durationMin = 7,
        steps = listOf(
            GuidedStep(
                id = "d3_warm",
                stage = WorkoutStage.WARMUP,
                title = "דילוגי A-Skip מהירים",
                technicalGoal = "הנפת ברך גבוהה ותנופת ידיים מתואמת",
                prescription = "60 שניות",
                sensorCheck = "חימום תנופה",
                ttsCue = "יום חמישי, שבע דקות תנופה וקפיציות. דקה דילוגי איי סקיפ.",
                durationSeconds = 60,
            ),
            GuidedStep(
                id = "d3_penultimate",
                stage = WorkoutStage.TECHNIQUE,
                title = "4 קפיצות Penultimate",
                technicalGoal = "צעד לפני-אחרון ארוך ונמוך + בלימה חדה לשתי רגליים",
                prescription = "4 קפיצות הרצה",
                sensorCheck = "יעילות המרת הרצה",
                ttsCue = "ארבע קפיצות הרצה בשתי רגליים. הארך צעד לפני אחרון ובלום חד.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d3_rest_1", 75, "התאוששות CNS (75 שנ׳)"),
            GuidedStep(
                id = "d3_single_leg",
                stage = WorkoutStage.PLYO_MAIN,
                title = "4 קפיצות שיא רגל 1",
                technicalGoal = "2 מרגל שמאל + 2 מרגל ימין • הנפת ברך חופשית למעלה",
                prescription = "4 קפיצות רגל אחת",
                sensorCheck = "שיא ONE_FOOT",
                ttsCue = "ארבע קפיצות מרגל אחת, שתיים מכל צד. זרוק את הברך החופשית למעלה.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d3_rest_2", 45, "מעבר לפוגו קפיצי (45 שנ׳)"),
            GuidedStep(
                id = "d3_stiff_pogo",
                stage = WorkoutStage.PLYO_MAIN,
                title = "פוגו קשיח (Stiff Pogo)",
                technicalGoal = "20 קפיצות מהירות ללא כיפוף ברך — מגע קרקע מינימלי",
                prescription = "35 שניות",
                sensorCheck = "קשיחות גיד אכילס",
                ttsCue = "סיום: שלושים וחמש שניות קפיצות פוגו מהירות וקשיחות על כריות כף הרגל.",
                durationSeconds = 35,
            ),
            summaryStep,
        ),
    )

    val guidedPlyoSession = ScienceProgram(
        id = ID_GUIDED_PLYO,
        dayBadge = "7 דק׳",
        title = "אימון ניתור מודרך",
        subtitle = "חימום • טכניקה • 2×4 שיא • סיכום",
        scienceBasis = "מיקרו-אימון 7 דקות בעצימות שיא עם מנוחת 75 שנ׳",
        durationMin = 7,
        steps = GuidedWorkoutPlan.defaultSteps,
    )

    val weeklyPrograms: List<ScienceProgram> = listOf(
        day1PowerPlyo,
        day2StrengthForce,
        day3SpeedTendon,
    )

    val allPrograms: List<ScienceProgram> = listOf(
        guidedPlyoSession,
        day1PowerPlyo,
        day2StrengthForce,
        day3SpeedTendon,
    )

    fun byId(id: String?): ScienceProgram =
        allPrograms.firstOrNull { it.id == id } ?: guidedPlyoSession
}
