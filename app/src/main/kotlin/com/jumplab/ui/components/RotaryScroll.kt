package com.jumplab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import com.jumplab.dsp.LoadZone
import com.jumplab.ui.theme.JumpLabPalette
import com.jumplab.ui.theme.toColor
import kotlinx.coroutines.launch

/**
 * Circular Wear OS 5 scaffold with touch-bezel / rotary input wired directly to [ScalingLazyColumn].
 */
@Composable
fun RotaryWatchListScaffold(
    listState: ScalingLazyListState = rememberScalingLazyListState(),
    showTimeText: Boolean = true,
    content: ScalingLazyListScope.() -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(JumpLabPalette.PureBlack),
        timeText = {
            if (showTimeText) {
                TimeText()
            }
        },
        positionIndicator = {
            PositionIndicator(scalingLazyListState = listState)
        },
    ) {
        ScalingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(JumpLabPalette.PureBlack)
                .onRotaryScrollEvent { event ->
                    coroutineScope.launch {
                        listState.scrollBy(event.verticalScrollPixels)
                    }
                    true
                }
                .focusRequester(focusRequester)
                .focusable(),
            content = content,
        )
    }
}

/**
 * Perimeter circular arc gauge framing the round Galaxy Watch 7 display for Asphalt Tendon Load.
 */
@Composable
fun PerimeterLoadArc(
    loadFractionOfRed: Float,
    zone: LoadZone,
    modifier: Modifier = Modifier,
) {
    val activeColor = zone.toColor()
    val clamped = loadFractionOfRed.coerceIn(0f, 1.15f) / 1.15f
    Canvas(modifier = modifier.fillMaxSize()) {
        val strokePx = 5.dp.toPx()
        val inset = strokePx / 2f + 2.dp.toPx()
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        // Bottom-left to bottom-right 220° sweep across top? Or bottom 120° arc:
        // Use a clean top-left-to-top-right 240° sweep leaving bottom clear for controls.
        val startAngle = 150f
        val maxSweep = 240f
        drawArc(
            color = JumpLabPalette.SurfaceElevated,
            startAngle = startAngle,
            sweepAngle = maxSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        if (clamped > 0.005f) {
            drawArc(
                color = activeColor,
                startAngle = startAngle,
                sweepAngle = maxSweep * clamped,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}

/**
 * Compact horizontal Asphalt Load Bar (Green / Yellow / Red) readable on Warm Cream.
 */
@Composable
fun AsphaltLoadBar(
    loadFractionOfRed: Float,
    zone: LoadZone,
    modifier: Modifier = Modifier,
) {
    val fillFraction = loadFractionOfRed.coerceIn(0f, 1f)
    val barColor = zone.toColor()
    val zoneLabel = when (zone) {
        LoadZone.GREEN -> "תקין"
        LoadZone.YELLOW -> "גבוה"
        LoadZone.RED -> "אדום"
    }
    Row(
        modifier = modifier.fillMaxWidth(0.76f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "עומס",
            color = JumpLabPalette.MutedSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(JumpLabPalette.SurfaceElevated),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fillFraction.coerceAtLeast(if (loadFractionOfRed > 0f) 0.04f else 0f))
                    .height(7.dp)
                    .background(barColor),
            )
        }
        Text(
            text = zoneLabel,
            color = barColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Live IMU sampling rate indicator dot (Green >= 95 Hz, Amber < 95 Hz, Taupe when paused).
 */
@Composable
fun LiveHzBadge(measuredHz: Float, isPaused: Boolean) {
    val dotColor: Color = when {
        isPaused -> JumpLabPalette.DimGrey
        measuredHz >= 95f -> JumpLabPalette.ZoneGreen
        measuredHz > 1f -> JumpLabPalette.ZoneYellow
        else -> JumpLabPalette.CourtOrange
    }
    val label = when {
        isPaused -> "מושהה"
        measuredHz >= 1f -> "${measuredHz.toInt()}Hz"
        else -> "סנכרון"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            color = JumpLabPalette.MutedSilver,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
