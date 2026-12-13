package com.harryyang19.sensorlab.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harryyang19.sensorlab.data.SensorMath
import com.harryyang19.sensorlab.data.SensorSnapshot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private enum class LabPage(val label: String, val title: String) {
    HOME("Home", "Sensor Lab"),
    COMPASS("Compass", "Magnetic field"),
    PRESSURE("Pressure", "Barometer & altitude"),
    MOTION("Motion", "Motion & steps"),
    LIGHT("Light", "Ambient light"),
    GPS("GPS", "GNSS speed & trip"),
    THERMAL("Thermal", "Temperature & body"),
    INVENTORY("Sensors", "Hardware inventory")
}

private val bg = Color(0xFF080C12)
private val cardBg = Color(0xFF151D28)
private val accent = Color(0xFF78D6FF)
private val accent2 = Color(0xFF8BE0B0)
private val muted = Color(0xFF9EADBF)

@Composable
fun SensorLabApp(
    snapshot: SensorSnapshot,
    onAskSensorPermissions: () -> Unit,
    onStartTrip: () -> Unit,
    onStopTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onMeasureTemperature: () -> Unit,
    onStartTemperatureTracking: () -> Unit,
    onStopTemperatureTracking: () -> Unit,
    onStartSdkHeartRate: () -> Unit,
    onStopSdkHeartRate: () -> Unit,
    onMeasureSpO2: () -> Unit,
    onStartPpg: () -> Unit,
    onStopPpg: () -> Unit,
    onMeasureEcg: () -> Unit,
    onMeasureBia: (Float, Float, Int, Int) -> Unit
) {
    var page by remember { mutableStateOf(LabPage.HOME) }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            secondary = accent2,
            background = bg,
            surface = cardBg,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = bg) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SENSOR LAB", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Text(page.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Text("LIVE", color = accent2, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LabPage.values().forEach { item ->
                        FilterChip(
                            selected = page == item,
                            onClick = { page = item },
                            label = { Text(item.label, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (page) {
                        LabPage.HOME -> HomePage(snapshot)
                        LabPage.COMPASS -> CompassPage(snapshot)
                        LabPage.PRESSURE -> PressurePage(snapshot)
                        LabPage.MOTION -> MotionPage(snapshot, onAskSensorPermissions)
                        LabPage.LIGHT -> LightPage(snapshot)
                        LabPage.GPS -> GpsPage(snapshot, onStartTrip, onStopTrip, onResetTrip)
                        LabPage.THERMAL -> ThermalPage(
                            snapshot, onAskSensorPermissions, onMeasureTemperature,
                            onStartTemperatureTracking, onStopTemperatureTracking,
                            onStartSdkHeartRate, onStopSdkHeartRate, onMeasureSpO2,
                            onStartPpg, onStopPpg, onMeasureEcg, onMeasureBia
                        )
                        LabPage.INVENTORY -> InventoryPage(snapshot)
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun HomePage(s: SensorSnapshot) {
    Panel {
        Text("WATCH SENSOR OVERVIEW", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("${s.sensors.size} sensors detected", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Features appear only when the watch exposes the required sensor.", color = muted, fontSize = 11.sp)
    }
    MetricRow(
        Metric("Magnetic field", number(s.magneticUt, 1), "µT"),
        Metric("Pressure", number(s.pressureHpa, 1), "hPa")
    )
    MetricRow(
        Metric("Barometric altitude", number(s.baroAltitudeM, 0), "m · estimated"),
        Metric("Ambient light", number(s.lightLux, 0), "lux")
    )
    MetricRow(
        Metric("Motion", "%.2f".format(s.totalAccelerationG), "g total"),
        Metric("GPS speed", s.gpsSpeedMps?.let { "%.1f".format(SensorMath.kmh(it)) } ?: "—", "km/h")
    )
    Panel {
        Text("QUICK STATUS", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatusLine("Compass", s.headingDeg?.let { "${it.toInt()}° ${SensorMath.cardinal(it)}" } ?: "Waiting for orientation")
        StatusLine("GNSS", s.gpsStatus)
        StatusLine("Heart rate", (s.sdkHeartRateBpm ?: s.heartRateBpm)?.let { "${it.toInt()} bpm" } ?: "Not exposed / permission needed")
        StatusLine("Temperature", s.temperatureSdkStatus)
    }
    Panel {
        Text("TREND SNAPSHOT", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        WaveChart("Magnetic field", s.magWave, "µT", accent)
        WaveChart("Pressure", s.pressureWave, "hPa", accent2)
    }
}

@Composable
private fun CompassPage(s: SensorSnapshot) {
    Panel {
        Text("MAGNETOMETER", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.headingDeg?.let { "%.0f°".format(it) } ?: "—", fontSize = 38.sp, fontWeight = FontWeight.Bold)
                Text(s.headingDeg?.let { SensorMath.cardinal(it) } ?: "Waiting for heading", color = accent, fontSize = 15.sp)
            }
            CompassDial(s.headingDeg)
        }
        Text("Heading is tilt-compensated when the rotation / gravity sensors are available.", color = muted, fontSize = 10.sp)
    }
    MetricRow(
        Metric("Field strength", number(s.magneticUt, 2), "µT"),
        Metric("Declination", number(s.declinationDeg, 1), "° · GPS based")
    )
    Panel {
        Text("MAGNETIC VECTOR", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatusLine("X axis", "%.2f µT".format(s.magneticX))
        StatusLine("Y axis", "%.2f µT".format(s.magneticY))
        StatusLine("Z axis", "%.2f µT".format(s.magneticZ))
        val field = s.magneticUt
        val quality = when {
            field == null -> "No magnetometer data"
            field < 20f || field > 70f -> "Unusual field · nearby interference possible"
            else -> "Within a broad geomagnetic range"
        }
        Text(quality, color = if (field != null && (field < 20f || field > 70f)) accent2 else muted, fontSize = 11.sp)
    }
    WaveChart("Total magnetic field · live", s.magWave, "µT", accent)
}

@Composable
private fun PressurePage(s: SensorSnapshot) {
    MetricRow(
        Metric("Station pressure", number(s.pressureHpa, 2), "hPa"),
        Metric("Estimated altitude", number(s.baroAltitudeM, 0), "m")
    )
    MetricRow(
        Metric("Vertical trend", s.baroClimbMps?.let { "${if (it >= 0) "+" else ""}%.2f".format(it) } ?: "—", "m/s"),
        Metric("GPS altitude", s.gpsAltitudeM?.let { "%.0f".format(it) } ?: "—", "m")
    )
    WaveChart("Pressure history", s.pressureWave, "hPa", accent)
    Panel {
        Text("HOW TO READ THIS", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Altitude is calculated from station pressure using the standard-atmosphere reference of 1013.25 hPa. Weather changes affect the result. Use the trend for relative ascent / descent; GPS altitude is shown separately when available.", color = muted, fontSize = 11.sp)
    }
}

@Composable
private fun MotionPage(s: SensorSnapshot, onAskPermissions: () -> Unit) {
    MetricRow(
        Metric("Total acceleration", "%.2f".format(s.totalAccelerationG), "g"),
        Metric("Linear acceleration", "%.2f".format(s.linearAccelerationMagnitude), "m/s²")
    )
    MetricRow(
        Metric("Angular speed", "%.2f".format(s.angularSpeedMagnitude), "rad/s"),
        Metric("Tilt", s.pitchDeg?.let { "%.0f°".format(it) } ?: "—", "pitch")
    )
    WaveChart("Acceleration magnitude", s.accelWave, "g · raw magnitude", accent)
    WaveChart("Angular velocity magnitude", s.gyroWave, "rad/s", accent2)
    Panel {
        Text("STEP & ACTIVITY", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatusLine("Hardware step count", s.stepsSinceBoot?.toString() ?: "Unavailable")
        StatusLine("App-observed steps", s.appStepCount.toString())
        StatusLine("Cadence", s.cadenceSpm?.let { "%.0f steps/min".format(it) } ?: "Waiting for steps")
        Text("Step counter is cumulative since reboot. App-observed steps count only while this app is active. Sensor axes are expressed in m/s² and rad/s.", color = muted, fontSize = 10.sp)
        Button(onClick = onAskPermissions, modifier = Modifier.fillMaxWidth()) { Text("Enable steps / heart-rate permission") }
    }
    Panel {
        Text("AXES", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatusLine("Acceleration", "X ${fmt(s.ax)} · Y ${fmt(s.ay)} · Z ${fmt(s.az)} m/s²")
        StatusLine("Gyroscope", "X ${fmt(s.gyroX)} · Y ${fmt(s.gyroY)} · Z ${fmt(s.gyroZ)} rad/s")
        StatusLine("Gravity", "X ${fmt(s.gravityX)} · Y ${fmt(s.gravityY)} · Z ${fmt(s.gravityZ)} m/s²")
    }
}

@Composable
private fun LightPage(s: SensorSnapshot) {
    Panel {
        Text("AMBIENT ILLUMINANCE", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.lightLux?.let { "%.0f".format(it) } ?: "—", fontSize = 42.sp, fontWeight = FontWeight.Bold)
        Text("lux", color = accent, fontSize = 14.sp)
        Text(lightDescription(s.lightLux), color = muted, fontSize = 12.sp)
    }
    WaveChart("Light level over time", s.lightWave, "lux", accent)
    Panel {
        Text("ADDITIONAL ENVIRONMENT SENSORS", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        StatusLine("Relative humidity", number(s.relativeHumidity, 1) + if (s.relativeHumidity != null) " %" else "")
        StatusLine("Proximity", number(s.proximityCm, 1) + if (s.proximityCm != null) " cm" else "")
        StatusLine("Ambient temperature", number(s.ambientTempC, 1) + if (s.ambientTempC != null) " °C" else "")
        Text("These are optional Android sensor types. Many watches do not expose humidity, proximity or ambient-air temperature.", color = muted, fontSize = 9.sp)
    }
    Panel {
        Text("PRACTICAL USES", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("• Compare indoor and outdoor light.\n• Check whether a room is dim or brightly lit.\n• Observe changes while moving between spaces.", color = Color.White, fontSize = 11.sp)
    }
}

@Composable
private fun GpsPage(
    s: SensorSnapshot,
    onStartTrip: () -> Unit,
    onStopTrip: () -> Unit,
    onResetTrip: () -> Unit
) {
    Panel {
        Text("GNSS TRACKING", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.gpsSpeedMps?.let { "%.1f".format(SensorMath.kmh(it)) } ?: "—", fontSize = 42.sp, fontWeight = FontWeight.Bold)
        Text("km/h GPS speed", color = accent, fontSize = 13.sp)
        Text("Pace · ${SensorMath.formatPace(SensorMath.pacePerKmSeconds(s.gpsSpeedMps ?: 0f))} min/km", color = muted, fontSize = 11.sp)
        Text(s.gpsStatus, color = accent2, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = if (s.tripActive) onStopTrip else onStartTrip, modifier = Modifier.weight(1f)) {
                Text(if (s.tripActive) "Pause" else "Start trip", fontSize = 11.sp)
            }
            Button(onClick = onResetTrip, modifier = Modifier.weight(1f)) { Text("Reset", fontSize = 11.sp) }
        }
    }
    MetricRow(
        Metric("Trip distance", distance(s.tripDistanceM), ""),
        Metric("Accuracy", s.gpsAccuracyM?.let { "±%.0f".format(it) } ?: "—", "m")
    )
    MetricRow(
        Metric("Latitude", s.latitude?.let { "%.5f".format(it) } ?: "—", "°"),
        Metric("Longitude", s.longitude?.let { "%.5f".format(it) } ?: "—", "°")
    )
    MetricRow(
        Metric("GPS altitude", s.gpsAltitudeM?.let { "%.0f".format(it) } ?: "—", "m"),
        Metric("Course", s.gpsBearingDeg?.let { "%.0f°".format(it) } ?: "—", "")
    )
    WaveChart("GPS speed history", s.speedWave, "km/h", accent2)
    Panel {
        Text("TRACKING NOTES", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Uses the watch's GNSS location provider. Keep this screen open for live tracking; the trip pauses while the app is in the background. GPS speed is separate from step cadence and may need time outdoors to acquire a fix.", color = muted, fontSize = 10.sp)
    }
}

@Composable
private fun ThermalPage(
    s: SensorSnapshot,
    onAskPermissions: () -> Unit,
    onMeasureTemperature: () -> Unit,
    onStartTemperatureTracking: () -> Unit,
    onStopTemperatureTracking: () -> Unit,
    onStartSdkHeartRate: () -> Unit,
    onStopSdkHeartRate: () -> Unit,
    onMeasureSpO2: () -> Unit,
    onStartPpg: () -> Unit,
    onStopPpg: () -> Unit,
    onMeasureEcg: () -> Unit,
    onMeasureBia: (Float, Float, Int, Int) -> Unit
) {
    var heightText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }
    var ageText by remember { mutableStateOf("") }
    var genderCode by remember { mutableStateOf<Int?>(null) }
    val height = heightText.toFloatOrNull()
    val weight = weightText.toFloatOrNull()
    val age = ageText.toIntOrNull()
    val biaProfileValid = height != null && height in 20f..300f &&
        weight != null && weight in 2f..500f && age != null && age in 0..200 && genderCode != null

    MetricRow(
        Metric("Skin / object contact", number(s.objectTempC, 1), "°C · surface"),
        Metric("Watch ambient", number(s.sdkAmbientTempC ?: s.ambientTempC, 1), "°C")
    )
    MetricRow(
        Metric("Heart rate", number(s.sdkHeartRateBpm ?: s.heartRateBpm, 0), "bpm"),
        Metric("Blood oxygen", number(s.spo2Percent, 0), "% SpO₂")
    )
    MetricRow(
        Metric("IBI", s.ibiMs.lastOrNull()?.toString() ?: "—", "ms · beat interval"),
        Metric("RMSSD", number(s.rmssdMs, 1), "ms · short-window")
    )
    Panel {
        Text("TEMPERATURE SENSOR", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.temperatureSdkStatus, color = accent, fontSize = 11.sp)
        Text(s.temperatureStatus, color = muted, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onStartTemperatureTracking, modifier = Modifier.weight(1f)) { Text("Start skin trend", fontSize = 10.sp) }
            Button(onClick = onStopTemperatureTracking, modifier = Modifier.weight(1f)) { Text("Stop", fontSize = 10.sp) }
        }
        Button(onClick = onMeasureTemperature, modifier = Modifier.fillMaxWidth()) { Text("Measure object temperature · 30 sec") }
        Button(onClick = onAskPermissions, modifier = Modifier.fillMaxWidth()) { Text("Grant body-sensor permission") }
        Text("When worn, the continuous tracker follows skin-surface temperature. The one-shot mode reads an object touching the rear sensor and the ambient temperature around the watch. Neither is core-body temperature; object readings are contact-only, not infrared.", color = muted, fontSize = 9.sp)
    }
    WaveChart("Skin / object temperature trend", s.temperatureWave, "°C", accent2)

    Panel {
        Text("OPTICAL BIOACTIVE SENSOR", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.bioSensorStatus, color = accent, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onStartSdkHeartRate, modifier = Modifier.weight(1f)) { Text("Start HR", fontSize = 10.sp) }
            Button(onClick = onStopSdkHeartRate, modifier = Modifier.weight(1f)) { Text("Stop HR", fontSize = 10.sp) }
        }
        Button(onClick = onMeasureSpO2, modifier = Modifier.fillMaxWidth()) { Text("Measure SpO₂ (up to 30 sec)") }
        Text("PPG is the raw optical pulse waveform. Start it only when you need the trace; it uses more sensor activity than the processed heart-rate value. IBI is the beat-to-beat interval returned with heart rate; RMSSD is a short-window exploratory estimate, not a medical metric.", color = muted, fontSize = 9.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onStartPpg, modifier = Modifier.weight(1f)) { Text("Start PPG", fontSize = 10.sp) }
            Button(onClick = onStopPpg, modifier = Modifier.weight(1f)) { Text("Stop PPG", fontSize = 10.sp) }
        }
        Text(s.ppgStatus, color = muted, fontSize = 9.sp)
    }
    WaveChart("IBI sequence", s.ibiMs.map { it.toFloat() }, "ms", accent)
    WaveChart("PPG Green · raw optical signal", s.ppgWave, "ADC", accent2)

    Panel {
        Text("ELECTRICAL HEART SIGNAL · ECG", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.ecgStatus, color = accent, fontSize = 10.sp)
        Button(onClick = onMeasureEcg, modifier = Modifier.fillMaxWidth()) { Text("Start ECG capture · 30 sec") }
        Text("Wear the watch snugly and touch the Home key with the index finger of your other hand. The trace is raw signal only; this app does not classify rhythms or diagnose conditions.", color = muted, fontSize = 9.sp)
    }
    WaveChart("ECG waveform · latest 1-second window", s.ecgWave, "mV", accent)

    Panel {
        Text("BIOELECTRICAL IMPEDANCE · BIA", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(s.biaStatus, color = accent, fontSize = 9.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = heightText,
                onValueChange = { heightText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                modifier = Modifier.weight(1f),
                label = { Text("Height cm", fontSize = 9.sp) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
            OutlinedTextField(
                value = weightText,
                onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                modifier = Modifier.weight(1f),
                label = { Text("Weight kg", fontSize = 9.sp) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = ageText,
                onValueChange = { ageText = it.filter(Char::isDigit).take(3) },
                modifier = Modifier.weight(1f),
                label = { Text("Age", fontSize = 9.sp) },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            FilterChip(selected = genderCode == 0, onClick = { genderCode = 0 }, label = { Text("Female", fontSize = 9.sp) })
            FilterChip(selected = genderCode == 1, onClick = { genderCode = 1 }, label = { Text("Male", fontSize = 9.sp) })
        }
        Button(
            onClick = { onMeasureBia(height!!, weight!!, age!!, genderCode!!) },
            enabled = biaProfileValid,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Measure body composition") }
        MetricRow(
            Metric("Body fat", number(s.bodyFatPercent, 1), "%"),
            Metric("Skeletal muscle", number(s.skeletalMuscleKg, 1), "kg")
        )
        MetricRow(
            Metric("Total body water", number(s.totalBodyWaterL, 1), "L"),
            Metric("Basal metabolism", number(s.basalMetabolicRate, 0), "kcal/day")
        )
        Text("BIA uses the profile entered above only for this measurement. The form is held in memory and is not uploaded or saved by this app. BIA results are estimates for wellness use, not medical assessments.", color = muted, fontSize = 9.sp)
    }

    Panel {
        Text("SDK CAPABILITIES ON THIS WATCH", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(if (s.sdkTrackers.isEmpty()) "Not queried yet · start a Samsung sensor feature to connect" else s.sdkTrackers.joinToString(" · "), color = Color.White, fontSize = 9.sp)
        Text("Samsung Health Sensor SDK can expose different trackers depending on model and service version. Official SDK access is restricted to approved partner apps; developer mode is for testing only.", color = muted, fontSize = 9.sp)
        Text("Health measurements are wellness features only and must not be used for diagnosis or treatment.", color = muted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InventoryPage(s: SensorSnapshot) {
    Panel {
        Text("RUNTIME SENSOR INVENTORY", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("${s.sensors.size} hardware / platform entries", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("This is the actual sensor list returned by Android on this watch, not a hard-coded model checklist.", color = muted, fontSize = 10.sp)
    }
    if (s.sensors.isEmpty()) {
        Panel { Text("No sensor list received yet. Re-open the page after the watch app starts.", color = muted, fontSize = 11.sp) }
    }
    s.sensors.forEach { sensor ->
        Panel {
            Text(sensor.typeLabel, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(sensor.name, color = Color.White, fontSize = 11.sp)
            Text(sensor.vendor, color = muted, fontSize = 9.sp)
            StatusLine("Type / range", "${sensor.type} · ${fmt(sensor.range)}")
            StatusLine("Resolution / power", "${fmt(sensor.resolution)} · ${fmt(sensor.powerMa)} mA")
        }
    }
    Panel {
        Text("NOT VISIBLE IN SENSOR MANAGER", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("Some Samsung BioActive and skin-temperature hardware is accessed through Samsung Health Sensor SDK instead of ordinary Android sensors. Hardware inventory above intentionally lists only Android SensorManager entries.", color = muted, fontSize = 10.sp)
    }
}

private data class Metric(val label: String, val value: String, val unit: String)

@Composable
private fun MetricRow(left: Metric, right: Metric) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MetricTile(left, Modifier.weight(1f))
        MetricTile(right, Modifier.weight(1f))
    }
}

@Composable
private fun MetricTile(metric: Metric, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = cardBg)) {
        Column(modifier = Modifier.fillMaxWidth().padding(11.dp)) {
            Text(metric.label, color = muted, fontSize = 10.sp, maxLines = 2)
            Text(metric.value, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (metric.unit.isNotBlank()) Text(metric.unit, color = accent, fontSize = 9.sp)
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = cardBg)) {
        Column(modifier = Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        Text(value, color = Color.White, fontSize = 10.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1.5f))
    }
}

@Composable
private fun WaveChart(title: String, samples: List<Float>, unit: String, lineColor: Color) {
    Panel {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(if (samples.isEmpty()) "No samples" else "${samples.size} samples", color = muted, fontSize = 9.sp)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(88.dp).background(Color(0xFF0C131D), RoundedCornerShape(14.dp)).padding(5.dp)) {
            val left = 3.dp.toPx()
            val right = size.width - 3.dp.toPx()
            val top = 7.dp.toPx()
            val bottom = size.height - 7.dp.toPx()
            val graphHeight = bottom - top
            repeat(3) { index ->
                val y = top + graphHeight * index / 2f
                drawLine(Color(0xFF263547), Offset(left, y), Offset(right, y), 1.dp.toPx())
            }
            if (samples.size > 1) {
                val low = samples.minOrNull() ?: 0f
                val high = samples.maxOrNull() ?: 1f
                val span = max(high - low, 0.0001f)
                val path = Path()
                samples.forEachIndexed { index, value ->
                    val x = left + (right - left) * index / (samples.size - 1).toFloat()
                    val y = bottom - ((value - low) / span) * graphHeight
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, lineColor, style = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(lineColor, radius = 3.dp.toPx(), center = Offset(right, bottom - ((samples.last() - low) / span) * graphHeight))
            }
        }
        if (samples.isNotEmpty()) {
            Text("Min ${fmt(samples.minOrNull())} · Max ${fmt(samples.maxOrNull())} · Now ${fmt(samples.last())} $unit", color = muted, fontSize = 9.sp)
        } else {
            Text("Waiting for sensor events", color = muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun CompassDial(heading: Float?) {
    Box(modifier = Modifier.size(106.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension * 0.43f
            drawCircle(Color(0xFF243547), radius, center, style = Stroke(width = 2.dp.toPx()))
            for (i in 0 until 36) {
                val angle = i * PI.toFloat() / 18f - PI.toFloat() / 2f
                val inner = radius * if (i % 3 == 0) 0.78f else 0.88f
                val outerPoint = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
                val innerPoint = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner)
                drawLine(if (i % 3 == 0) accent else Color(0xFF53677C), innerPoint, outerPoint, if (i % 3 == 0) 1.8.dp.toPx() else 1.dp.toPx())
            }
            if (heading != null) {
                val angle = Math.toRadians(heading.toDouble()).toFloat() - PI.toFloat() / 2f
                val tip = Offset(center.x + cos(angle) * radius * 0.72f, center.y + sin(angle) * radius * 0.72f)
                drawLine(accent, center, tip, 4.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(accent2, 4.dp.toPx(), center)
            }
        }
        Text("N", modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun number(value: Float?, decimals: Int): String = value?.takeIf { it.isFinite() }?.let { "%.${decimals}f".format(it) } ?: "—"
private fun fmt(value: Float?): String = value?.takeIf { it.isFinite() }?.let { "%.2f".format(it) } ?: "—"
private fun distance(meters: Double): String = if (meters >= 1_000) "%.2f km".format(meters / 1_000) else "%.0f m".format(meters)
private fun lightDescription(lux: Float?): String = when {
    lux == null -> "No light sensor data"
    lux < 10f -> "Very dim / dark environment"
    lux < 100f -> "Low indoor lighting"
    lux < 500f -> "Typical indoor lighting"
    lux < 10_000f -> "Bright indoor / shaded outdoor"
    else -> "Direct or strong outdoor light"
}
