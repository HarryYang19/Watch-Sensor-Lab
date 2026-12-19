package com.sensorlab.watch.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.GpsTracker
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
import com.sensorlab.watch.ui.theme.LabTeal
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import kotlinx.coroutines.delay

@Composable
fun GpsScreen() {
    val context = LocalContext.current
    val hasGps = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
    }
    val (granted, request) = rememberPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)

    val tracker = remember { GpsTracker(context.applicationContext) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(tracker, granted, hasGps, lifecycleOwner) {
        var started = false
        fun startTracking() {
            if (!started && granted && hasGps) started = tracker.start()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> startTracking()
                Lifecycle.Event.ON_PAUSE -> {
                    if (started) tracker.stop()
                    started = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            startTracking()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (started) tracker.stop()
        }
    }
    val state by tracker.state.collectAsStateWithLifecycle()
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(hasGps, granted) {
        if (!hasGps || !granted) return@LaunchedEffect
        while (true) {
            delay(1_000L)
            nowElapsed = SystemClock.elapsedRealtime()
        }
    }
    val hasFreshFix = state.hasFix && nowElapsed - state.lastFixElapsed <= 5_000L

    LabScreen(title = "GPS Speed") {
        if (!hasGps) {
            item {
                UnavailableCard("No GPS hardware", "This watch has no GNSS receiver.")
            }
            return@LabScreen
        }
        if (!granted) {
            item {
                UnavailableCard(
                    "Location permission needed",
                    "GPS speed requires the Location permission. Data stays on the watch.",
                )
            }
            item { ActionChip("Allow location", primary = true, onClick = request) }
            return@LabScreen
        }

        item {
            ValueCard(
                value = if (hasFreshFix) "%.1f".format(state.speedKmh) else "--",
                unit = "km/h",
                label = when {
                    hasFreshFix -> "Current speed"
                    state.lastFixElapsed > 0L -> "GPS fix lost · waiting…"
                    else -> "Searching for satellites…"
                },
                accent = if (hasFreshFix) LabGreen else OnSurfaceDim,
            )
        }
        item {
            StatRow {
                MiniStat("Max", "%.1f".format(state.maxKmh), accent = LabBlue)
                MiniStat("Avg", "%.1f".format(state.avgKmh), accent = LabBlue)
                MiniStat(
                    "Distance",
                    if (state.distanceM >= 1000f) "%.2f km".format(state.distanceM / 1000f)
                    else "%.0f m".format(state.distanceM),
                    accent = LabTeal,
                )
            }
        }
        item {
            StatRow {
                val pace = if (hasFreshFix && state.speedKmh > 1f) 60f / state.speedKmh else null
                MiniStat(
                    "Pace",
                    pace?.let {
                        val m = it.toInt()
                        val s = ((it - m) * 60).toInt()
                        "%d'%02d\"/km".format(m, s)
                    } ?: "--",
                )
                MiniStat(
                    "GPS alt",
                    state.altitudeM?.let { "%.0f m".format(it) } ?: "--",
                )
                MiniStat(
                    "Accuracy",
                    state.accuracyM?.let { "±%.0f m".format(it) } ?: "--",
                )
            }
        }
        item { SectionLabel("Speed waveform · km/h") }
        item { Waveform(samples = state.speedSamples, color = LabGreen, minSpan = 2f, heightDp = 100) }
        item {
            StatRow {
                MiniStat("Satellites used", state.satsUsed.toString(), accent = LabTeal)
                MiniStat("In view", state.satsTotal.toString())
            }
        }
        item { ActionChip("Reset trip", onClick = { tracker.resetTrip() }) }
        item {
            Text(
                text = "Works standalone on the watch (GPS / GLONASS / BeiDou / Galileo). Keep this screen open while tracking; distance ignores GPS jitter under 1.5 m.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}
