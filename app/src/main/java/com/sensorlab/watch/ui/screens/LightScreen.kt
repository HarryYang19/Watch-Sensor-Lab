package com.sensorlab.watch.ui.screens

import android.hardware.Sensor
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.Sample
import com.sensorlab.watch.data.rememberSensorFeed
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.MiniStat
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatRow
import com.sensorlab.watch.ui.components.UnavailableCard
import com.sensorlab.watch.ui.components.ValueCard
import com.sensorlab.watch.ui.components.Waveform
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.LabOrange
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun LightScreen() {
    val feed = rememberSensorFeed(Sensor.TYPE_LIGHT)

    if (feed == null) {
        LabScreen(title = "Light Meter") {
            item {
                UnavailableCard(
                    "Light sensor not exposed",
                    "This watch model does not make its ambient light sensor available to apps.",
                )
            }
        }
        return
    }

    val state by feed.state.collectAsStateWithLifecycle()
    val lux = state.values?.getOrNull(0)

    val scene = when {
        lux == null -> "Waiting…"
        lux < 5f -> "Night / very dark"
        lux < 50f -> "Dim indoor"
        lux < 300f -> "Indoor lighting"
        lux < 1000f -> "Bright indoor / overcast"
        lux < 10000f -> "Overcast daylight"
        lux < 40000f -> "Daylight, shade"
        else -> "Direct sunlight"
    }

    // Photography helper: incident-light EV at ISO 100 (approximation).
    // EV100 = log2(lux / 2.5); shutter t = N^2 / 2^EV at ISO 100.
    val ev100 = lux?.takeIf { it > 0.05f }?.let { log2(it / 2.5f) }
    fun shutterFor(n: Float): String? {
        val ev = ev100 ?: return null
        val t = (n * n) / 2f.pow(ev)
        return formatShutter(t)
    }

    val logSamples = remember(state.samples) {
        state.samples.map { s -> Sample(s.t, floatArrayOf(log10(max(s.v[0], 0.1f)))) }
    }

    LabScreen(title = "Light Meter") {
        item {
            ValueCard(
                value = lux?.let { if (it >= 100f) "%.0f".format(it) else "%.1f".format(it) } ?: "--",
                unit = "lux",
                label = scene,
                accent = LabOrange,
            )
        }
        item { SectionLabel("Brightness · log scale") }
        item { Waveform(samples = logSamples, color = LabOrange, minSpan = 0.5f) }
        item {
            Text(
                text = "Log scale: each grid step ≈ ×10 brightness.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
            )
        }

        item { SectionLabel("Photo Exposure · ISO 100") }
        item {
            ValueCard(
                value = ev100?.let { "%.1f".format(it) } ?: "--",
                unit = "EV",
                label = "Incident-light EV100 (approx.)",
                accent = LabTeal,
            )
        }
        item {
            StatRow {
                MiniStat("f/2.8", shutterFor(2.8f) ?: "--", accent = LabBlue)
                MiniStat("f/8", shutterFor(8f) ?: "--", accent = LabBlue)
                MiniStat("f/16", shutterFor(16f) ?: "--", accent = LabBlue)
            }
        }
        item {
            Text(
                text = "Suggested shutter speeds at ISO 100 for the given apertures. The watch's ambient sensor is a rough incident meter — treat it as a starting point, then check your histogram. For other ISOs shift shutter by the ISO ratio.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}

private fun log2(x: Float): Float = (ln(x.toDouble()) / ln(2.0)).toFloat()

private fun formatShutter(t: Float): String {
    if (t <= 0f || t.isNaN() || t.isInfinite()) return "--"
    return when {
        t >= 1f -> if (t >= 60f) ">60 s" else "%.1f s".format(t)
        else -> {
            val denom = (1f / t).roundToInt().coerceAtLeast(1)
            "1/$denom"
        }
    }
}
