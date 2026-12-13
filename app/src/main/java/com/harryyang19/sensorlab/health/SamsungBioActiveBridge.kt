package com.harryyang19.sensorlab.health

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.lang.reflect.Proxy
import java.util.Collections

/**
 * Optional reflection bridge for Samsung Health Sensor SDK.
 * The app compiles without Samsung's proprietary AAR; add the official AAR locally to enable it.
 */
class SamsungBioActiveBridge(
    context: Context,
    private val onStatus: (String) -> Unit,
    private val onHeartRate: (Float?) -> Unit,
    private val onIbiSamples: (List<Int>) -> Unit,
    private val onSpO2: (Float?, String) -> Unit,
    private val onCapabilities: (List<String>) -> Unit,
    private val onPpgSample: (Float) -> Unit,
    private val onPpgStatus: (String) -> Unit,
    private val onEcgSamples: (List<Float>) -> Unit,
    private val onEcgStatus: (String) -> Unit,
    private val onBiaResult: (Float?, Float?, Float?, Float?, String) -> Unit
) {
    private enum class Mode { HEART_RATE, SPO2, PPG, ECG, BIA }

    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var service: Any? = null
    private var tracker: Any? = null
    private var listener: Any? = null
    private var connected = false
    private var pendingMode: Mode? = null
    private var pendingProfile: BiaProfile? = null
    private var activeMode: Mode? = null
    private var timeout: Runnable? = null
    private var ecgHasValidSamples = false

    fun startHeartRate() = connectAndStart(Mode.HEART_RATE)
    fun measureSpO2() = connectAndStart(Mode.SPO2)
    fun startPpg() = connectAndStart(Mode.PPG)
    fun measureEcg() {
        ecgHasValidSamples = false
        connectAndStart(Mode.ECG)
    }

    fun measureBia(heightCm: Float, weightKg: Float, age: Int, gender: Int) {
        val profileIsValid = heightCm in 20f..300f && weightKg in 2f..500f && age in 0..200 && gender in 0..1
        if (!profileIsValid) {
            onBiaResult(null, null, null, null, "Invalid profile · check height, weight, age and sex")
            return
        }
        connectAndStart(Mode.BIA, BiaProfile(heightCm, weightKg, age, gender))
    }

    private data class BiaProfile(val heightCm: Float, val weightKg: Float, val age: Int, val gender: Int)

    private fun connectAndStart(mode: Mode, profile: BiaProfile? = null) {
        stopActive()
        pendingMode = mode
        pendingProfile = profile
        if (connected && service != null) {
            startTracker(mode, profile)
            return
        }
        try {
            val connectionClass = Class.forName("com.samsung.android.service.health.tracking.ConnectionListener")
            val serviceClass = Class.forName("com.samsung.android.service.health.tracking.HealthTrackingService")
            val connection = Proxy.newProxyInstance(
                connectionClass.classLoader,
                arrayOf(connectionClass)
            ) { _, method, _ ->
                when (method.name) {
                    "onConnectionSuccess" -> handler.post {
                        connected = true
                        publishCapabilities()
                        pendingMode?.let { startTracker(it, pendingProfile) }
                    }
                    "onConnectionFailed" -> handler.post {
                        connected = false
                        pendingMode = null
                        onStatus("Samsung Health Sensor Service connection failed")
                        onSpO2(null, "Service connection failed")
                        onPpgStatus("PPG service connection failed")
                        onEcgStatus("ECG service connection failed")
                        onBiaResult(null, null, null, null, "BIA service connection failed")
                    }
                    "onConnectionEnded" -> handler.post {
                        connected = false
                        activeMode = null
                        pendingMode = null
                        onStatus("Samsung Health Sensor Service disconnected")
                    }
                }
                null
            }
            service = serviceClass.getConstructor(connectionClass, Context::class.java)
                .newInstance(connection, appContext)
            service!!.javaClass.getMethod("connectService").invoke(service)
            onStatus("Connecting to Samsung Health Sensor Service…")
        } catch (_: ClassNotFoundException) {
            pendingMode = null
            sdkMissing()
        } catch (error: Throwable) {
            pendingMode = null
            onStatus("BioActive SDK error: ${message(error)}")
        }
    }

    private fun publishCapabilities() {
        try {
            val capability = service!!.javaClass.getMethod("getTrackingCapability").invoke(service)
            val supported = capability.javaClass.getMethod("getSupportHealthTrackerTypes").invoke(capability)
            val names = (supported as? Collection<*>)
                ?.mapNotNull { (it as? Enum<*>)?.name }
                ?.sorted()
                .orEmpty()
            onCapabilities(names)
        } catch (_: Throwable) {
            onCapabilities(emptyList())
        }
    }

    private fun startTracker(mode: Mode, profile: BiaProfile? = null) {
        try {
            val trackerName = when (mode) {
                Mode.HEART_RATE -> "HEART_RATE_CONTINUOUS"
                Mode.SPO2 -> "SPO2_ON_DEMAND"
                Mode.PPG -> "PPG_CONTINUOUS"
                Mode.ECG -> "ECG_ON_DEMAND"
                Mode.BIA -> "BIA_ON_DEMAND"
            }
            val typeClass = Class.forName("com.samsung.android.service.health.tracking.data.HealthTrackerType")
            val type = typeClass.enumConstants.firstOrNull { (it as? Enum<*>)?.name == trackerName }
                ?: throw IllegalStateException("$trackerName is not present in this SDK version")
            val capability = service!!.javaClass.getMethod("getTrackingCapability").invoke(service)
            val supported = capability.javaClass.getMethod("getSupportHealthTrackerTypes").invoke(capability)
            if (supported !is Collection<*> || !supported.contains(type)) {
                pendingMode = null
                val unavailable = "$trackerName is not supported on this watch / service"
                onStatus(unavailable)
                if (mode == Mode.SPO2) onSpO2(null, unavailable)
                if (mode == Mode.PPG) onPpgStatus(unavailable)
                if (mode == Mode.ECG) onEcgStatus(unavailable)
                if (mode == Mode.BIA) onBiaResult(null, null, null, null, unavailable)
                return
            }
            tracker = when (mode) {
                Mode.PPG -> createPpgTracker(type)
                Mode.BIA -> createBiaTracker(type, profile ?: error("BIA profile required"))
                else -> {
                    val method = service!!.javaClass.methods.first {
                        it.name == "getHealthTracker" && it.parameterTypes.size == 1
                    }
                    method.invoke(service, type)
                }
            }
            activeMode = mode
            pendingMode = null
            pendingProfile = null
            val listenerClass = Class.forName(
                "com.samsung.android.service.health.tracking.HealthTracker\$TrackerEventListener"
            )
            listener = Proxy.newProxyInstance(listenerClass.classLoader, arrayOf(listenerClass)) { _, method, args ->
                when (method.name) {
                    "onDataReceived" -> {
                        @Suppress("UNCHECKED_CAST")
                        val points = args?.firstOrNull() as? List<Any>
                        if (!points.isNullOrEmpty()) handler.post { process(mode, points) }
                    }
                    "onError" -> handler.post {
                        stopActive()
                        val errorStatus = "$trackerName tracker error"
                        onStatus(errorStatus)
                        if (mode == Mode.SPO2) onSpO2(null, errorStatus)
                        if (mode == Mode.PPG) onPpgStatus(errorStatus)
                        if (mode == Mode.ECG) onEcgStatus(errorStatus)
                        if (mode == Mode.BIA) onBiaResult(null, null, null, null, errorStatus)
                    }
                }
                null
            }
            tracker!!.javaClass.methods.first {
                it.name == "setEventListener" && it.parameterTypes.size == 1
            }.invoke(tracker, listener)

            when (mode) {
                Mode.HEART_RATE -> onStatus("Heart-rate tracking active · tap Stop to end")
                Mode.PPG -> {
                    onPpgStatus("PPG Green stream active · raw optical waveform")
                    onStatus("PPG tracking active · tap Stop to end")
                }
                Mode.SPO2 -> {
                    onStatus("Measuring SpO₂ · keep still and wear the watch snugly")
                    scheduleTimeout(mode)
                }
                Mode.ECG -> {
                    onEcgStatus("ECG active · keep the watch snug and touch the Home key")
                    onStatus("ECG measurement · hold still for up to 30 seconds")
                    scheduleTimeout(mode)
                }
                Mode.BIA -> {
                    onBiaResult(null, null, null, null, "BIA measurement started · follow the on-screen posture guide")
                    onStatus("Body composition measurement · follow the electrode guide")
                    scheduleTimeout(mode)
                }
            }
        } catch (error: Throwable) {
            pendingMode = null
            stopActive()
            val errorText = "BioActive tracker unavailable: ${message(error)}"
            onStatus(errorText)
            if (mode == Mode.SPO2) onSpO2(null, errorText)
            if (mode == Mode.PPG) onPpgStatus(errorText)
            if (mode == Mode.ECG) onEcgStatus(errorText)
            if (mode == Mode.BIA) onBiaResult(null, null, null, null, errorText)
        }
    }

    private fun createPpgTracker(type: Any): Any {
        val ppgClass = Class.forName("com.samsung.android.service.health.tracking.data.PpgType")
        val green = ppgClass.enumConstants.firstOrNull { (it as? Enum<*>)?.name == "GREEN" }
            ?: throw IllegalStateException("PPG Green channel is unavailable")
        val getTracker = service!!.javaClass.methods.first {
            it.name == "getHealthTracker" && it.parameterTypes.size == 2 &&
                java.util.Set::class.java.isAssignableFrom(it.parameterTypes[1])
        }
        return getTracker.invoke(service, type, Collections.singleton(green))
    }

    private fun createBiaTracker(type: Any, profile: BiaProfile): Any {
        val builderClass = Class.forName(
            "com.samsung.android.service.health.tracking.data.TrackerUserProfile\$Builder"
        )
        val builder = builderClass.getConstructor().newInstance()
        builderClass.getMethod("setHeight", Float::class.javaPrimitiveType!!).invoke(builder, profile.heightCm)
        builderClass.getMethod("setWeight", Float::class.javaPrimitiveType!!).invoke(builder, profile.weightKg)
        builderClass.getMethod("setAge", Int::class.javaPrimitiveType!!).invoke(builder, profile.age)
        builderClass.getMethod("setGender", Int::class.javaPrimitiveType!!).invoke(builder, profile.gender)
        val userProfile = builderClass.getMethod("build").invoke(builder)
        val getTracker = service!!.javaClass.methods.first {
            it.name == "getHealthTracker" && it.parameterTypes.size == 2 &&
                it.parameterTypes[1].name.endsWith("TrackerUserProfile")
        }
        return getTracker.invoke(service, type, userProfile)
    }

    private fun scheduleTimeout(mode: Mode) {
        timeout = Runnable {
            if (activeMode == mode) {
                stopActive()
                when (mode) {
                    Mode.SPO2 -> onSpO2(null, "SpO₂ timed out after 30 seconds")
                    Mode.ECG -> onEcgStatus(if (ecgHasValidSamples) "ECG capture ended · raw trace ready" else "No valid ECG samples · check electrode contact")
                    Mode.BIA -> onBiaResult(null, null, null, null, "BIA timed out · retry and follow the electrode guide")
                    else -> Unit
                }
                onStatus("$mode measurement stopped")
            }
        }.also { handler.postDelayed(it, 30_000L) }
    }

    private fun process(mode: Mode, points: List<Any>) {
        try {
            val getter = points.first().javaClass.methods.first {
                it.name == "getValue" && it.parameterTypes.size == 1
            }
            when (mode) {
                Mode.HEART_RATE -> {
                    val keys = Class.forName("com.samsung.android.service.health.tracking.data.ValueKey\$HeartRateSet")
                    val value = (getter.invoke(points.first(), keys.getField("HEART_RATE").get(null)) as? Number)?.toFloat()
                    val status = (getter.invoke(points.first(), keys.getField("HEART_RATE_STATUS").get(null)) as? Number)?.toInt()
                    if (status == 1 && value != null && value in 30f..240f) onHeartRate(value)
                    val ibiKey = keys.getField("IBI_LIST").get(null)
                    val ibiStatusKey = keys.getField("IBI_STATUS_LIST").get(null)
                    val intervals = getter.invoke(points.first(), ibiKey) as? List<*>
                    val statuses = getter.invoke(points.first(), ibiStatusKey) as? List<*>
                    if (intervals != null && statuses != null) {
                        val validIntervals = intervals.mapIndexedNotNull { index, item ->
                            val statusValue = (statuses.getOrNull(index) as? Number)?.toInt()
                            val interval = (item as? Number)?.toInt()
                            interval?.takeIf { statusValue == 0 && it in 300..2_000 }
                        }
                        if (validIntervals.isNotEmpty()) onIbiSamples(validIntervals)
                    }
                }
                Mode.SPO2 -> {
                    val keys = Class.forName("com.samsung.android.service.health.tracking.data.ValueKey\$SpO2Set")
                    val status = (getter.invoke(points.first(), keys.getField("STATUS").get(null)) as? Number)?.toInt()
                    if (status == 2) {
                        val value = (getter.invoke(points.first(), keys.getField("SPO2").get(null)) as? Number)?.toFloat()
                        stopActive()
                        onSpO2(value?.takeIf { it in 50f..100f }, "SpO₂ measurement complete")
                    } else if (status != null && status < 0) {
                        stopActive()
                        onSpO2(null, "SpO₂ failed · status $status; keep still and retry")
                    }
                }
                Mode.PPG -> {
                    val keys = Class.forName("com.samsung.android.service.health.tracking.data.ValueKey\$PpgSet")
                    val status = (getter.invoke(points.first(), keys.getField("GREEN_STATUS").get(null)) as? Number)?.toInt()
                    if (status == null || status == 0) {
                        points.forEach { point ->
                            val pointGetter = point.javaClass.methods.first {
                                it.name == "getValue" && it.parameterTypes.size == 1
                            }
                            val value = (pointGetter.invoke(point, keys.getField("PPG_GREEN").get(null)) as? Number)?.toFloat()
                            if (value != null && value.isFinite()) onPpgSample(value)
                        }
                    } else {
                        onPpgStatus("PPG temporarily unavailable · another optical measurement may be active")
                    }
                }
                Mode.ECG -> {
                    val keys = Class.forName("com.samsung.android.service.health.tracking.data.ValueKey\$EcgSet")
                    val leadOff = (getter.invoke(points.first(), keys.getField("LEAD_OFF").get(null)) as? Number)?.toInt()
                    if (leadOff != null && leadOff != 0) {
                        onEcgStatus("Electrode contact lost · touch the Home key with your index finger")
                        return
                    }
                    val key = keys.getField("ECG_MV").get(null)
                    val samples = points.mapNotNull { point ->
                        val pointGetter = point.javaClass.methods.first {
                            it.name == "getValue" && it.parameterTypes.size == 1
                        }
                        (pointGetter.invoke(point, key) as? Number)?.toFloat()?.takeIf { it.isFinite() }
                    }
                    if (samples.isNotEmpty()) {
                        ecgHasValidSamples = true
                        onEcgSamples(samples)
                    }
                }
                Mode.BIA -> {
                    val keys = Class.forName("com.samsung.android.service.health.tracking.data.ValueKey\$BiaSet")
                    val data = points.first()
                    val status = (getter.invoke(data, keys.getField("STATUS").get(null)) as? Number)?.toInt()
                    if (status == 0) {
                        fun read(field: String): Float? =
                            (getter.invoke(data, keys.getField(field).get(null)) as? Number)?.toFloat()
                                ?.takeIf { it.isFinite() }
                        stopActive()
                        onBiaResult(
                            read("BODY_FAT_RATIO"),
                            read("SKELETAL_MUSCLE_MASS"),
                            read("TOTAL_BODY_WATER"),
                            read("BASAL_METABOLIC_RATE"),
                            "BIA measurement complete"
                        )
                    } else if (status != null && status != 1) {
                        stopActive()
                        val reason = when (status) {
                            4, 7, 8, 9 -> "Electrode contact lost · follow the finger-position guide"
                            10 -> "Watch fit is loose · tighten the band and retry"
                            11 -> "Dry finger skin · moisten fingers slightly and retry"
                            13, 17, 18 -> "Unstable body impedance / profile · retry carefully"
                            else -> "BIA measurement status $status · retry"
                        }
                        onBiaResult(null, null, null, null, reason)
                    }
                }
            }
        } catch (error: Throwable) {
            val errorText = "Could not decode ${mode.name} data: ${message(error)}"
            onStatus(errorText)
            when (mode) {
                Mode.SPO2 -> { stopActive(); onSpO2(null, errorText) }
                Mode.PPG -> onPpgStatus(errorText)
                Mode.ECG -> onEcgStatus(errorText)
                Mode.BIA -> { stopActive(); onBiaResult(null, null, null, null, errorText) }
                Mode.HEART_RATE -> Unit
            }
        }
    }

    fun stopActive() {
        val stoppedMode = activeMode ?: pendingMode
        timeout?.let { handler.removeCallbacks(it) }
        timeout = null
        try {
            tracker?.javaClass?.getMethod("unsetEventListener")?.invoke(tracker)
        } catch (_: Throwable) {
            // Ignore tracker cleanup failures.
        }
        tracker = null
        listener = null
        activeMode = null
        pendingMode = null
        pendingProfile = null
        when (stoppedMode) {
            Mode.HEART_RATE -> onStatus("Heart-rate tracking stopped")
            Mode.SPO2 -> onSpO2(null, "SpO₂ measurement stopped")
            Mode.PPG -> onPpgStatus("PPG stopped")
            Mode.ECG -> onEcgStatus("ECG capture stopped")
            Mode.BIA -> onBiaResult(null, null, null, null, "BIA measurement stopped")
            null -> Unit
        }
    }

    fun close() {
        stopActive()
        try {
            service?.javaClass?.getMethod("disconnectService")?.invoke(service)
        } catch (_: Throwable) {
            // Service may already be disconnected.
        }
        service = null
        connected = false
        pendingProfile = null
    }

    private fun sdkMissing() {
        val text = "SDK AAR missing · see docs/SAMSUNG_HEALTH_SENSOR_SDK.md"
        onStatus(text)
        onSpO2(null, text)
        onPpgStatus(text)
        onEcgStatus(text)
        onBiaResult(null, null, null, null, text)
    }

    private fun message(error: Throwable): String =
        (error.cause?.message ?: error.message ?: error.javaClass.simpleName).take(100)
}
