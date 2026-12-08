package com.jumplab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.jumplab.data.UserCalibrationEntity
import com.jumplab.ui.components.RotaryWatchListScaffold
import com.jumplab.ui.theme.JumpLabPalette
import java.util.Locale

@Composable
fun CalibrateScreen(
    calibration: UserCalibrationEntity,
    statusMessage: String?,
    onAdjustTargetCm: (Float) -> Unit,
    onAdjustStrictFactor: (Float) -> Unit,
    onAdjustFreeFactor: (Float) -> Unit,
    onAdjustTuckMs: (Float) -> Unit,
    onAdjustRedLoad: (Float) -> Unit,
    onExportAll: () -> Unit,
    onResetDefaults: () -> Unit,
) {
    RotaryWatchListScaffold {
        item {
            Text(
                text = "כיול והגדרות",
                color = JumpLabPalette.CourtOrange,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
            )
        }

        if (statusMessage != null) {
            item {
                Text(
                    text = statusMessage,
                    color = JumpLabPalette.ZoneGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        item {
            CalibrationStepperCard(
                label = "יעד דאנק",
                valueText = String.format(Locale.US, "%.0f ס\"מ", calibration.targetDunkJumpCm),
                onMinus = { onAdjustTargetCm(-2.0f) },
                onPlus = { onAdjustTargetCm(+2.0f) },
            )
        }

        item {
            CalibrationStepperCard(
                label = "פקטור CMJ",
                valueText = String.format(Locale.US, "%.2fx", calibration.strictCalibrationFactor),
                onMinus = { onAdjustStrictFactor(-0.01f) },
                onPlus = { onAdjustStrictFactor(+0.01f) },
            )
        }

        item {
            CalibrationStepperCard(
                label = "פקטור חופשי",
                valueText = String.format(Locale.US, "%.2fx", calibration.freeApproachCalibrationFactor),
                onMinus = { onAdjustFreeFactor(-0.01f) },
                onPlus = { onAdjustFreeFactor(+0.01f) },
            )
        }

        item {
            CalibrationStepperCard(
                label = "פיצוי כיפוף",
                valueText = String.format(Locale.US, "%.0f ms", calibration.tuckCompensationMs),
                onMinus = { onAdjustTuckMs(-5f) },
                onPlus = { onAdjustTuckMs(+5f) },
            )
        }

        item {
            CalibrationStepperCard(
                label = "סף עומס אדום",
                valueText = String.format(Locale.US, "%.0f", calibration.redZoneLoadThreshold),
                onMinus = { onAdjustRedLoad(-50f) },
                onPlus = { onAdjustRedLoad(+50f) },
            )
        }

        item {
            Chip(
                onClick = onExportAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                colors = ChipDefaults.chipColors(
                    backgroundColor = JumpLabPalette.CourtOrange,
                    contentColor = JumpLabPalette.OnAccent,
                ),
                label = {
                    Text(
                        text = "ייצא הכל CSV",
                        color = JumpLabPalette.OnAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                },
            )
        }

        item {
            Chip(
                onClick = onResetDefaults,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                colors = ChipDefaults.chipColors(
                    backgroundColor = JumpLabPalette.SurfaceElevated,
                    contentColor = JumpLabPalette.CrispWhite,
                ),
                label = {
                    Text(
                        text = "איפוס ברירת מחדל",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                },
            )
        }

        item {
            Text(
                text = "adb pull .../files/exports/",
                color = JumpLabPalette.DimGrey,
                fontSize = 9.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CalibrationStepperCard(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(JumpLabPalette.SurfaceDark)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Button(
            onClick = onMinus,
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                backgroundColor = JumpLabPalette.SurfaceElevated,
                contentColor = JumpLabPalette.CrispWhite,
            ),
        ) {
            Text(text = "−", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = JumpLabPalette.MutedSilver,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = valueText,
                style = TextStyle(
                    color = JumpLabPalette.CrispWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }

        Button(
            onClick = onPlus,
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                backgroundColor = JumpLabPalette.CourtOrange,
                contentColor = JumpLabPalette.OnAccent,
            ),
        ) {
            Text(text = "+", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}
