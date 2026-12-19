package com.sensorlab.watch.ui.screens

import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.sensorlab.watch.ui.components.rememberPermissionGranted
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabRed
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import kotlinx.coroutines.delay

@Composable
fun HeartScreen() {
    val (granted, request) = rememberPermissionGranted(Manifest.permission.BODY_SENSORS)
    val feed = rememberSensorFeed(Sensor.TYPE_HEART_RATE, enabled = granted)
    val state = feed?.state?.collectAsStateWithLifecycle()?.value

    val bpm = state?.values?.getOrNull(0)?.takeIf { it > 0f }
    val reliable = state != null && state.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
    val averageBpm = remember(state?.samples) {
        state?.samples
            ?.takeLast(30)
            ?.mapNotNull { sample -> sample.v.getOrNull(0)?.takeIf { it > 0f && it.isFinite() } }
            ?.takeIf { it.isNotEmpty() }
            ?.average()
    }

    // If the sensor registered but never delivers data, surface an honest hint.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(feed, granted, state?.registered) {
        waited = false
        if (granted && feed != null && state?.registered == true) {
            delay(10_000L)
            waited = true
        }
    }

    LabScreen(title = "Heart Rate") {
        if (!granted) {
            item {
                UnavailableCard(
                    "Permission needed",
                    "Live heart rate requires the Body Sensors permission.",
                )
            }
            item { ActionChip("Allow body sensors", primary = true, onClick = request) }
        } else if (feed == null) {
            item {
                UnavailableCard(
                    "Heart-rate sensor not exposed",
                    "This watch does not expose a heart-rate sensor through the public Android API.",
                )
            }
        } else {
            item {
                val (zone, color) = when {
                    bpm == null -> "Waiting for reading…" to OnSurfaceDim
                    bpm < 60f -> "Resting range" to LabTeal
                    bpm < 100f -> "Light activity" to LabGreen
                    bpm < 140f -> "Moderate activity" to LabOrange
                    else -> "Vigorous activity" to LabRed
                }
                ValueCard(
                    value = bpm?.let { "%.0f".format(it) } ?: "--",
                    unit = "bpm",
                    label = zone,
                    accent = color,
                )
            }
            item {
                StatRow {
                    MiniStat(
                        "Signal",
                        if (reliable) "Reliable" else "Adjust fit",
                        accent = if (reliable) LabGreen else LabOrange,
                    )
                    MiniStat(
                        "Window avg",
                        averageBpm?.let { "%.0f".format(it) } ?: "--",
                    )
                }
            }
            item { SectionLabel("BPM waveform") }
            item {
                Waveform(
                    samples = state?.samples ?: emptyList(),
                    color = LabRed,
                    minSpan = 12f,
                    heightDp = 100,
                )
            }
            if (state?.timestampNs == 0L && waited) {
                item {
                    UnavailableCard(
                        "No readings yet",
                        "The sensor is registered but silent. On Galaxy watches Samsung may reserve continuous heart-rate streaming for system apps. Wear the watch snugly, one finger above the wrist bone, and keep this screen open.",
                    )
                }
            }
            item {
                Text(
                    text = "Zones are indicative, not medical guidance. Keep the watch snug for a stable optical signal.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
        }
    }
}
