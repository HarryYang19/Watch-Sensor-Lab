package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabRed
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim

@Composable
fun BaroScreen() {
    // 1 Hz sampling, 30-minute ring buffer for the weather trend.
    val feed = rememberSensorFeed(
        type = Sensor.TYPE_PRESSURE,
        samplingPeriodUs = 1_000_000,
        bufferCapacity = 1800,
        minEmitIntervalMs = 1000L,
        chartSampleLimit = 144,
        maxHistoryAgeMs = 30 * 60 * 1000L,
    )

    if (feed == null) {
        LabScreen(title = "Alti-Barometer") {
            item {
                UnavailableCard(
                    "Barometer not exposed",
                    "This watch model does not make its pressure sensor available to apps.",
                )
            }
        }
        return
    }

    val state by feed.state.collectAsStateWithLifecycle()
    val pressure = state.values?.getOrNull(0)

    // Sea-level reference pressure, adjustable so altitude matches a known point.
    var seaLevel by rememberSaveable { mutableFloatStateOf(SensorManager.PRESSURE_STANDARD_ATMOSPHERE) }

    val altitude = pressure?.let { SensorManager.getAltitude(seaLevel, it) }

    // Relative altitude since the screen was opened.
    val firstPressure = state.oldestSample?.v?.getOrNull(0)
    val relAltitude = if (pressure != null && firstPressure != null) {
        SensorManager.getAltitude(seaLevel, pressure) - SensorManager.getAltitude(seaLevel, firstPressure)
    } else null

    // Pressure trend over the last ~10 minutes (recorded while screen is open).
    val now = SystemClock.elapsedRealtime()
    val windowStart = now - 10 * 60 * 1000L
    val oldSample = state.tenMinuteReferenceSample?.takeIf { it.t >= windowStart }
        ?: state.oldestSample
    val trendDelta = if (pressure != null && oldSample != null && now - oldSample.t > 60_000L) {
        val elapsedMinutes = (now - oldSample.t) / 60_000f
        (pressure - oldSample.v[0]) * (10f / elapsedMinutes)
    } else null

    LabScreen(title = "Alti-Barometer") {
        item {
            ValueCard(
                value = altitude?.let { "%.1f".format(it) } ?: "--",
                unit = "m",
                label = "Altitude (barometric)",
            )
        }
        item {
            StatRow {
                MiniStat(
                    "Pressure",
                    pressure?.let { "%.1f".format(it) } ?: "--",
                    accent = LabTeal,
                )
                MiniStat(
                    "Δ since open",
                    relAltitude?.let { "%+.1f m".format(it) } ?: "--",
                    accent = LabBlue,
                )
            }
        }
        item { SectionLabel("Pressure · 30 min window") }
        item {
            Waveform(samples = state.samples, color = LabTeal, minSpan = 0.8f, heightDp = 100)
        }
        item { SectionLabel("Weather Trend") }
        item {
            val (label, color) = when {
                trendDelta == null -> "Collecting trend… keep screen open" to OnSurfaceDim
                trendDelta <= -1.5f -> "Rapid pressure drop — weather may worsen" to LabRed
                trendDelta <= -0.5f -> "Falling pressure — conditions may worsen" to LabOrange
                trendDelta >= 1.0f -> "Rising — improving weather" to LabGreen
                else -> "Stable pressure" to LabGreen
            }
            ValueCard(
                value = trendDelta?.let { "%+.2f".format(it) } ?: "--",
                unit = "hPa",
                label = "$label · 10 min equivalent",
                accent = color,
            )
        }
        item { SectionLabel("Calibrate Sea-Level Pressure") }
        item {
            Text(
                text = "%.2f hPa".format(seaLevel),
                color = LabBlue,
                fontSize = 18.sp,
            )
        }
        item {
            StatRow {
                ActionChip("−0.5", modifier = Modifier.weight(1f), onClick = { seaLevel = (seaLevel - 0.5f).coerceIn(870f, 1085f) })
                ActionChip("+0.5", modifier = Modifier.weight(1f), onClick = { seaLevel = (seaLevel + 0.5f).coerceIn(870f, 1085f) })
            }
        }
        item {
            ActionChip(
                label = "Reset to 1013.25 hPa",
                onClick = { seaLevel = SensorManager.PRESSURE_STANDARD_ATMOSPHERE },
            )
        }
        item {
            Text(
                text = "Barometric altitude drifts with weather. Set the reference pressure from a local forecast, or match a known elevation. Trend is recorded only while this screen is open.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}
