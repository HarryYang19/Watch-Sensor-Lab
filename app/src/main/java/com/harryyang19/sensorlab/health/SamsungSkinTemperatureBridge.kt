package com.harryyang19.sensorlab.health

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.lang.reflect.Proxy

/** Optional Samsung Health Sensor SDK bridge for Watch5+ skin-surface and contact/object temperature. */
class SamsungSkinTemperatureBridge(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onMeasurement: (objectC: Float?, ambientC: Float?, status: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var service: Any? = null
    private var tracker: Any? = null
    private var trackerListener: Any? = null
    private var connectionListener: Any? = null
    private var connected = false
    private var measurementRequested = false
    private var continuousRequested = false
    private var timeout: Runnable? = null

    /** One-shot reading: OBJECT_TEMPERATURE + AMBIENT_TEMPERATURE, capped at 30 seconds. */
    fun measure() {
        if (measurementRequested) {
            postStatus("Measurement already in progress")
            return
        }
        if (continuousRequested) stop()
        measurementRequested = true
        ensureConnected()
    }

    /** Continuous skin-surface temperature trend while the app remains in the foreground. */
    fun startContinuous() {
        if (continuousRequested) {
            postStatus("Skin-temperature tracking is already active")
            return
        }
        if (measurementRequested) stop()
        continuousRequested = true
        ensureConnected()
    }

    private fun ensureConnected() {
        if (connected && service != null) {
            when {
                continuousRequested -> startContinuousTracker()
                measurementRequested -> startOnDemandTracker()
            }
            return
        }
        try {
            val connectionClass = Class.forName(
                "com.samsung.android.service.health.tracking.ConnectionListener"
            )
            val serviceClass = Class.forName(
                "com.samsung.android.service.health.tracking.HealthTrackingService"
            )
            connectionListener = Proxy.newProxyInstance(
                connectionClass.classLoader,
                arrayOf(connectionClass)
            ) { _, method, _ ->
                when (method.name) {
                    "onConnectionSuccess" -> mainHandler.post {
                        connected = true
                        when {
                            continuousRequested -> startContinuousTracker()
                            measurementRequested -> startOnDemandTracker()
                        }
                    }
                    "onConnectionFailed" -> mainHandler.post {
                        connected = false
                        measurementRequested = false
                        continuousRequested = false
                        postStatus("Samsung Health Sensor Service connection failed")
                    }
                    "onConnectionEnded" -> mainHandler.post {
                        connected = false
                        measurementRequested = false
                        continuousRequested = false
                        stopTracker()
                        postStatus("Samsung Health Sensor Service disconnected")
                    }
                }
                null
            }
            service = serviceClass
                .getConstructor(connectionClass, Context::class.java)
                .newInstance(connectionListener, appContext)
            service!!.javaClass.getMethod("connectService").invoke(service)
            postStatus("Connecting to Samsung Health Sensor Service…")
        } catch (_: ClassNotFoundException) {
            measurementRequested = false
            continuousRequested = false
            postStatus("SDK AAR missing · see docs/SAMSUNG_HEALTH_SENSOR_SDK.md")
        } catch (error: Throwable) {
            measurementRequested = false
            continuousRequested = false
            postStatus("SDK connection error: ${rootMessage(error)}")
        }
    }

    private fun supportedTracker(name: String): Any {
        val typeClass = Class.forName(
            "com.samsung.android.service.health.tracking.data.HealthTrackerType"
        )
        val trackerType = typeClass.enumConstants.firstOrNull {
            (it as? Enum<*>)?.name == name
        } ?: throw IllegalStateException("$name tracker type is missing")
        val capability = service!!.javaClass.getMethod("getTrackingCapability").invoke(service)
        val supported = capability.javaClass.getMethod("getSupportHealthTrackerTypes").invoke(capability)
        if (supported !is Collection<*> || !supported.contains(trackerType)) {
            throw IllegalStateException("$name is not available on this watch / Health Sensor Service")
        }
        return trackerType
    }

    private fun createTracker(type: Any): Any {
        val method = service!!.javaClass.methods.first {
            it.name == "getHealthTracker" && it.parameterTypes.size == 1
        }
        return method.invoke(service, type)
    }

    private fun startOnDemandTracker() {
        try {
            val type = supportedTracker("SKIN_TEMPERATURE_ON_DEMAND")
            tracker = createTracker(type)
            installListener(continuous = false)
            postStatus("Measuring contact / object temperature…")
            timeout = Runnable {
                if (measurementRequested) {
                    measurementRequested = false
                    stopTracker()
                    postStatus("Temperature measurement timed out · retry with the sensor in contact")
                }
            }.also { mainHandler.postDelayed(it, 30_000L) }
        } catch (error: Throwable) {
            measurementRequested = false
            stopTracker()
            postStatus("Temperature tracker unavailable: ${rootMessage(error)}")
        }
    }

    private fun startContinuousTracker() {
        try {
            val type = supportedTracker("SKIN_TEMPERATURE_CONTINUOUS")
            tracker = createTracker(type)
            installListener(continuous = true)
            postStatus("Continuous skin-surface temperature tracking active")
        } catch (error: Throwable) {
            continuousRequested = false
            stopTracker()
            postStatus("Continuous temperature tracker unavailable: ${rootMessage(error)}")
        }
    }

    private fun installListener(continuous: Boolean) {
        val listenerClass = Class.forName(
            "com.samsung.android.service.health.tracking.HealthTracker\$TrackerEventListener"
        )
        trackerListener = Proxy.newProxyInstance(
            listenerClass.classLoader,
            arrayOf(listenerClass)
        ) { _, method, args ->
            when (method.name) {
                "onDataReceived" -> {
                    @Suppress("UNCHECKED_CAST")
                    val points = args?.firstOrNull() as? List<Any>
                    if (!points.isNullOrEmpty()) {
                        mainHandler.post {
                            if (continuous) points.forEach(::readContinuousPoint)
                            else readOnDemandPoint(points.first())
                        }
                    }
                }
                "onError" -> mainHandler.post {
                    if (continuous) continuousRequested = false else measurementRequested = false
                    stopTracker()
                    postStatus("Temperature tracker error · check SDK access and sensor contact")
                }
            }
            null
        }
        tracker!!.javaClass.methods.first {
            it.name == "setEventListener" && it.parameterTypes.size == 1
        }.invoke(tracker, trackerListener)
    }

    private fun readOnDemandPoint(point: Any) {
        val result = readTemperatureValues(point)
        measurementRequested = false
        stopTracker()
        if (result != null) {
            onMeasurement(result.first, result.second, "Valid contact-temperature reading")
            postStatus("Measurement complete")
        } else {
            onMeasurement(null, null, "Invalid measurement · ensure the sensor is in contact")
            postStatus("Invalid measurement · ensure the sensor is in contact")
        }
    }

    private fun readContinuousPoint(point: Any) {
        val result = readTemperatureValues(point)
        if (result != null) {
            onMeasurement(result.first, result.second, "Continuous skin-surface temperature sample")
        } else {
            postStatus("Skin-temperature sample unavailable · keep the watch fitted correctly")
        }
    }

    private fun readTemperatureValues(point: Any): Pair<Float, Float?>? {
        return try {
            val keysClass = Class.forName(
                "com.samsung.android.service.health.tracking.data.ValueKey\$SkinTemperatureSet"
            )
            val statusKey = keysClass.getField("STATUS").get(null)
            val objectKey = keysClass.getField("OBJECT_TEMPERATURE").get(null)
            val ambientKey = keysClass.getField("AMBIENT_TEMPERATURE").get(null)
            val getter = point.javaClass.methods.first {
                it.name == "getValue" && it.parameterTypes.size == 1
            }
            val status = (getter.invoke(point, statusKey) as? Number)?.toInt()
            val objectC = (getter.invoke(point, objectKey) as? Number)?.toFloat()
            val ambientC = (getter.invoke(point, ambientKey) as? Number)?.toFloat()
            if (status == 0 && objectC != null && objectC.isFinite()) {
                objectC to ambientC?.takeIf { it.isFinite() }
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    fun stop() {
        val wasActive = measurementRequested || continuousRequested || tracker != null
        measurementRequested = false
        continuousRequested = false
        stopTracker()
        if (wasActive) postStatus("Temperature tracking stopped")
    }

    private fun stopTracker() {
        timeout?.let { mainHandler.removeCallbacks(it) }
        timeout = null
        try {
            tracker?.javaClass?.getMethod("unsetEventListener")?.invoke(tracker)
        } catch (_: Throwable) {
            // Ignore cleanup failures after stopping a one-shot or continuous tracker.
        }
        tracker = null
        trackerListener = null
    }

    fun close() {
        stop()
        try {
            service?.javaClass?.getMethod("disconnectService")?.invoke(service)
        } catch (_: Throwable) {
            // Service may already be disconnected.
        }
        service = null
        connectionListener = null
        connected = false
    }

    private fun postStatus(value: String) = mainHandler.post { onStatus(value) }

    private fun rootMessage(error: Throwable): String =
        (error.cause?.message ?: error.message ?: error.javaClass.simpleName).take(90)
}
