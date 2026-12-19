package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.rememberSensorFeed
import com.sensorlab.watch.data.sensorManager
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.MiniStat
import com.sensorlab.watch.ui.components.MultiWaveform
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatRow
import com.sensorlab.watch.ui.components.UnavailableCard
import com.sensorlab.watch.ui.components.Waveform
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim

/**
 * Generic live view for ANY sensor type — this is the extension point for
 * other watch models: whatever hardware they expose can be inspected here
 * without writing a dedicated screen.
 */
@Composable
fun SensorDetailScreen(sensorType: Int, sensorId: Int? = null) {
    val context = LocalContext.current
    val sensor = remember(sensorType, sensorId) {
        if (sensorId == null) context.sensorManager().getDefaultSensor(sensorType)
        else context.sensorManager().getSensorList(sensorType).firstOrNull { it.id == sensorId }
    }
    val feed = rememberSensorFeed(
        type = sensorType,
        samplingPeriodUs = SensorManager.SENSOR_DELAY_NORMAL,
        sensorId = sensorId,
    )
    val state = feed?.state?.collectAsStateWithLifecycle()?.value

    LabScreen(title = sensor?.name ?: "Sensor $sensorType") {
        if (sensor == null) {
            item {
                UnavailableCard("Sensor not found", "No sensor of type $sensorType on this watch.")
            }
            return@LabScreen
        }

        item { SectionLabel("Hardware") }
        item {
            StatRow {
                MiniStat("Vendor", sensor.vendor.take(12))
                MiniStat("Type", sensor.type.toString())
                MiniStat("Power", "%.2f mA".format(sensor.power))
            }
        }
        item {
            StatRow {
                MiniStat("Resolution", "%.4g".format(sensor.resolution))
                MiniStat("Max range", "%.4g".format(sensor.maximumRange))
                MiniStat("Min delay", "${sensor.minDelay} µs")
            }
        }

        item { SectionLabel("Live values") }
        val values = state?.values
        if (values == null) {
            item {
                Text(
                    "Waiting for events… (on-change sensors only fire when their value changes)",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        } else {
            items(minOf(values.size, 8)) { i ->
                Text(
                    text = "v[$i] = %.5f".format(values[i]),
                    fontSize = 15.sp,
                    color = LabBlue,
                )
            }
        }

        item { SectionLabel("Waveform") }
        val samples = state?.samples ?: emptyList()
        val channels = values?.size ?: 1
        if (channels >= 2) {
            item {
                MultiWaveform(
                    samples = samples,
                    channels = minOf(channels, 3),
                    colors = listOf(LabBlue, LabTeal, LabOrange),
                )
            }
            item {
                Text(
                    "First ${minOf(channels, 3)} channels",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                )
            }
        } else {
            item { Waveform(samples = samples, color = LabBlue) }
        }

        item {
            Text(
                text = "Events: ${state?.eventCount ?: 0} · accuracy ${state?.accuracy ?: -1}",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}
