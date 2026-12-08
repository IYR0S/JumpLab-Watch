package com.jumplab.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jumplab.dsp.TipCategory
import com.jumplab.ui.theme.JumpLabPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact 60fps Jetpack Compose biomechanical stick-figure animation illustrating jump technique
 * in the Espresso-on-Cream palette (zero image assets, lightweight for Wear OS 5).
 */
@Composable
fun JumpTechniqueAnimation(
    category: TipCategory,
    modifier: Modifier = Modifier,
    height: Dp = 54.dp,
) {
    val transition = rememberInfiniteTransition(label = "jump_anim_${category.name}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(JumpLabPalette.PureBlack)
            .border(1.dp, JumpLabPalette.OutlineVariant, RoundedCornerShape(14.dp)),
    ) {
        when (category) {
            TipCategory.MOMENTUM -> drawMomentumPenultimate(phase)
            TipCategory.ARM_SWING -> drawArmSwingWhip(phase)
            TipCategory.TAKEOFF -> drawTripleExtension(phase)
            TipCategory.LANDING -> drawSoftLanding(phase)
            TipCategory.RECOVERY -> drawNeuralRecharge(phase)
        }
    }
}

private fun DrawScope.drawGroundLine(y: Float) {
    drawLine(
        color = JumpLabPalette.OutlineVariant,
        start = Offset(size.width * 0.08f, y),
        end = Offset(size.width * 0.92f, y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

/**
 * Animated stick figure helper:
 * @param hip center of hips
 * @param torsoLeanRad forward lean angle (radians, positive leans right)
 * @param armAngleRad angle from straight-down (negative = back, positive = forward/up)
 * @param kneeBend 0f = straight legs, 1f = deep quarter/half squat
 * @param strideSplit 0f = feet together, 1f = wide penultimate stride
 */
private fun DrawScope.drawAthlete(
    hip: Offset,
    scale: Float,
    torsoLeanRad: Float,
    armAngleRad: Float,
    kneeBend: Float,
    strideSplit: Float = 0f,
    highlightArms: Boolean = false,
    highlightLegs: Boolean = false,
) {
    val stroke = 2.6.dp.toPx()
    val bodyColor = JumpLabPalette.CrispWhite
    val armColor = if (highlightArms) JumpLabPalette.PrCyan else bodyColor
    val legColor = if (highlightLegs) JumpLabPalette.CourtOrange else bodyColor

    val torsoLen = 15f * scale
    val headR = 3.8f * scale
    val shoulder = Offset(
        hip.x + sin(torsoLeanRad) * torsoLen,
        hip.y - cos(torsoLeanRad) * torsoLen,
    )
    val headCenter = Offset(
        shoulder.x + sin(torsoLeanRad) * (headR + 2f * scale),
        shoulder.y - cos(torsoLeanRad) * (headR + 2f * scale),
    )

    // Head & Torso
    drawCircle(color = bodyColor, radius = headR, center = headCenter)
    drawLine(color = bodyColor, start = hip, end = shoulder, strokeWidth = stroke, cap = StrokeCap.Round)

    // Arms (swinging around shoulder)
    val armLen = 13.5f * scale
    val hand = Offset(
        shoulder.x + sin(armAngleRad) * armLen,
        shoulder.y + cos(armAngleRad) * armLen,
    )
    drawLine(color = armColor, start = shoulder, end = hand, strokeWidth = stroke, cap = StrokeCap.Round)

    // Legs (thigh + shin with knee bend & optional penultimate stride)
    val legLen = 16f * scale
    val kneeForward = 7.5f * scale * kneeBend
    val drop = legLen * (1f - 0.30f * kneeBend)

    val frontFoot = Offset(hip.x + 8f * scale * strideSplit, hip.y + drop)
    val frontKnee = Offset((hip.x + frontFoot.x) / 2f + kneeForward, hip.y + drop * 0.48f)
    drawLine(color = legColor, start = hip, end = frontKnee, strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color = legColor, start = frontKnee, end = frontFoot, strokeWidth = stroke, cap = StrokeCap.Round)

    if (strideSplit > 0.05f) {
        val backFoot = Offset(hip.x - 10f * scale * strideSplit, hip.y + drop)
        val backKnee = Offset((hip.x + backFoot.x) / 2f + 3f * scale, hip.y + drop * 0.52f)
        drawLine(color = legColor.copy(alpha = 0.7f), start = hip, end = backKnee, strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(color = legColor.copy(alpha = 0.7f), start = backKnee, end = backFoot, strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawMomentumPenultimate(phase: Float) {
    val groundY = size.height * 0.84f
    val scale = size.height / 56f
    drawGroundLine(groundY)

    // Phase 0..0.45: long low penultimate stride moving right; 0.45..0.60: block plant; 0.60..1.0: vertical launch
    val x: Float
    val lift: Float
    val bend: Float
    val stride: Float
    val armAng: Float
    val lean: Float

    when {
        phase < 0.45f -> {
            val u = phase / 0.45f
            x = size.width * (0.22f + 0.38f * u)
            lift = 0f
            bend = 0.35f + 0.45f * u
            stride = 0.9f
            armAng = -0.8f * u
            lean = 0.25f
        }
        phase < 0.60f -> {
            val u = (phase - 0.45f) / 0.15f
            x = size.width * 0.60f
            lift = 0f
            bend = 0.80f * (1f - 0.5f * u)
            stride = 0.9f * (1f - u)
            armAng = -0.8f + 3.2f * u
            lean = 0.25f * (1f - u)
        }
        else -> {
            val u = (phase - 0.60f) / 0.40f
            x = size.width * (0.60f + 0.10f * u)
            lift = sin(u * PI).toFloat() * 17f * scale
            bend = 0.1f
            stride = 0.1f
            armAng = 2.7f
            lean = 0.05f
        }
    }

    val hipY = groundY - 16f * scale * (1f - 0.30f * bend) - lift
    drawAthlete(
        hip = Offset(x, hipY),
        scale = scale,
        torsoLeanRad = lean,
        armAngleRad = armAng,
        kneeBend = bend,
        strideSplit = stride,
        highlightLegs = true,
    )

    // Forward-to-upward momentum arrow
    val arrowY = groundY - 6f * scale
    drawLine(
        color = JumpLabPalette.PrCyan,
        start = Offset(size.width * 0.16f, arrowY),
        end = Offset(size.width * 0.54f, arrowY),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
    )
    drawLine(
        color = JumpLabPalette.PrCyan,
        start = Offset(size.width * 0.60f, arrowY),
        end = Offset(size.width * 0.60f, size.height * 0.16f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawArmSwingWhip(phase: Float) {
    val groundY = size.height * 0.85f
    val scale = size.height / 56f
    val cx = size.width * 0.50f
    drawGroundLine(groundY)

    // 0..0.35: pull arms back -45° + dip; 0.35..0.55: whip arms overhead; 0.55..1.0: airborne reach
    val bend: Float
    val armAng: Float
    val lift: Float
    when {
        phase < 0.35f -> {
            val u = phase / 0.35f
            bend = 0.85f * u
            armAng = -0.95f * u
            lift = 0f
        }
        phase < 0.55f -> {
            val u = (phase - 0.35f) / 0.20f
            bend = 0.85f * (1f - u)
            armAng = -0.95f + 3.85f * u
            lift = 6f * scale * u
        }
        else -> {
            val u = (phase - 0.55f) / 0.45f
            bend = 0.05f
            armAng = 2.9f
            lift = (6f + sin(u * PI).toFloat() * 12f) * scale
        }
    }

    // Motion arc showing arm whip trajectory
    drawArc(
        color = JumpLabPalette.PrCyan.copy(alpha = 0.45f),
        startAngle = 35f,
        sweepAngle = -140f,
        useCenter = false,
        topLeft = Offset(cx - 16f * scale, groundY - 42f * scale),
        size = Size(32f * scale, 32f * scale),
        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
    )

    val hipY = groundY - 16f * scale * (1f - 0.30f * bend) - lift
    drawAthlete(
        hip = Offset(cx, hipY),
        scale = scale,
        torsoLeanRad = 0.28f * bend,
        armAngleRad = armAng,
        kneeBend = bend,
        highlightArms = true,
    )
}

private fun DrawScope.drawTripleExtension(phase: Float) {
    val groundY = size.height * 0.85f
    val scale = size.height / 56f
    val cx = size.width * 0.50f
    drawGroundLine(groundY)

    // Rapid SSC dip (no pause!) -> explosive vertical extension
    val bend: Float
    val lift: Float
    when {
        phase < 0.28f -> {
            val u = phase / 0.28f
            bend = 0.90f * u
            lift = 0f
        }
        phase < 0.44f -> {
            val u = (phase - 0.28f) / 0.16f
            bend = 0.90f * (1f - u)
            lift = 0f
        }
        else -> {
            val u = (phase - 0.44f) / 0.56f
            bend = 0f
            lift = sin(u * PI).toFloat() * 19f * scale
        }
    }

    // Upward spring vector behind athlete
    drawLine(
        color = JumpLabPalette.ZoneGreen,
        start = Offset(cx - 20f * scale, groundY - 4f * scale),
        end = Offset(cx - 20f * scale, groundY - (14f + lift) * scale),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round,
    )

    val hipY = groundY - 16f * scale * (1f - 0.30f * bend) - lift
    drawAthlete(
        hip = Offset(cx, hipY),
        scale = scale,
        torsoLeanRad = 0.22f * bend,
        armAngleRad = if (lift > 1f) 2.75f else -0.4f * bend,
        kneeBend = bend,
        highlightLegs = true,
    )
}

private fun DrawScope.drawSoftLanding(phase: Float) {
    val groundY = size.height * 0.85f
    val scale = size.height / 56f
    val cx = size.width * 0.50f
    drawGroundLine(groundY)

    // 0..0.40: descending from air; 0.40..0.75: soft knee/hip absorption; 0.75..1.0: recover
    val lift: Float
    val bend: Float
    var ripple = 0f
    when {
        phase < 0.40f -> {
            val u = phase / 0.40f
            lift = (1f - u * u) * 16f * scale
            bend = 0.08f
        }
        phase < 0.75f -> {
            val u = (phase - 0.40f) / 0.35f
            lift = 0f
            bend = 0.08f + 0.85f * sin(u * PI * 0.5).toFloat()
            ripple = u
        }
        else -> {
            val u = (phase - 0.75f) / 0.25f
            lift = 0f
            bend = 0.93f * (1f - u)
        }
    }

    if (ripple > 0f) {
        drawOval(
            color = JumpLabPalette.ZoneGreen.copy(alpha = (1f - ripple) * 0.75f),
            topLeft = Offset(cx - (10f + 16f * ripple) * scale, groundY - 3f * scale),
            size = Size((20f + 32f * ripple) * scale, 6f * scale),
            style = Stroke(width = 2.dp.toPx()),
        )
    }

    val hipY = groundY - 16f * scale * (1f - 0.30f * bend) - lift
    drawAthlete(
        hip = Offset(cx, hipY),
        scale = scale,
        torsoLeanRad = 0.30f * bend,
        armAngleRad = 0.55f * bend,
        kneeBend = bend,
        highlightLegs = true,
    )
}

private fun DrawScope.drawNeuralRecharge(phase: Float) {
    val cx = size.width * 0.50f
    val cy = size.height * 0.50f
    val r = size.minDimension * 0.33f
    val pulse = 0.88f + 0.12f * sin(phase * 2.0 * PI).toFloat()

    drawCircle(
        color = JumpLabPalette.SurfaceElevated,
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = 4.dp.toPx()),
    )
    drawArc(
        color = JumpLabPalette.ZoneGreen,
        startAngle = -90f,
        sweepAngle = 360f * phase,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
    )
    drawCircle(
        color = JumpLabPalette.CourtOrange.copy(alpha = 0.28f),
        radius = r * 0.58f * pulse,
        center = Offset(cx, cy),
    )
}
