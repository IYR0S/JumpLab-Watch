package com.jumplab.dsp

import kotlin.math.max

/**
 * Basketball hoop reach milestones calculated from the athlete's barefoot height.
 *
 * Regulation FIBA / NBA hoop geometry:
 * - Net bottom (`מגע ברשת`): 262 cm (305 cm rim − 43 cm net)
 * - Backboard bottom edge (`מגע בקרש`): 290 cm
 * - Rim (`מגע בטבעת`): 305 cm
 * - Dunk clearance (`הטבעה`): 320 cm (rim + 15 cm hand/ball clearance)
 *
 * Anthropometric standing reach model:
 * `standingReachCm = heightBarefootCm * 1.30 + shoeBonusCm`
 * For 173 cm barefoot + 3 cm basketball shoes → **228 cm** standing reach:
 * - Net touch requires **34 cm** vertical
 * - Backboard touch requires **62 cm** vertical
 * - Dunk requires **92 cm** vertical
 */
data class ReachProgress(
    val heightBarefootCm: Float,
    val standingReachCm: Float,
    val maxReachCm: Float,
    val netGapCm: Float,
    val backboardGapCm: Float,
    val dunkGapCm: Float,
    val netProgress: Float,
    val backboardProgress: Float,
    val dunkProgress: Float,
) {
    val reachedNet: Boolean get() = netGapCm <= 0f
    val reachedBackboard: Boolean get() = backboardGapCm <= 0f
    val reachedDunk: Boolean get() = dunkGapCm <= 0f

    /** Concise Hebrew next-milestone status for the live jump screen. */
    fun nextMilestoneSummary(): String = when {
        !reachedNet -> "עוד %.0f ס\"מ לרשת".format(netGapCm)
        !reachedBackboard -> "עוד %.0f ס\"מ לקרש".format(backboardGapCm)
        !reachedDunk -> "עוד %.0f ס\"מ להטבעה".format(dunkGapCm)
        else -> "הגעת להטבעה!"
    }
}

object ReachMilestones {
    const val DEFAULT_HEIGHT_BAREFOOT_CM: Float = 173f
    const val DEFAULT_SHOE_BONUS_CM: Float = 0f
    // User's measured standing reach: 223 cm at 173 cm height (223 / 173 = 1.289)
    const val STANDING_REACH_RATIO: Float = 223f / 173f

    const val NET_HEIGHT_CM: Float = 262f
    const val BACKBOARD_HEIGHT_CM: Float = 290f
    const val RIM_HEIGHT_CM: Float = 305f
    const val DUNK_HEIGHT_CM: Float = 320f

    fun standingReachCm(
        heightBarefootCm: Float = DEFAULT_HEIGHT_BAREFOOT_CM,
        shoeBonusCm: Float = DEFAULT_SHOE_BONUS_CM,
    ): Float = heightBarefootCm * STANDING_REACH_RATIO + shoeBonusCm

    fun requiredVerticalForDunkCm(
        heightBarefootCm: Float = DEFAULT_HEIGHT_BAREFOOT_CM,
        shoeBonusCm: Float = DEFAULT_SHOE_BONUS_CM,
    ): Float = max(0f, DUNK_HEIGHT_CM - standingReachCm(heightBarefootCm, shoeBonusCm))

    fun evaluate(
        jumpHeightCm: Float,
        heightBarefootCm: Float = DEFAULT_HEIGHT_BAREFOOT_CM,
        shoeBonusCm: Float = DEFAULT_SHOE_BONUS_CM,
    ): ReachProgress {
        val standing = standingReachCm(heightBarefootCm, shoeBonusCm)
        val jump = max(0f, jumpHeightCm)
        val maxReach = standing + jump

        val netReq = max(1f, NET_HEIGHT_CM - standing)
        val bbReq = max(1f, BACKBOARD_HEIGHT_CM - standing)
        val dunkReq = max(1f, DUNK_HEIGHT_CM - standing)

        return ReachProgress(
            heightBarefootCm = heightBarefootCm,
            standingReachCm = standing,
            maxReachCm = maxReach,
            netGapCm = max(0f, NET_HEIGHT_CM - maxReach),
            backboardGapCm = max(0f, BACKBOARD_HEIGHT_CM - maxReach),
            dunkGapCm = max(0f, DUNK_HEIGHT_CM - maxReach),
            netProgress = (jump / netReq).coerceIn(0f, 1f),
            backboardProgress = (jump / bbReq).coerceIn(0f, 1f),
            dunkProgress = (jump / dunkReq).coerceIn(0f, 1f),
        )
    }
}
