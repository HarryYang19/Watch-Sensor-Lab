package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.sensorlab.watch.ui.components.ValueCard
import com.sensorlab.watch.ui.components.Waveform
import com.sensorlab.watch.ui.theme.LabGreen
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim

@Composable
fun TempScreen() {
    // Generic Android ambient temperature, when a watch exposes it through
    // SensorManager. Galaxy Watch5-series skin/contact temperature is provided
    // separately through Samsung Health Sensor SDK, whose licensed AAR is not
    // bundled in this generic Wear OS build.
    val tempFeed = rememberSensorFeed(Sensor.TYPE_AMBIENT_TEMPERATURE)
    // Wear state: 1 = on wrist, 0 = off wrist.
    val offBodyFeed = rememberSensorFeed(
        Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT,
        bufferCapacity = 2,
        chartSampleLimit = 2,
    )

    val tempState = tempFeed?.state?.collectAsStateWithLifecycle()?.value
    val offBodyState = offBodyFeed?.state?.collectAsStateWithLifecycle()?.value

    val celsius = tempState?.values?.getOrNull(0)
    val onWrist = offBodyState?.values?.getOrNull(0)?.let { it >= 0.5f }

    LabScreen(title = "Temperature") {
        if (tempFeed != null) {
            item {
                val title = when (onWrist) {
                    true -> "Ambient reading · worn"
                    false -> "Ambient reading · off wrist"
                    null -> "Ambient temperature"
                }
                ValueCard(
                    value = celsius?.let { "%.2f".format(it) } ?: "--",
                    unit = "°C",
                    label = title,
                    accent = LabOrange,
                )
            }
            item {
                StatRow {
                    MiniStat(
                        "Fahrenheit",
                        celsius?.let { "%.1f °F".format(it * 9f / 5f + 32f) } ?: "--",
                    )
                    MiniStat(
                        "Wear state",
                        when (onWrist) {
                            true -> "On wrist"
                            false -> "Off wrist"
                            null -> "Unknown"
                        },
                        accent = if (onWrist == true) LabGreen else OnSurfaceDim,
                    )
                }
            }
            item { SectionLabel("Temperature waveform") }
            item {
                Waveform(samples = tempState?.samples ?: emptyList(), color = LabOrange, minSpan = 0.6f)
            }
            item {
                Text(
                    text = "This is the standard ambient-temperature channel. Galaxy Watch5 and later can expose wrist skin / contacted-object temperature through Samsung Health Sensor SDK, not SensorManager; that licensed SDK is not bundled in this build. It is not core body temperature, and object readings require contact with the watch sensor.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        } else {
            item {
                UnavailableCard(
                    "No standard ambient sensor",
                    "This build reads standard Android ambient temperature only. Galaxy Watch5+ skin and contacted-object temperature is available through Samsung Health Sensor SDK, but its separately licensed AAR is not bundled here.",
                )
            }
            if (offBodyFeed != null) {
                item { SectionLabel("Wear state (off-body sensor)") }
                item {
                    ValueCard(
                        value = when (onWrist) {
                            true -> "ON"
                            false -> "OFF"
                            null -> "--"
                        },
                        unit = "wrist",
                        label = "Low-latency off-body detection",
                        accent = LabTeal,
                    )
                }
            }
            item {
                Text(
                    text = "For Samsung skin/contact temperature, the official Health Sensor SDK and an updated Health Sensor Service are required. Sensor Inventory lists only sensors exposed through Android SensorManager.",
                    fontSize = 14.sp,
                    color = OnSurfaceDim,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
        }
    }
}
