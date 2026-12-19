package com.sensorlab.watch.ui.screens

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.Sample
import com.sensorlab.watch.data.rememberSensorFeed
import com.sensorlab.watch.ui.components.ActionChip
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.MiniStat
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatRow
import com.sensorlab.watch.ui.components.UnavailableCard
import com.sensorlab.watch.ui.components.ValueCard
import com.sensorlab.watch.ui.components.Waveform
import com.sensorlab.watch.ui.components.rememberPermissionGranted
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabPurple
import com.sensorlab.watch.ui.theme.LabRed
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.sqrt

private const val G = 9.80665f

@Composable
fun MotionScreen() {
    val accFeed = rememberSensorFeed(
        Sensor.TYPE_ACCELEROMETER,
        SensorManager.SENSOR_DELAY_GAME,
        bufferCapacity = 240,
        chartSampleLimit = 120,
    )
    val gyroFeed = rememberSensorFeed(
        Sensor.TYPE_GYROSCOPE,
        SensorManager.SENSOR_DELAY_GAME,
        bufferCapacity = 240,
        chartSampleLimit = 120,
    )
    val gravFeed = rememberSensorFeed(
        Sensor.TYPE_GRAVITY,
        bufferCapacity = 2,
        chartSampleLimit = 2,
    )

    if (accFeed == null) {
        LabScreen(title = "Motion Lab") {
            item {
                UnavailableCard(
                    "Accelerometer not exposed",
                    "This watch model does not make its accelerometer available to apps.",
                )
            }
        }
        return
    }

    val accState by accFeed.state.collectAsStateWithLifecycle()
    val gyroState = gyroFeed?.state?.collectAsStateWithLifecycle()?.value
    val gravState = gravFeed?.state?.collectAsStateWithLifecycle()?.value

    val accMag = accState.values?.let { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }
    val gForce = accMag?.let { it / G }
    val gyroMag = gyroState?.values?.let { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }

    // Tilt from the gravity vector.
    val grav = gravState?.values ?: accState.values
    val pitch = grav?.let { Math.toDegrees(atan2(it[1].toDouble(), sqrt((it[0] * it[0] + it[2] * it[2]).toDouble()))).toFloat() }
    val roll = grav?.let { Math.toDegrees(atan2(it[0].toDouble(), it[2].toDouble())).toFloat() }

    // Derived magnitude series for waveforms.
    val accGSamples = remember(accState.samples) {
        accState.samples.map { s ->
            Sample(s.t, floatArrayOf(sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2]) / G))
        }
    }
    val gyroSamples = remember(gyroState?.samples) {
        gyroState?.samples?.map { s ->
            Sample(s.t, floatArrayOf(sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2])))
        } ?: emptyList()
    }
    val gyroPeak = remember(gyroSamples) { gyroSamples.maxOfOrNull { it.v[0] } }
    // Prefer the raw-event peak collected between UI snapshots; the plotted
    // line is decimated and could otherwise miss a short acceleration spike.
    val peakG = accState.peakVectorMagnitude?.div(G)
        ?: accGSamples.maxOfOrNull { it.v[0] }

    // ---- Event detection: shakes & free fall -------------------------------
    var shakeCount by remember { mutableIntStateOf(0) }
    var freeFall by remember { mutableStateOf(false) }
    var lastShake by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        accFeed.state.collect { s ->
            val peakMagnitude = s.peakVectorMagnitude
            val minMagnitude = s.minVectorMagnitude
            val now = SystemClock.elapsedRealtime()
            if (peakMagnitude != null && peakMagnitude > 18f && now - lastShake > 600L) {
                lastShake = now
                shakeCount++
            }
            freeFall = minMagnitude != null && minMagnitude < 2.5f
        }
    }

    // ---- Steps (requires ACTIVITY_RECOGNITION) ------------------------------
    val (stepsGranted, requestSteps) = rememberPermissionGranted(Manifest.permission.ACTIVITY_RECOGNITION)
    val stepFeed = rememberSensorFeed(
        Sensor.TYPE_STEP_COUNTER,
        bufferCapacity = 2,
        chartSampleLimit = 2,
        enabled = stepsGranted,
    )
    val detFeed = rememberSensorFeed(
        Sensor.TYPE_STEP_DETECTOR,
        bufferCapacity = 2,
        chartSampleLimit = 2,
        enabled = stepsGranted,
    )
    val stepState = stepFeed?.state?.collectAsStateWithLifecycle()?.value

    var stepBaseline by remember { mutableStateOf<Float?>(null) }
    val totalSteps = stepState?.values?.getOrNull(0)
    LaunchedEffect(stepFeed, totalSteps) {
        if (stepBaseline == null && totalSteps != null) stepBaseline = totalSteps
    }
    val sessionSteps = if (totalSteps != null && stepBaseline != null) {
        (totalSteps - stepBaseline!!).toInt().coerceAtLeast(0)
    } else null

    // Cadence from step-detector events in the last 20 s.
    val stepTimes = remember { ArrayDeque<Long>() }
    var cadence by remember { mutableIntStateOf(0) }
    var lastDetEvents by remember { mutableLongStateOf(0L) }
    LaunchedEffect(detFeed, stepsGranted) {
        if (!stepsGranted) return@LaunchedEffect
        lastDetEvents = detFeed?.state?.value?.eventCount ?: 0L
        detFeed?.state?.collect { s ->
            if (s.eventCount > lastDetEvents && s.values != null) {
                val newEvents = (s.eventCount - lastDetEvents).coerceAtMost(20L).toInt()
                lastDetEvents = s.eventCount
                val now = SystemClock.elapsedRealtime()
                repeat(newEvents) { stepTimes.addLast(now) }
                while (stepTimes.isNotEmpty() && now - stepTimes.first() > 20_000L) stepTimes.removeFirst()
                cadence = stepTimes.size * 3
            }
        }
    }
    LaunchedEffect(detFeed, stepsGranted) {
        if (!stepsGranted || detFeed == null) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            val now = SystemClock.elapsedRealtime()
            while (stepTimes.isNotEmpty() && now - stepTimes.first() > 20_000L) stepTimes.removeFirst()
            cadence = stepTimes.size * 3
        }
    }

    LabScreen(title = "Motion Lab") {
        item {
            ValueCard(
                value = gForce?.let { "%.2f".format(it) } ?: "--",
                unit = "g",
                label = "Acceleration magnitude (1 g at rest)",
            )
        }
        item {
            StatRow {
                MiniStat("Peak · window", peakG?.let { "%.2f g".format(it) } ?: "--", accent = LabOrange)
                MiniStat("Pitch", pitch?.let { "%.0f°".format(it) } ?: "--", accent = LabTeal)
                MiniStat("Roll", roll?.let { "%.0f°".format(it) } ?: "--", accent = LabTeal)
            }
        }
        item { SectionLabel("Acceleration · g") }
        item { Waveform(samples = accGSamples, color = LabBlue, minSpan = 0.4f) }

        if (gyroFeed != null) {
            item { SectionLabel("Rotation rate · rad/s") }
            item {
                StatRow {
                    MiniStat(
                        "Now",
                        gyroMag?.let { "%.2f".format(it) } ?: "--",
                        accent = LabPurple,
                    )
                    MiniStat(
                        "Peak",
                        gyroPeak?.let { "%.2f".format(it) } ?: "--",
                        accent = LabPurple,
                    )
                }
            }
            item { Waveform(samples = gyroSamples, color = LabPurple, minSpan = 0.6f) }
        }

        item { SectionLabel("Events") }
        item {
            StatRow {
                MiniStat("Shakes", shakeCount.toString(), accent = LabOrange)
                MiniStat(
                    "Free fall",
                    if (freeFall) "FALLING!" else "no",
                    accent = if (freeFall) LabRed else LabGreen,
                )
            }
        }
        item {
            Text(
                text = "Shake = a brief acceleration burst above ~1.8 g. Free fall = total acceleration near 0 g. Events are detected from raw samples, while the display updates at a lower rate. This is not a drop-protection system.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }

        item { SectionLabel("Steps") }
        if (!stepsGranted) {
            item {
                ActionChip("Allow activity access", primary = true, onClick = requestSteps)
            }
            item {
                Text(
                    text = "Step counting needs the Physical Activity permission.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        } else if (stepFeed == null) {
            item {
                UnavailableCard("No step sensor", "This watch does not expose a hardware step counter.")
            }
        } else {
            item {
                StatRow {
                    MiniStat(
                        "This session",
                        sessionSteps?.toString() ?: "--",
                        accent = LabGreen,
                    )
                    MiniStat(
                        "Cadence",
                        when {
                            detFeed == null -> "n/a"
                            cadence > 0 -> "$cadence /min"
                            else -> "still"
                        },
                        accent = LabGreen,
                    )
                }
            }
            item {
                Text(
                    text = "Session steps count from when this screen opened. Cadence is measured over the last 20 s.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
    }
}
