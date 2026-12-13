package com.harryyang19.sensorlab.data

data class SensorInfo(
    val name: String,
    val vendor: String,
    val type: Int,
    val typeLabel: String,
    val range: Float,
    val resolution: Float,
    val powerMa: Float
)

data class SensorSnapshot(
    val ax: Float = 0f,
    val ay: Float = 0f,
    val az: Float = 0f,
    val linearX: Float = 0f,
    val linearY: Float = 0f,
    val linearZ: Float = 0f,
    val gravityX: Float = 0f,
    val gravityY: Float = 0f,
    val gravityZ: Float = 0f,
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val magneticX: Float = 0f,
    val magneticY: Float = 0f,
    val magneticZ: Float = 0f,
    val magneticUt: Float? = null,
    val headingDeg: Float? = null,
    val declinationDeg: Float? = null,
    val rollDeg: Float? = null,
    val pitchDeg: Float? = null,
    val pressureHpa: Float? = null,
    val baroAltitudeM: Float? = null,
    val baroClimbMps: Float? = null,
    val lightLux: Float? = null,
    val ambientTempC: Float? = null,
    val heartRateBpm: Float? = null,
    val sdkHeartRateBpm: Float? = null,
    val ibiMs: List<Int> = emptyList(),
    val spo2Percent: Float? = null,
    val bioSensorStatus: String = "Samsung Health Sensor SDK not connected",
    val sdkTrackers: List<String> = emptyList(),
    val ppgStatus: String = "PPG stopped",
    val ppgWave: List<Float> = emptyList(),
    val ecgStatus: String = "ECG not measured",
    val ecgWave: List<Float> = emptyList(),
    val biaStatus: String = "Body composition not measured",
    val bodyFatPercent: Float? = null,
    val skeletalMuscleKg: Float? = null,
    val totalBodyWaterL: Float? = null,
    val basalMetabolicRate: Float? = null,
    val stepsSinceBoot: Long? = null,
    val appStepCount: Long = 0L,
    val cadenceSpm: Float? = null,
    val proximityCm: Float? = null,
    val relativeHumidity: Float? = null,
    val objectTempC: Float? = null,
    val sdkAmbientTempC: Float? = null,
    val temperatureStatus: String = "Not measured",
    val temperatureSdkStatus: String = "Optional Samsung SDK not connected",
    val gpsStatus: String = "GPS not started",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsAccuracyM: Float? = null,
    val gpsAltitudeM: Double? = null,
    val gpsSpeedMps: Float? = null,
    val gpsBearingDeg: Float? = null,
    val tripDistanceM: Double = 0.0,
    val tripActive: Boolean = false,
    val magWave: List<Float> = emptyList(),
    val pressureWave: List<Float> = emptyList(),
    val accelWave: List<Float> = emptyList(),
    val gyroWave: List<Float> = emptyList(),
    val lightWave: List<Float> = emptyList(),
    val speedWave: List<Float> = emptyList(),
    val temperatureWave: List<Float> = emptyList(),
    val sensors: List<SensorInfo> = emptyList()
) {
    val rmssdMs: Float?
        get() = SensorMath.rmssdMs(ibiMs)

    val totalAccelerationG: Float
        get() = SensorMath.magnitude3(ax, ay, az) / 9.80665f

    val linearAccelerationMagnitude: Float
        get() = SensorMath.magnitude3(linearX, linearY, linearZ)

    val angularSpeedMagnitude: Float
        get() = SensorMath.magnitude3(gyroX, gyroY, gyroZ)
}
