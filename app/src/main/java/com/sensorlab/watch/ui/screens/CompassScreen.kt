package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.rememberSensorFeed
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.MiniStat
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatRow
import com.sensorlab.watch.ui.components.UnavailableCard
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabRed
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CompassScreen() {
    // Prefer the fused rotation vector; fall back to accel + magnetometer.
    val rvFeed = rememberSensorFeed(
        Sensor.TYPE_ROTATION_VECTOR,
        SensorManager.SENSOR_DELAY_UI,
        bufferCapacity = 2,
        chartSampleLimit = 2,
    )
    val magFeed = if (rvFeed == null) {
        rememberSensorFeed(
            Sensor.TYPE_MAGNETIC_FIELD,
            SensorManager.SENSOR_DELAY_UI,
            bufferCapacity = 2,
            chartSampleLimit = 2,
        )
    } else null
    val accFeed = if (rvFeed == null) {
        rememberSensorFeed(
            Sensor.TYPE_ACCELEROMETER,
            SensorManager.SENSOR_DELAY_UI,
            bufferCapacity = 2,
            chartSampleLimit = 2,
        )
    } else null

    val rvState = rvFeed?.state?.collectAsStateWithLifecycle()?.value
    val magState = magFeed?.state?.collectAsStateWithLifecycle()?.value
    val accState = accFeed?.state?.collectAsStateWithLifecycle()?.value

    val r = FloatArray(9)
    val orientation = FloatArray(3)
    var heading: Float? = null
    var pitch: Float? = null
    var roll: Float? = null
    var accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE

    if (rvState != null) {
        accuracy = rvState.accuracy
        rvState.values?.let { v ->
            SensorManager.getRotationMatrixFromVector(r, v)
            SensorManager.getOrientation(r, orientation)
            heading = normalizeDeg(Math.toDegrees(orientation[0].toDouble()).toFloat())
            pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        }
    } else if (magState?.values != null && accState?.values != null) {
        accuracy = magState.accuracy
        if (SensorManager.getRotationMatrix(r, null, accState.values, magState.values)) {
            SensorManager.getOrientation(r, orientation)
            heading = normalizeDeg(Math.toDegrees(orientation[0].toDouble()).toFloat())
            pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
        }
    }

    LabScreen(title = "Compass") {
        if (rvFeed == null && (magFeed == null || accFeed == null)) {
            item {
                UnavailableCard(
                    "No orientation sensors",
                    "A compass needs a rotation vector, or both an accelerometer and a magnetometer. This watch does not expose a complete sensor pair.",
                )
            }
        } else {
            item {
                Box(modifier = Modifier.size(190.dp), contentAlignment = Alignment.Center) {
                    CompassDial(headingDeg = heading ?: 0f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = heading?.let { "%.0f°".format(it) } ?: "--",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        Text(
                            text = heading?.let { cardinal(it) } ?: "waiting…",
                            fontSize = 15.sp,
                            color = LabBlue,
                        )
                    }
                }
            }
            item {
                StatRow {
                    MiniStat("Pitch", pitch?.let { "%.0f°".format(it) } ?: "--")
                    MiniStat("Roll", roll?.let { "%.0f°".format(it) } ?: "--")
                }
            }
            item { SectionLabel("Calibration") }
            item {
                val (label, color) = when (accuracy) {
                    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High accuracy" to LabGreen
                    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium accuracy" to LabOrange
                    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low — wave wrist in a figure-8" to LabRed
                    else -> "Unreliable — calibrate with figure-8" to LabRed
                }
                Text(text = label, color = color, fontSize = 14.sp)
            }
            item {
                Text(
                    text = "Point the watch's 12 o'clock at the target. Heading is relative to magnetic north.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}

private fun normalizeDeg(deg: Float): Float = ((deg % 360f) + 360f) % 360f

private fun cardinal(deg: Float): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    return dirs[((deg + 22.5f) / 45f).toInt() % 8]
}

@Composable
private fun CompassDial(headingDeg: Float) {
    val letterPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        letterPaint.textSize = 15.dp.toPx()
        val c = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f - 6.dp.toPx()

        drawCircle(color = Color(0xFF1B1D22), radius = radius, center = c)
        drawCircle(
            color = Color(0xFF2A2E37), radius = radius, center = c,
            style = Stroke(width = 2.dp.toPx()),
        )

        rotate(degrees = -headingDeg, pivot = c) {
            for (deg in 0 until 360 step 15) {
                val major = deg % 90 == 0
                val len = if (major) 12.dp.toPx() else 6.dp.toPx()
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val outerR = radius - 4.dp.toPx()
                val outer = Offset(
                    c.x + outerR * cos(rad).toFloat(),
                    c.y + outerR * sin(rad).toFloat(),
                )
                val inner = Offset(
                    c.x + (outerR - len) * cos(rad).toFloat(),
                    c.y + (outerR - len) * sin(rad).toFloat(),
                )
                drawLine(
                    color = if (deg == 0) LabRed else Color(0xFF6A7080),
                    start = inner, end = outer,
                    strokeWidth = if (major) 2.5.dp.toPx() else 1.5.dp.toPx(),
                )
            }
            val letterR = radius - 26.dp.toPx()
            listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (letter, deg) ->
                val rad = Math.toRadians(deg.toDouble() - 90.0)
                val x = c.x + letterR * cos(rad).toFloat()
                val y = c.y + letterR * sin(rad).toFloat() + 5.dp.toPx()
                letterPaint.color =
                    if (letter == "N") android.graphics.Color.parseColor("#FF5C6C")
                    else android.graphics.Color.WHITE
                drawContext.canvas.nativeCanvas.drawText(letter, x, y, letterPaint)
            }
        }

        // Fixed pointer at 12 o'clock.
        val p = Path().apply {
            moveTo(c.x, c.y - radius + 2.dp.toPx())
            lineTo(c.x - 6.dp.toPx(), c.y - radius + 14.dp.toPx())
            lineTo(c.x + 6.dp.toPx(), c.y - radius + 14.dp.toPx())
            close()
        }
        drawPath(p, LabBlue)
    }
}
