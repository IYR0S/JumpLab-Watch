package com.jumplab.dsp

/** Categories of jump biomechanics & technique coaching (Hebrew labels). */
enum class TipCategory(val label: String) {
    MOMENTUM("תנופה"),
    ARM_SWING("הנפת ידיים"),
    TAKEOFF("המראה"),
    LANDING("נחיתה"),
    RECOVERY("התאוששות"),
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
 * immediate, data-driven technique cues in Hebrew, and provides a curated offline library of
 * vertical-jump mechanics tips (penultimate step momentum, arm-swing drive, triple extension,
 * asphalt landing absorption).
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
                shortCue = "עומס גבוה • נוח",
                title = "אזור עומס אדום",
                detail = "עומס הגידים באספלט גבוה. נוח 2-3 דקות או עבור לתרגילי רגליים קלים.",
                isWarning = true,
            )
        }

        // 2. Stiff / high-impact asphalt landing
        if (jump.peakLandingG >= 6.5f) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "רכך נחיתה",
                title = "בלום את הזעזוע",
                detail = "נחיתה חזקה (${"%.1f".format(jump.peakLandingG)}G). נחת על כריות כף הרגל וכופף ברכיים ואגן.",
                isWarning = true,
            )
        }

        // 3. Session power drop (neuromuscular fatigue)
        if (jumpCount >= 3 && sessionBestCm > 0f && jump.heightCm < sessionBestCm * 0.88f) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "נוח 60-90 שנ'",
                title = "זוהתה ירידת כוח",
                detail = "הקפיצה ירדה ביותר מ-12% מהשיא. קח מנוחה של 60-90 שניות לפני הניסיון הבא.",
            )
        }

        // 4. Low concentric push-off impulse -> need faster countermovement & triple extension
        if (jump.peakTakeoffG < 1.85f) {
            return if (jump.mode == DetectionMode.FREE_APPROACH) {
                CoachingCue(
                    category = TipCategory.MOMENTUM,
                    shortCue = "צעד אחרון ארוך",
                    title = "נצל תנופת ריצה",
                    detail = "דחיפה של ${"%.1f".format(jump.peakTakeoffG)}G. הארך את הצעד הלפני-אחרון ובלום חזק לתוך הקרקע.",
                )
            } else {
                CoachingCue(
                    category = TipCategory.TAKEOFF,
                    shortCue = "פרוץ מהר יותר",
                    title = "ירידה וזינוק חדים",
                    detail = "דחיפה של ${"%.1f".format(jump.peakTakeoffG)}G. רד מהר לרבע סקוואט וזנק מיד למעלה ללא עצירה.",
                )
            }
        }

        // 5. Free-approach arm-swing momentum transfer check
        if (jump.mode == DetectionMode.FREE_APPROACH && jump.peakTakeoffG < 2.35f) {
            return CoachingCue(
                category = TipCategory.ARM_SWING,
                shortCue = "הנף ידיים חזק",
                title = "הנפת ידיים לתנופה",
                detail = "קח את שתי הידיים אחורה בצעד הלפני-אחרון והנף אותן בעוצמה למעלה בזינוק.",
            )
        }

        // 6. Low confidence often indicates mid-air leg tucking or uneven landing
        if (jump.confidenceScore < 0.65f) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "נחת זקוף",
                title = "הימנע מקיפול רגליים",
                detail = "שמור על רגליים ישרות עד רגע המגע בקרקע למדידה מדויקת ונחיתה מאוזנת.",
            )
        }

        // 7. Rising yellow-zone load reminder
        if (load.zone == LoadZone.YELLOW) {
            return CoachingCue(
                category = TipCategory.LANDING,
                shortCue = "נחיתה קפיצית",
                title = "עומס צהוב עולה",
                detail = "העומס באספלט מצטבר. התמקד בנחיתות שקטות ורכות ובאיכות קפיצה.",
            )
        }

        // 8. Strong, clean jump reinforcement
        return if (jump.mode == DetectionMode.FREE_APPROACH) {
            CoachingCue(
                category = TipCategory.MOMENTUM,
                shortCue = "תנופה מעולה!",
                title = "המרת תנופה נקייה",
                detail = "דחיפה חזקה (${"%.1f".format(jump.peakTakeoffG)}G) ונחיתה מבוקרת (${"%.1f".format(jump.peakLandingG)}G). שמור על הקצב.",
            )
        } else {
            CoachingCue(
                category = TipCategory.TAKEOFF,
                shortCue = "דחיפה נפיצה!",
                title = "פשיטה משולשת חזקה",
                detail = "זינוק נקי (${"%.1f".format(jump.peakTakeoffG)}G). המשך לדחוף חזק דרך האגן, הברכיים והקרסוליים.",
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
                shortCue = "התחל ב-CMJ",
                title = "מדוד בסיס קפיצה",
                detail = "בצע 3-5 קפיצות CMJ (ידיים על מותניים) למדידת כוח רגליים, ואז השווה לדאנק/חופשי.",
            )
        }
        if (redZoneThreshold > 0f && totalAsphaltLoad >= redZoneThreshold * 0.85f) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "הורד עומס היום",
                title = "עומס אספלט גבוה לאחרונה",
                detail = "באימון האחרון צברת ${"%.0f".format(totalAsphaltLoad)} עומס. חמם היטב תאומים וברכיים והגבל קפיצות שיא.",
                isWarning = true,
            )
        }
        if (bestJumpCm > 0f && avgJumpCm < bestJumpCm * 0.86f && jumpCount >= 4) {
            return CoachingCue(
                category = TipCategory.RECOVERY,
                shortCue = "מנוחה ארוכה יותר",
                title = "פער בין ממוצע לשיא",
                detail = "הממוצע (${"%.1f".format(avgJumpCm)} ס\"מ) נמוך מהשיא (${"%.1f".format(bestJumpCm)}). נוח 60-90 שנ' בין קפיצות.",
            )
        }
        return CoachingCue(
            category = TipCategory.ARM_SWING,
            shortCue = "חבר תנופה",
            title = "תוספת של 5-10 ס\"מ",
            detail = "שלב צעד לפני-אחרון ארוך ונמוך עם הנפת ידיים מהירה כדי להוסיף גובה מעל ה-CMJ שלך.",
        )
    }

    /** Curated offline technique library browseable anytime on the watch (Hebrew). */
    val techniqueLibrary: List<CoachingCue> = listOf(
        CoachingCue(
            category = TipCategory.MOMENTUM,
            shortCue = "צעד לפני-אחרון",
            title = "צעד Penultimate ארוך",
            detail = "קח צעד לפני-אחרון ארוך ונמוך כדי להוריד את האגן תוך שמירה על מהירות קדימה לתוך הבלימה.",
        ),
        CoachingCue(
            category = TipCategory.MOMENTUM,
            shortCue = "בלימה והמרה",
            title = "נעץ את רגל הבלימה",
            detail = "הנח את הרגל האחרונה מעט לפני האגן עם קרסול יציב כדי להמיר את המהירות קדימה לגובה.",
        ),
        CoachingCue(
            category = TipCategory.ARM_SWING,
            shortCue = "הנפת ידיים כפולה",
            title = "תזמון הנפת הידיים",
            detail = "משוך את הידיים אחורה בצעד הלפני-אחרון, והנף אותן בעוצמה למעלה בדיוק עם פשיטת האגן.",
        ),
        CoachingCue(
            category = TipCategory.TAKEOFF,
            shortCue = "בלי עצירה למטה",
            title = "ניצול אפקט הקפיץ",
            detail = "בקפיצת CMJ, עבור מיד מהירידה לזינוק. עצירה בתחתית מבזבזת אנרגיה אלסטית של הגידים.",
        ),
        CoachingCue(
            category = TipCategory.TAKEOFF,
            shortCue = "פשיטה משולשת",
            title = "פשיטה מלאה עד הבהונות",
            detail = "פשוט את האגן, הברכיים והקרסוליים עד קצה הבהונות לפני הניתוק מהאספלט.",
        ),
        CoachingCue(
            category = TipCategory.LANDING,
            shortCue = "נחיתה שקטה",
            title = "שמור על הברכיים באספלט",
            detail = "נחת קודם על כריות כף הרגל ושקע לאגן. נחיתה שקטה מפחיתה דרמטית את עומס הגידים.",
        ),
        CoachingCue(
            category = TipCategory.RECOVERY,
            shortCue = "איכות מעל כמות",
            title = "נוח 60-90 שנ' לקפיצת שיא",
            detail = "כוח מתפרץ מבוסס על מערכת ATP-PC. מנוחה מלאה בין חזרות בונה קפיצה גבוהה יותר.",
        ),
    )
}
