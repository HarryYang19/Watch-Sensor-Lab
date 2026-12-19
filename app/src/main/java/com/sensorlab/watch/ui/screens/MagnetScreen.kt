package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.rememberSensorFeed
import com.sensorlab.watch.ui.components.ActionChip
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.MiniStat
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatRow
import com.sensorlab.watch.ui.components.UnavailableCard
import com.sensorlab.watch.ui.components.ValueCard
import com.sensorlab.watch.ui.components.Waveform
import com.sensorlab.watch.ui.components.MultiWaveform
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabRed
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import com.sensorlab.watch.util.hapticTick
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
fun MagnetScreen() {
    val context = LocalContext.current
    val feed = rememberSensorFeed(
        Sensor.TYPE_MAGNETIC_FIELD,
        SensorManager.SENSOR_DELAY_GAME,
        bufferCapacity = 240,
        chartSampleLimit = 144,
    )

    if (feed == null) {
        LabScreen(title = "Magnetic Field") {
            item {
                UnavailableCard(
                    "Magnetometer not exposed",
                    "This watch model does not make its geomagnetic sensor available to apps.",
                )
            }
        }
        return
    }

    val state by feed.state.collectAsStateWithLifecycle()
    val v = state.values
    val magnitude = v?.let { sqrt(it[0] * it[0] + it[1] * it[1] + it[2] * it[2]) }

    // ---- Metal finder mode -------------------------------------------------
    var finderOn by remember { mutableStateOf(false) }
    var baseline by remember { mutableFloatStateOf(0f) }
    var lastBuzz by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val deviation = if (finderOn && magnitude != null && baseline != 0f) abs(magnitude - baseline) else null

    LaunchedEffect(finderOn) {
        if (!finderOn) return@LaunchedEffect
        baseline = 0f
        feed.state.collect { s ->
            val vals = s.values ?: return@collect
            val mag = sqrt(vals[0] * vals[0] + vals[1] * vals[1] + vals[2] * vals[2])
            if (baseline == 0f) baseline = mag
            val dev = abs(mag - baseline)
            val now = android.os.SystemClock.elapsedRealtime()
            if (dev > 12f && now - lastBuzz > 350L) {
                lastBuzz = now
                // Stronger field anomaly -> longer buzz.
                context.hapticTick((dev.coerceAtMost(80f) / 2f).toLong().coerceAtLeast(20L))
            }
        }
    }

    LabScreen(title = "Magnetic Field") {
        item {
            ValueCard(
                value = magnitude?.let { "%.1f".format(it) } ?: "--",
                unit = "µT",
                label = "Total field strength",
            )
        }
        item {
            StatRow {
                MiniStat("X", v?.let { "%.1f".format(it[0]) } ?: "--", accent = LabBlue)
                MiniStat("Y", v?.let { "%.1f".format(it[1]) } ?: "--", accent = LabTeal)
                MiniStat("Z", v?.let { "%.1f".format(it[2]) } ?: "--", accent = LabOrange)
            }
        }
        item { SectionLabel("Waveform · X / Y / Z") }
        item {
            MultiWaveform(
                samples = state.samples,
                channels = 3,
                colors = listOf(LabBlue, LabTeal, LabOrange),
            )
        }
        item { SectionLabel("Magnitude") }
        item {
            // Derived magnitude series.
            val magSamples = remember(state.samples) {
                state.samples.map { s ->
                    com.sensorlab.watch.data.Sample(
                        s.t,
                        floatArrayOf(sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1] + s.v[2] * s.v[2])),
                    )
                }
            }
            Waveform(samples = magSamples, color = LabBlue, minSpan = 4f)
        }
        item { SectionLabel("Metal Finder") }
        item {
            ActionChip(
                label = if (finderOn) "Stop metal finder" else "Start metal finder",
                primary = !finderOn,
                onClick = {
                    finderOn = !finderOn
                    baseline = 0f
                },
            )
        }
        if (finderOn) {
            item {
                val dev = deviation
                val (label, color) = when {
                    dev == null -> "Sensing…" to OnSurfaceDim
                    dev < 6f -> "Background field — nothing nearby" to LabGreen
                    dev < 12f -> "Slight anomaly — keep scanning" to LabOrange
                    else -> "Metal / magnet detected!" to LabRed
                }
                ValueCard(
                    value = dev?.let { "%.1f".format(it) } ?: "--",
                    unit = "µT",
                    label = label,
                    accent = color,
                )
            }
            item {
                Text(
                    text = "Baseline captured at start. Slowly sweep the watch over the surface; the watch vibrates when the field deviates. Ferrous metal and magnets disturb the local field.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
        item {
            Text(
                text = "Earth's field is typically 25–65 µT. Accuracy: ${accuracyName(state.accuracy)}",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}

private fun accuracyName(accuracy: Int): String = when (accuracy) {
    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "high"
    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "medium"
    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "low"
    else -> "unreliable"
}
