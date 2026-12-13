package com.harryyang19.sensorlab

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.harryyang19.sensorlab.data.SensorRepository
import com.harryyang19.sensorlab.health.SamsungSkinTemperatureBridge
import com.harryyang19.sensorlab.health.SamsungBioActiveBridge
import com.harryyang19.sensorlab.ui.SensorLabApp

class MainActivity : ComponentActivity() {
    private lateinit var repository: SensorRepository
    private lateinit var temperatureBridge: SamsungSkinTemperatureBridge
    private lateinit var bioActiveBridge: SamsungBioActiveBridge

    private val sensorPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        repository.refreshProtectedSensors()
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) repository.startTrip() else repository.setGpsStatus("Precise location permission is required for GNSS speed")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = SensorRepository(this)
        temperatureBridge = SamsungSkinTemperatureBridge(
            context = this,
            onStatus = repository::setTemperatureSdkStatus,
            onMeasurement = repository::setTemperatureResult
        )
        bioActiveBridge = SamsungBioActiveBridge(
            context = this,
            onStatus = repository::setBioSensorStatus,
            onHeartRate = repository::setSdkHeartRate,
            onIbiSamples = repository::setIbiSamples,
            onSpO2 = repository::setSpO2,
            onCapabilities = repository::setSdkTrackers,
            onPpgSample = repository::setPpgSample,
            onPpgStatus = repository::setPpgStatus,
            onEcgSamples = repository::setEcgSamples,
            onEcgStatus = repository::setEcgStatus,
            onBiaResult = repository::setBiaResult
        )
        repository.startSensors()
        setContent {
            val snapshot by repository.snapshot.collectAsState()
            SensorLabApp(
                snapshot = snapshot,
                onAskSensorPermissions = ::requestSensorPermissions,
                onStartTrip = ::startTripWithPermission,
                onStopTrip = repository::stopTrip,
                onResetTrip = repository::resetTrip,
                onMeasureTemperature = ::measureTemperature,
                onStartTemperatureTracking = ::startTemperatureTracking,
                onStopTemperatureTracking = ::stopTemperatureTracking,
                onStartSdkHeartRate = ::startSdkHeartRate,
                onStopSdkHeartRate = ::stopSdkHeartRate,
                onMeasureSpO2 = ::measureSpO2,
                onStartPpg = ::startPpg,
                onStopPpg = ::stopPpg,
                onMeasureEcg = ::measureEcg,
                onMeasureBia = ::measureBia
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) {
            repository.startSensors()
            repository.resumeIfTripActive()
        }
    }

    override fun onPause() {
        if (::temperatureBridge.isInitialized) temperatureBridge.stop()
        if (::bioActiveBridge.isInitialized) bioActiveBridge.stopActive()
        if (::repository.isInitialized) {
            repository.setBioSensorStatus("Health tracking paused while app is in background")
            repository.setPpgStatus("PPG paused while app is in background")
            repository.pauseForBackground()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::temperatureBridge.isInitialized) temperatureBridge.close()
        if (::bioActiveBridge.isInitialized) bioActiveBridge.close()
        super.onDestroy()
    }

    private fun requestSensorPermissions() {
        val requested = arrayOf(
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.ACTIVITY_RECOGNITION
        )
        sensorPermissionLauncher.launch(requested)
    }

    private fun startTripWithPermission() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted) {
            repository.startTrip()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    private fun measureTemperature() {
        if (!hasBodySensorsPermission()) {
            requestSensorPermissions()
            repository.setTemperatureSdkStatus("Grant Body Sensors permission, then tap Measure again")
            return
        }
        bioActiveBridge.stopActive()
        temperatureBridge.measure()
    }

    private fun startTemperatureTracking() {
        if (!hasBodySensorsPermission()) {
            requestSensorPermissions()
            repository.setTemperatureSdkStatus("Grant Body Sensors permission, then tap Start again")
            return
        }
        bioActiveBridge.stopActive()
        temperatureBridge.startContinuous()
    }

    private fun stopTemperatureTracking() {
        temperatureBridge.stop()
        repository.setTemperatureSdkStatus("Temperature tracking stopped")
    }

    private fun hasBodySensorsPermission(): Boolean = ContextCompat.checkSelfPermission(
        this, Manifest.permission.BODY_SENSORS
    ) == PackageManager.PERMISSION_GRANTED

    private fun requireBodySensors(action: String, onGranted: () -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BODY_SENSORS) != PackageManager.PERMISSION_GRANTED) {
            requestSensorPermissions()
            repository.setBioSensorStatus("Grant Body Sensors permission, then tap $action again")
            return
        }
        onGranted()
    }

    private fun startSdkHeartRate() = requireBodySensors("Start HR") {
        temperatureBridge.stop()
        bioActiveBridge.startHeartRate()
    }

    private fun stopSdkHeartRate() {
        bioActiveBridge.stopActive()
        repository.setBioSensorStatus("BioActive tracking stopped")
    }

    private fun measureSpO2() = requireBodySensors("Measure SpO₂") {
        temperatureBridge.stop()
        bioActiveBridge.measureSpO2()
    }

    private fun startPpg() = requireBodySensors("Start PPG") {
        temperatureBridge.stop()
        bioActiveBridge.startPpg()
    }

    private fun stopPpg() {
        bioActiveBridge.stopActive()
        repository.setPpgStatus("PPG stopped")
        repository.setBioSensorStatus("BioActive tracking stopped")
    }

    private fun measureEcg() = requireBodySensors("Measure ECG") {
        temperatureBridge.stop()
        bioActiveBridge.measureEcg()
    }

    private fun measureBia(heightCm: Float, weightKg: Float, age: Int, gender: Int) = requireBodySensors("Measure BIA") {
        temperatureBridge.stop()
        bioActiveBridge.measureBia(heightCm, weightKg, age, gender)
    }
}
