package com.sensorlab.watch.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.max
import kotlin.math.sqrt

/** One timestamped sensor sample. [t] is elapsedRealtime millis. */
data class Sample(val t: Long, val v: FloatArray) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

/** A single shared callback thread keeps sensor work off the UI thread without
 * creating one HandlerThread per sensor. */
private object SensorCallbackThread {
    @Volatile private var thread: HandlerThread? = null
    @Volatile private var callbackHandler: Handler? = null

    fun handler(): Handler {
        callbackHandler?.let { return it }
        return synchronized(this) {
            callbackHandler ?: run {
                val worker = HandlerThread("SensorLab-sensors")
                worker.start()
                thread = worker
                Handler(worker.looper).also { callbackHandler = it }
            }
        }
    }
}

/**
 * A live stream from one Android sensor.
 *
 * Raw events are copied into a bounded history on a shared background thread.
 * Compose is notified only at [minEmitIntervalMs] intervals. The UI receives a
 * compact, evenly-sampled chart snapshot rather than a copy of the full raw
 * buffer, which is especially important for the 30-minute barometer history.
 */
class SensorFeed(
    private val sensorManager: SensorManager,
    val sensor: Sensor,
    private val samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_NORMAL,
    private val bufferCapacity: Int = 240,
    private val minEmitIntervalMs: Long = 250L,
    private val chartSampleLimit: Int = 240,
    private val maxHistoryAgeMs: Long? = null,
) {
    data class State(
        val values: FloatArray? = null,
        val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
        val timestampNs: Long = 0L,
        /** Downsampled chart history, never larger than chartSampleLimit. */
        val samples: List<Sample> = emptyList(),
        /** Oldest retained raw sample, useful for session-relative readings. */
        val oldestSample: Sample? = null,
        /** First retained sample within the last ten minutes (or oldest). */
        val tenMinuteReferenceSample: Sample? = null,
        val eventCount: Long = 0L,
        /** Peak and minimum magnitude of the first three channels since the last UI emission. */
        val peakVectorMagnitude: Float? = null,
        val minVectorMagnitude: Float? = null,
        val registered: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val lock = Any()
    private val buffer = ArrayDeque<Sample>()
    private var latestValues: FloatArray? = null
    private var lastAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE
    private var lastTimestampNs = 0L
    private var lastEmitElapsed = 0L
    private var events = 0L
    private var intervalPeakVectorMagnitude: Float? = null
    private var intervalMinVectorMagnitude: Float? = null
    @Volatile private var running = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            val valuesCopy = event.values.copyOf()
            val shouldEmit: Boolean
            synchronized(lock) {
                latestValues = valuesCopy
                lastAccuracy = event.accuracy
                lastTimestampNs = event.timestamp
                events++
                if (valuesCopy.size >= 3) {
                    val x = valuesCopy[0]
                    val y = valuesCopy[1]
                    val z = valuesCopy[2]
                    val vectorMagnitude = sqrt(x * x + y * y + z * z)
                    if (vectorMagnitude.isFinite()) {
                        intervalPeakVectorMagnitude = max(
                            intervalPeakVectorMagnitude ?: vectorMagnitude,
                            vectorMagnitude,
                        )
                        intervalMinVectorMagnitude = minOf(
                            intervalMinVectorMagnitude ?: vectorMagnitude,
                            vectorMagnitude,
                        )
                    }
                }
                buffer.addLast(Sample(now, valuesCopy))
                maxHistoryAgeMs?.let { maxAge ->
                    val cutoff = now - maxAge
                    while (buffer.size > 1 && buffer.first().t < cutoff) buffer.removeFirst()
                }
                while (buffer.size > bufferCapacity.coerceAtLeast(2)) buffer.removeFirst()
                shouldEmit = lastEmitElapsed == 0L || now - lastEmitElapsed >= minEmitIntervalMs
                if (shouldEmit) lastEmitElapsed = now
            }
            if (shouldEmit) emit(now)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            synchronized(lock) { lastAccuracy = accuracy }
            emit(now)
        }
    }

    private fun emit(now: Long) {
        val next = synchronized(lock) {
            val count = buffer.size
            val targetCount = minOf(count, chartSampleLimit.coerceAtLeast(2))
            val plot = ArrayList<Sample>(targetCount)
            var oldest: Sample? = null
            var reference: Sample? = null
            val referenceTime = now - 10 * 60 * 1000L
            var nextTarget = 0

            buffer.forEachIndexed { index, sample ->
                if (index == 0) oldest = sample
                if (reference == null && sample.t >= referenceTime) reference = sample
                if (nextTarget < targetCount) {
                    val targetIndex = if (targetCount <= 1) 0 else {
                        ((nextTarget.toLong() * (count - 1) + (targetCount - 1) / 2) /
                            (targetCount - 1)).toInt()
                    }
                    if (index == targetIndex) {
                        plot.add(sample)
                        nextTarget++
                    }
                }
            }

            val peakVectorMagnitude = intervalPeakVectorMagnitude
            val minVectorMagnitude = intervalMinVectorMagnitude
            intervalPeakVectorMagnitude = null
            intervalMinVectorMagnitude = null
            State(
                values = latestValues?.copyOf(),
                accuracy = lastAccuracy,
                timestampNs = lastTimestampNs,
                samples = plot,
                oldestSample = oldest,
                tenMinuteReferenceSample = reference ?: oldest,
                eventCount = events,
                peakVectorMagnitude = peakVectorMagnitude,
                minVectorMagnitude = minVectorMagnitude,
                registered = running,
            )
        }
        _state.value = next
    }

    /** Returns true when the listener is registered. Safe to call repeatedly. */
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        synchronized(lock) {
            buffer.clear()
            latestValues = null
            lastAccuracy = SensorManager.SENSOR_STATUS_UNRELIABLE
            lastTimestampNs = 0L
            lastEmitElapsed = 0L
            intervalPeakVectorMagnitude = null
            intervalMinVectorMagnitude = null
        }
        val retainedEventCount = synchronized(lock) { events }
        _state.value = State(eventCount = retainedEventCount)
        val ok = try {
            sensorManager.registerListener(
                listener,
                sensor,
                samplingPeriodUs,
                SensorCallbackThread.handler(),
            )
        } catch (_: RuntimeException) {
            false
        }
        running = ok
        _state.value = _state.value.copy(registered = ok)
        return ok
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(listener, sensor)
        _state.value = _state.value.copy(registered = false)
    }
}

/** Convenience accessor for the system SensorManager. */
fun Context.sensorManager(): SensorManager =
    getSystemService(Context.SENSOR_SERVICE) as SensorManager

/** True when the watch actually exposes a sensor of [type] to apps. */
fun Context.hasSensor(type: Int): Boolean =
    sensorManager().getDefaultSensor(type) != null

/**
 * Remembers a SensorFeed and ties it to the visible lifecycle of this
 * navigation destination. A destination kept on the back stack is therefore
 * stopped while another tool is in the foreground. Set [enabled] to false
 * when a runtime permission is not granted; the composable call itself stays
 * unconditional, avoiding dynamic Compose slot changes.
 */
@Composable
fun rememberSensorFeed(
    type: Int,
    samplingPeriodUs: Int = SensorManager.SENSOR_DELAY_NORMAL,
    bufferCapacity: Int = 240,
    minEmitIntervalMs: Long = 250L,
    chartSampleLimit: Int = 240,
    sensorId: Int? = null,
    maxHistoryAgeMs: Long? = null,
    enabled: Boolean = true,
): SensorFeed? {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val feed = remember(
        type, samplingPeriodUs, bufferCapacity, minEmitIntervalMs, chartSampleLimit, sensorId, maxHistoryAgeMs,
    ) {
        val manager = context.sensorManager()
        val sensor = if (sensorId == null) {
            manager.getDefaultSensor(type)
        } else {
            manager.getSensorList(type).firstOrNull { it.id == sensorId }
        }
        sensor?.let {
            SensorFeed(
                manager, it, samplingPeriodUs, bufferCapacity, minEmitIntervalMs, chartSampleLimit,
                maxHistoryAgeMs,
            )
        }
    }

    DisposableEffect(feed, lifecycleOwner, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (enabled) feed?.start()
                Lifecycle.Event.ON_PAUSE -> feed?.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (enabled && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            feed?.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            feed?.stop()
        }
    }
    return feed
}
