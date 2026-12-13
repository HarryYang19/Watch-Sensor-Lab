package com.harryyang19.sensorlab.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Reads only sensors exposed by the platform at runtime; missing sensors are never simulated. */
class SensorRepository(private val context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _snapshot = MutableStateFlow(SensorSnapshot())
    val snapshot: StateFlow<SensorSnapshot> = _snapshot

    private var registeredSensors = false
    private var gpsRegistered = false
    private var lastBaroAltitude: Float? = null
    private var lastBaroTimeNs: Long? = null
    private var lastStepTimeNs: Long? = null
    private var previousLocation: Location? = null
    private val waveLimit = 72

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) = handleLocation(location)
        override fun onProviderEnabled(provider: String) {
            update { it.copy(gpsStatus = "GNSS provider enabled · waiting for fix") }
        }
        override fun onProviderDisabled(provider: String) {
            update { it.copy(gpsStatus = "Location provider disabled") }
        }
    }

    fun startSensors() {
        if (registeredSensors) return
        val allSensors = sensorManager.getSensorList(Sensor.TYPE_ALL)
        val inventory = allSensors.map { sensor ->
            SensorInfo(
                name = sensor.name,
                vendor = sensor.vendor,
                type = sensor.type,
                typeLabel = sensorTypeLabel(sensor.type),
                range = sensor.maximumRange,
                resolution = sensor.resolution,
                powerMa = sensor.power
            )
        }.sortedWith(compareBy<SensorInfo> { it.typeLabel }.thenBy { it.name })
        update { it.copy(sensors = inventory) }

        val wantedTypes = listOf(
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_LINEAR_ACCELERATION,
            Sensor.TYPE_GRAVITY,
            Sensor.TYPE_GYROSCOPE,
            Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_PRESSURE,
            Sensor.TYPE_LIGHT,
            Sensor.TYPE_AMBIENT_TEMPERATURE,
            Sensor.TYPE_TEMPERATURE,
            Sensor.TYPE_HEART_RATE,
            Sensor.TYPE_STEP_COUNTER,
            Sensor.TYPE_STEP_DETECTOR,
            Sensor.TYPE_PROXIMITY,
            Sensor.TYPE_RELATIVE_HUMIDITY
        ).distinct()

        for (type in wantedTypes) {
            val sensor = sensorManager.getDefaultSensor(type) ?: continue
            if (type == Sensor.TYPE_HEART_RATE && !hasPermission(Manifest.permission.BODY_SENSORS)) continue
            if ((type == Sensor.TYPE_STEP_COUNTER || type == Sensor.TYPE_STEP_DETECTOR) &&
                !hasPermission(Manifest.permission.ACTIVITY_RECOGNITION)
            ) continue
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        registeredSensors = true
    }

    fun refreshProtectedSensors() {
        stopSensors()
        startSensors()
    }

    fun stopSensors() {
        if (!registeredSensors) return
        sensorManager.unregisterListener(this)
        registeredSensors = false
    }

    fun startTrip() {
        previousLocation = null
        update { it.copy(tripActive = true, tripDistanceM = 0.0, gpsStatus = "Requesting GNSS fix…") }
        startGpsUpdates()
    }

    fun stopTrip() {
        stopGpsUpdates()
        update { it.copy(tripActive = false, gpsStatus = "Trip paused · ${formatDistance(it.tripDistanceM)}") }
    }

    fun resetTrip() {
        stopGpsUpdates()
        previousLocation = null
        update { it.copy(tripActive = false, tripDistanceM = 0.0, gpsStatus = "Trip reset") }
    }

    fun resumeIfTripActive() {
        if (_snapshot.value.tripActive) startGpsUpdates()
    }

    fun pauseForBackground() {
        if (gpsRegistered) {
            stopGpsUpdates()
            if (_snapshot.value.tripActive) update { it.copy(gpsStatus = "Paused while app is in background") }
        }
        stopSensors()
    }

    private fun startGpsUpdates() {
        if (gpsRegistered) return
        if (!hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            update { it.copy(gpsStatus = "Precise location permission required for GNSS") }
            return
        }
        try {
            if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                update { it.copy(gpsStatus = "Turn on Location / GNSS in watch settings") }
                return
            }
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1_000L,
                0f,
                locationListener,
                Looper.getMainLooper()
            )
            gpsRegistered = true
            update { it.copy(gpsStatus = "GNSS active · acquiring satellites") }
        } catch (_: SecurityException) {
            update { it.copy(gpsStatus = "Location permission denied") }
        } catch (e: Exception) {
            update { it.copy(gpsStatus = "GNSS unavailable: ${e.javaClass.simpleName}") }
        }
    }

    private fun stopGpsUpdates() {
        if (!gpsRegistered) return
        try {
            locationManager.removeUpdates(locationListener)
        } catch (_: Exception) {
            // Location provider may already have shut down.
        }
        gpsRegistered = false
    }

    private fun handleLocation(location: Location) {
        val previous = previousLocation
        var nextDistance = _snapshot.value.tripDistanceM
        var derivedSpeed: Float? = null
        if (_snapshot.value.tripActive && previous != null) {
            val elapsed = (location.time - previous.time) / 1_000.0
            val delta = previous.distanceTo(location)
            val accuracyOk = !location.hasAccuracy() || location.accuracy <= 50f
            if (elapsed in 0.25..15.0 && delta < 250f && accuracyOk) {
                nextDistance += delta.toDouble()
                derivedSpeed = delta / elapsed.toFloat()
            }
        }
        previousLocation = location
        val speed = when {
            location.hasSpeed() && location.speed.isFinite() -> location.speed
            derivedSpeed != null -> derivedSpeed
            else -> _snapshot.value.gpsSpeedMps
        }
        val heading = if (location.hasBearing()) location.bearing else _snapshot.value.gpsBearingDeg
        val speedWave = speed?.let { append(_snapshot.value.speedWave, it * 3.6f) } ?: _snapshot.value.speedWave
        update {
            it.copy(
                gpsStatus = if (location.hasAccuracy()) "GNSS fix · ±${location.accuracy.toInt()} m" else "GNSS fix received",
                latitude = location.latitude,
                longitude = location.longitude,
                gpsAccuracyM = if (location.hasAccuracy()) location.accuracy else null,
                gpsAltitudeM = if (location.hasAltitude()) location.altitude else null,
                gpsSpeedMps = speed,
                gpsBearingDeg = heading,
                tripDistanceM = nextDistance,
                speedWave = speedWave
            )
        }
        updateCompassDeclination(location)
    }

    private fun updateCompassDeclination(location: Location) {
        val field = android.hardware.GeomagneticField(
            location.latitude.toFloat(),
            location.longitude.toFloat(),
            if (location.hasAltitude()) location.altitude.toFloat() else 0f,
            System.currentTimeMillis()
        )
        update { it.copy(declinationDeg = field.declination) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> update { s ->
                val mag = SensorMath.magnitude3(v[0], v[1], v[2]) / 9.80665f
                s.copy(ax = v[0], ay = v[1], az = v[2], accelWave = append(s.accelWave, mag))
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> update { it.copy(linearX = v[0], linearY = v[1], linearZ = v[2]) }
            Sensor.TYPE_GRAVITY -> update { it.copy(gravityX = v[0], gravityY = v[1], gravityZ = v[2]) }
            Sensor.TYPE_GYROSCOPE -> update { s ->
                val magnitude = SensorMath.magnitude3(v[0], v[1], v[2])
                s.copy(gyroX = v[0], gyroY = v[1], gyroZ = v[2], gyroWave = append(s.gyroWave, magnitude))
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                update { s ->
                    val magnitude = SensorMath.magnitude3(v[0], v[1], v[2])
                    s.copy(
                        magneticX = v[0], magneticY = v[1], magneticZ = v[2],
                        magneticUt = magnitude,
                        magWave = append(s.magWave, magnitude)
                    )
                }
                recalculateOrientation()
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                val matrix = FloatArray(9)
                val orientation = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(matrix, v)
                SensorManager.getOrientation(matrix, orientation)
                val heading = normalizeDegrees(Math.toDegrees(orientation[0].toDouble()).toFloat())
                update { s ->
                    val corrected = normalizeDegrees(heading + (s.declinationDeg ?: 0f))
                    s.copy(
                        headingDeg = corrected,
                        pitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat(),
                        rollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat()
                    )
                }
            }
            Sensor.TYPE_PRESSURE -> {
                val pressure = v[0]
                val altitude = SensorMath.altitudeFromPressure(pressure)
                val oldAlt = lastBaroAltitude
                val oldTime = lastBaroTimeNs
                val climb = if (oldAlt != null && oldTime != null) {
                    val dt = (event.timestamp - oldTime) / 1_000_000_000f
                    if (dt in 0.2f..10f) (altitude - oldAlt) / dt else null
                } else null
                lastBaroAltitude = altitude
                lastBaroTimeNs = event.timestamp
                update { s ->
                    s.copy(
                        pressureHpa = pressure,
                        baroAltitudeM = altitude,
                        baroClimbMps = climb ?: s.baroClimbMps,
                        pressureWave = append(s.pressureWave, pressure)
                    )
                }
            }
            Sensor.TYPE_LIGHT -> update { s -> s.copy(lightLux = v[0], lightWave = append(s.lightWave, v[0])) }
            Sensor.TYPE_AMBIENT_TEMPERATURE, Sensor.TYPE_TEMPERATURE -> update { s ->
                s.copy(ambientTempC = v[0], temperatureWave = append(s.temperatureWave, v[0]))
            }
            Sensor.TYPE_HEART_RATE -> update { it.copy(heartRateBpm = v[0]) }
            Sensor.TYPE_STEP_COUNTER -> update { it.copy(stepsSinceBoot = v[0].toLong()) }
            Sensor.TYPE_STEP_DETECTOR -> {
                val previous = lastStepTimeNs
                val cadence = if (previous != null) {
                    val interval = (event.timestamp - previous) / 1_000_000_000f
                    if (interval in 0.25f..3.0f) 60f / interval else null
                } else null
                lastStepTimeNs = event.timestamp
                update { it.copy(appStepCount = it.appStepCount + 1, cadenceSpm = cadence ?: it.cadenceSpm) }
            }
            Sensor.TYPE_PROXIMITY -> update { it.copy(proximityCm = v[0]) }
            Sensor.TYPE_RELATIVE_HUMIDITY -> update { it.copy(relativeHumidity = v[0]) }
        }
    }

    private fun recalculateOrientation() {
        val s = _snapshot.value
        val gravity = floatArrayOf(s.gravityX, s.gravityY, s.gravityZ)
        val geomagnetic = floatArrayOf(s.magneticX, s.magneticY, s.magneticZ)
        if (SensorMath.magnitude3(gravity[0], gravity[1], gravity[2]) < 1f || s.magneticUt == null) return
        val rotation = FloatArray(9)
        val inclination = FloatArray(9)
        if (SensorManager.getRotationMatrix(rotation, inclination, gravity, geomagnetic)) {
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotation, orientation)
            val raw = normalizeDegrees(Math.toDegrees(orientation[0].toDouble()).toFloat())
            update {
                it.copy(
                    headingDeg = normalizeDegrees(raw + (it.declinationDeg ?: 0f)),
                    pitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat(),
                    rollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat()
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun setTemperatureResult(objectC: Float?, ambientC: Float?, status: String) {
        update { s ->
            val wave = objectC?.let { append(s.temperatureWave, it) } ?: s.temperatureWave
            s.copy(objectTempC = objectC, sdkAmbientTempC = ambientC, temperatureStatus = status,
                temperatureSdkStatus = status, temperatureWave = wave)
        }
    }

    fun setTemperatureSdkStatus(status: String) {
        update { it.copy(temperatureSdkStatus = status) }
    }

    fun setGpsStatus(status: String) {
        update { it.copy(gpsStatus = status) }
    }

    fun setSdkHeartRate(value: Float?) {
        update { it.copy(sdkHeartRateBpm = value) }
    }

    fun setIbiSamples(values: List<Int>) {
        val valid = values.filter { it in 300..2_000 }
        if (valid.isEmpty()) return
        update { s ->
            val combined = s.ibiMs + valid
            s.copy(ibiMs = if (combined.size > waveLimit) combined.takeLast(waveLimit) else combined)
        }
    }

    fun setSpO2(value: Float?, status: String) {
        update { it.copy(spo2Percent = value, bioSensorStatus = status) }
    }

    fun setBioSensorStatus(status: String) {
        update { it.copy(bioSensorStatus = status) }
    }

    fun setSdkTrackers(trackers: List<String>) {
        update { it.copy(sdkTrackers = trackers) }
    }

    fun setPpgSample(value: Float) {
        update { it.copy(ppgWave = append(it.ppgWave, value)) }
    }

    fun setPpgStatus(status: String) {
        update { it.copy(ppgStatus = status) }
    }

    fun setEcgSamples(values: List<Float>) {
        if (values.isEmpty()) return
        update { s -> s.copy(ecgWave = appendMany(s.ecgWave, values, 500)) }
    }

    fun setEcgStatus(status: String) {
        update { it.copy(ecgStatus = status) }
    }

    fun setBiaResult(
        bodyFatPercent: Float?,
        skeletalMuscleKg: Float?,
        totalBodyWaterL: Float?,
        basalMetabolicRate: Float?,
        status: String
    ) {
        update {
            it.copy(
                bodyFatPercent = bodyFatPercent,
                skeletalMuscleKg = skeletalMuscleKg,
                totalBodyWaterL = totalBodyWaterL,
                basalMetabolicRate = basalMetabolicRate,
                biaStatus = status
            )
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun update(transform: (SensorSnapshot) -> SensorSnapshot) {
        _snapshot.value = transform(_snapshot.value)
    }

    private fun append(source: List<Float>, value: Float): List<Float> =
        appendMany(source, listOf(value), waveLimit)

    private fun appendMany(source: List<Float>, values: List<Float>, limit: Int): List<Float> {
        val valid = values.filter { it.isFinite() }
        if (valid.isEmpty()) return source
        val combined = source + valid
        return if (combined.size > limit) combined.takeLast(limit) else combined
    }

    private fun normalizeDegrees(value: Float): Float = ((value % 360f) + 360f) % 360f

    private fun formatDistance(meters: Double): String =
        if (meters >= 1_000.0) "%.2f km".format(meters / 1_000.0) else "%.0f m".format(meters)

    private fun sensorTypeLabel(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_MAGNETIC_FIELD -> "Geomagnetic field"
        Sensor.TYPE_ORIENTATION -> "Orientation (legacy)"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_LIGHT -> "Ambient light"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_TEMPERATURE, Sensor.TYPE_AMBIENT_TEMPERATURE -> "Temperature"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear acceleration"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation vector"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Relative humidity"
        Sensor.TYPE_HEART_RATE -> "Heart rate"
        Sensor.TYPE_STEP_COUNTER -> "Step counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step detector"
        else -> "Sensor type $type"
    }
}
