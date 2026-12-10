package com.jumplab.dsp

/**
 * Science-based vertical jump fitness program descriptor (pure Kotlin).
 * Designed around Force-Velocity profiling, Stretch-Shortening Cycle (SSC) plyometrics,
 * 48-hour CNS recovery, and patellar/Achilles tendon armor for outdoor asphalt basketball.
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
        ttsCue = "מנוחה של $seconds שניות להתאוששות מערכת העצבים.",
        durationSeconds = seconds,
        isRest = true,
    )

    private val summaryStep = GuidedStep(
        id = "summary",
        stage = WorkoutStage.SUMMARY,
        title = "סיכום אימון",
        technicalGoal = "השוואת שיא, ממוצע ומרחק לסל",
        prescription = "האימון הושלם",
        sensorCheck = "הנתונים נשמרו בשעון",
        ttsCue = "כל הכבוד! סיימת את האימון בהצלחה.",
    )

    val day1PowerPlyo = ScienceProgram(
        id = ID_DAY_1_POWER,
        dayBadge = "יום א׳",
        title = "כוח מתפרץ ופליאו",
        subtitle = "סקוואט קפיצה • Drop • שיא • גיד פיקה",
        scienceBasis = "עקרון SSC וגיוס יחידות מוטוריות (מנוחה 75-90 שנ')",
        durationMin = 18,
        steps = listOf(
            GuidedStep(
                id = "d1_warm",
                stage = WorkoutStage.WARMUP,
                title = "חימום פוגו וקרסוליים",
                technicalGoal = "קפיצות קלות על כריות כף הרגל והנפות אגן",
                prescription = "3 דקות",
                sensorCheck = "הכנת גידים",
                ttsCue = "יום ראשון: כוח מתפרץ. מתחילים בשלוש דקות חימום דינמי וקפיצות פוגו קלות.",
                durationSeconds = 180,
            ),
            GuidedStep(
                id = "d1_squat_jump_1",
                stage = WorkoutStage.TECHNIQUE,
                title = "סקוואט קפיצה (סט 1)",
                technicalGoal = "עצירה של שנייה ב-90° וזינוק נפיץ (כוח קונצנטרי)",
                prescription = "5 קפיצות CMJ",
                sensorCheck = "מדידת גובה וכוח המראה",
                ttsCue = "סקוואט קפיצה: רד לתשעים מעלות, עצור שנייה ופרוץ למעלה. חמש חזרות.",
                targetJumps = 5,
                trainingMode = TrainingMode.CMJ_TEST,
            ),
            restStep("d1_rest_1", 75, "התאוששות כוח מתפרץ (75 שנ')"),
            GuidedStep(
                id = "d1_drop_jump",
                stage = WorkoutStage.PLYO_MAIN,
                title = "קפיצות עומק (Drop)",
                technicalGoal = "מגע קרקע קצר ביותר (<200ms) וזינוק מיידי למעלה",
                prescription = "4 קפיצות קפיציות",
                sensorCheck = "מהירות מעבר ועומס נחיתה",
                ttsCue = "קפיצות עומק: צעד ממדרגה נמוכה וזנק מיד למעלה כמו קפיץ. ארבע חזרות.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d1_rest_2", 90, "התאוששות CNS מקסימלית (90 שנ')"),
            GuidedStep(
                id = "d1_max_approach",
                stage = WorkoutStage.PLYO_MAIN,
                title = "קפיצות שיא בהרצה",
                technicalGoal = "צעד Penultimate ארוך + הנפת ידיים לשיא גובה",
                prescription = "4 קפיצות שיא",
                sensorCheck = "שבירת שיא ומרחק לקרש",
                ttsCue = "בלוק שיא: ארבע קפיצות הרצה מקסימליות עם הנפת ידיים מלאה.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d1_rest_3", 60, "מעבר להגנת גידים (60 שנ')"),
            GuidedStep(
                id = "d1_iso_wall",
                stage = WorkoutStage.PLYO_MAIN,
                title = "ישיבת קיר איזומטרית",
                technicalGoal = "שיכוך כאב וחיזוק גיד הפיקה (Spanish/Wall Sit)",
                prescription = "40 שניות החזקה",
                sensorCheck = "טיימר החזקה יציב",
                ttsCue = "סיום הגנת גידים: ישיבת קיר בזווית שישים מעלות לארבעים שניות.",
                durationSeconds = 40,
            ),
            summaryStep,
        ),
    )

    val day2StrengthForce = ScienceProgram(
        id = ID_DAY_2_STRENGTH,
        dayBadge = "יום ג׳",
        title = "כוח רגליים ואקסצנטרי",
        subtitle = "בולגרי • גלוטס • תאומים אקסצנטרי",
        scienceBasis = "הגדלת תקרת כוח מרבי (Force) ושריון גיד אכילס לאספלט",
        durationMin = 16,
        steps = listOf(
            GuidedStep(
                id = "d2_warm",
                stage = WorkoutStage.WARMUP,
                title = "מוביליטי אגן וקרסול",
                technicalGoal = "לאנג׳ים דינמיים וסיבובי קרסוליים לטווח תנועה מלא",
                prescription = "2.5 דקות",
                sensorCheck = "חימום מפרקים",
                ttsCue = "יום כוח רגליים. מתחילים בשתיים וחצי דקות של מוביליטי אגן ולאנג׳ים.",
                durationSeconds = 150,
            ),
            GuidedStep(
                id = "d2_bulgarian_1",
                stage = WorkoutStage.PLYO_MAIN,
                title = "סקוואט בולגרי נפיץ",
                technicalGoal = "ירידה מבוקרת 2 שנ׳ ועלייה מתפרצת — 6 חזרות לכל רגל",
                prescription = "45 שניות עבודה",
                sensorCheck = "קצב עלייה נפיץ",
                ttsCue = "סקוואט בולגרי: שש חזרות לכל רגל. רד לאט ועלה הכי מהר שאפשר.",
                durationSeconds = 45,
            ),
            restStep("d2_rest_1", 60, "התאוששות שרירית (60 שנ')"),
            GuidedStep(
                id = "d2_glute_bridge",
                stage = WorkoutStage.PLYO_MAIN,
                title = "דחיפת אגן רגל אחת",
                technicalGoal = "כיווץ ישבן מלא בפסגה — 8 חזרות לכל רגל (המסטרינג ואגן)",
                prescription = "45 שניות עבודה",
                sensorCheck = "הפעלת פושטי ירך",
                ttsCue = "דחיפת אגן על רגל אחת: שמונה חזרות לכל צד עם דחיפה חדה למעלה.",
                durationSeconds = 45,
            ),
            restStep("d2_rest_2", 45, "מנוחה קצרה (45 שנ')"),
            GuidedStep(
                id = "d2_ecc_calf",
                stage = WorkoutStage.PLYO_MAIN,
                title = "תאומים אקסצנטרי איטי",
                technicalGoal = "עלייה מהירה על בהונות + ירידה איטית של 3 שנ׳ (שריון אכילס)",
                prescription = "50 שניות (10 חזרות)",
                sensorCheck = "חיזוק גיד אכילס",
                ttsCue = "הרמות עקבים אקסצנטריות: עלה מהר ורד לאט במשך שלוש שניות. עשר חזרות.",
                durationSeconds = 50,
            ),
            restStep("d2_rest_3", 60, "התאוששות לפני ניתורים (60 שנ')"),
            GuidedStep(
                id = "d2_skater",
                stage = WorkoutStage.PLYO_MAIN,
                title = "ניתורים צידיים (Skater)",
                technicalGoal = "בלימה יציבה על רגל אחת + דחיפה הצידה",
                prescription = "40 שניות עבודה",
                sensorCheck = "יציבות קרסול וברך",
                ttsCue = "ניתורים צידיים: קפוץ מצד לצד ובלום יציב על רגל אחת.",
                durationSeconds = 40,
            ),
            summaryStep,
        ),
    )

    val day3SpeedTendon = ScienceProgram(
        id = ID_DAY_3_SPEED_TENDON,
        dayBadge = "יום ה׳",
        title = "תנופה ושריון גידים",
        subtitle = "Penultimate • Broad • רגל אחת • תאומים",
        scienceBasis = "המרת מהירות אופקית לגובה (Velocity-End) + קשיחות גידים",
        durationMin = 17,
        steps = listOf(
            GuidedStep(
                id = "d3_warm",
                stage = WorkoutStage.WARMUP,
                title = "חימום וריצה קלה",
                technicalGoal = "דילוגים גבוהים (A-Skips) והנפות ידיים",
                prescription = "2.5 דקות",
                sensorCheck = "העלאת דופק וקפיציות",
                ttsCue = "יום תנופה ומהירות. מתחילים בדילוגים גבוהים והנפות ידיים.",
                durationSeconds = 150,
            ),
            GuidedStep(
                id = "d3_penultimate",
                stage = WorkoutStage.TECHNIQUE,
                title = "תרגול Penultimate",
                technicalGoal = "צעד לפני-אחרון ארוך ונמוך + בלימת רגל קדמית",
                prescription = "4 קפיצות תרגול",
                sensorCheck = "סנכרון זרוע ובלימה",
                ttsCue = "ארבע קפיצות תרגול לצעד הלפני אחרון. הארך את הצעד ובלום חד לתוך הקרקע.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d3_rest_1", 75, "התאוששות עצבית (75 שנ')"),
            GuidedStep(
                id = "d3_broad",
                stage = WorkoutStage.PLYO_MAIN,
                title = "קפיצות לרוחק (Broad)",
                technicalGoal = "הפקת כוח אופקי מקסימלי + נחיתה רכה ושקטה",
                prescription = "4 קפיצות לרוחק",
                sensorCheck = "פיצוץ אגן ונחיתה",
                ttsCue = "ארבע קפיצות לרוחק מהמקום. משוך ידיים אחורה וזנק קדימה הכי רחוק שאפשר.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d3_rest_2", 75, "התאוששות עצבית (75 שנ')"),
            GuidedStep(
                id = "d3_single_leg",
                stage = WorkoutStage.PLYO_MAIN,
                title = "קפיצות שיא רגל אחת",
                technicalGoal = "2 קפיצות מרגל שמאל + 2 מרגל ימין • הנפת ברך גבוהה",
                prescription = "4 קפיצות רגל אחת",
                sensorCheck = "זיהוי ONE_FOOT ושיא",
                ttsCue = "ארבע קפיצות מרגל אחת, שתיים מכל רגל. הנף את הברך החופשית גבוה למעלה.",
                targetJumps = 4,
                trainingMode = TrainingMode.DUNK_FREE,
            ),
            restStep("d3_rest_3", 45, "מעבר להחזקת גידים (45 שנ')"),
            GuidedStep(
                id = "d3_iso_calf",
                stage = WorkoutStage.PLYO_MAIN,
                title = "החזקת תאומים על מדרגה",
                technicalGoal = "החזקה איזומטרית על כריות כף הרגל לחיזוק קפיציות אכילס",
                prescription = "35 שניות החזקה",
                sensorCheck = "שריון גיד אכילס",
                ttsCue = "סיום: שלושים וחמש שניות החזקת תאומים איזומטרית גבוהה על קצה מדרגה.",
                durationSeconds = 35,
            ),
            summaryStep,
        ),
    )

    val guidedPlyoSession = ScienceProgram(
        id = ID_GUIDED_PLYO,
        dayBadge = "4 שלבים",
        title = "אימון ניתור מודרך",
        subtitle = "חימום • טכניקה • 3×4 שיא • סיכום",
        scienceBasis = "פרוטוקול קפיצות שיא עם מנוחת 75 שנ׳ להתאוששות CNS",
        durationMin = 15,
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
