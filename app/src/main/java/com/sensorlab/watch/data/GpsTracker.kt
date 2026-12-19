package com.sensorlab.watch.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Platform LocationManager tracker; no Google Play services dependency. */
class GpsTracker(context: Context) {

    data class State(
        val hasFix: Boolean = false,
        val speedKmh: Float = 0f,
        val maxKmh: Float = 0f,
        val avgKmh: Float = 0f,
        val distanceM: Float = 0f,
        val altitudeM: Double? = null,
        val accuracyM: Float? = null,
        val bearingDeg: Float? = null,
        val satsUsed: Int = 0,
        val satsTotal: Int = 0,
        val speedSamples: List<Sample> = emptyList(),
        val lastFixElapsed: Long = 0L,
    )

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var worker: HandlerThread? = null
    private var callbackHandler: Handler? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var lastLocation: Location? = null
    private var movingTimeMs = 0L
    private var lastUpdateElapsed = 0L
    private val speedBuffer = ArrayDeque<Sample>()
    @Volatile private var running = false
    private var gnssRegistered = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            val previous = lastLocation
            var distance = _state.value.distanceM
            var maxKmh = _state.value.maxKmh

            val dtSeconds = if (previous != null) {
                val elapsedDelta = location.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
                if (elapsedDelta > 0L) elapsedDelta / 1_000_000_000f
                else (location.time - previous.time) / 1000f
            } else 0f

            val currentAccuracyOk = !location.hasAccuracy() || location.accuracy <= 30f
            val previousAccuracyOk = previous == null ||
                (previous.hasAccuracy() && previous.accuracy <= 50f)
            val speedMs = when {
                location.hasSpeed() && currentAccuracyOk -> location.speed
                previous != null && dtSeconds > 0.2f && location.hasAccuracy() &&
                    location.accuracy <= 50f && previousAccuracyOk ->
                    previous.distanceTo(location) / dtSeconds
                else -> 0f
            }.coerceAtLeast(0f)

            if (previous != null && location.hasAccuracy() && previous.hasAccuracy() &&
                location.accuracy <= 50f && previous.accuracy <= 50f) {
                val segmentMeters = previous.distanceTo(location)
                // Do not accumulate small stationary GPS drift.
                if (segmentMeters > 1.5f || speedMs > 0.7f) distance += segmentMeters
            }

            if (lastUpdateElapsed > 0L && speedMs > 0.5f) {
                movingTimeMs += (now - lastUpdateElapsed).coerceAtMost(5_000L)
            }
            lastUpdateElapsed = now

            val kmh = speedMs * 3.6f
            if (kmh > maxKmh) maxKmh = kmh
            val average = if (movingTimeMs > 3_000L) {
                distance / (movingTimeMs / 1_000f) * 3.6f
            } else 0f

            speedBuffer.addLast(Sample(now, floatArrayOf(kmh)))
            while (speedBuffer.size > 120) speedBuffer.removeFirst()

            lastLocation = Location(location)
            _state.value = _state.value.copy(
                hasFix = true,
                speedKmh = kmh,
                maxKmh = maxKmh,
                avgKmh = average,
                distanceM = distance,
                altitudeM = if (location.hasAltitude()) location.altitude else null,
                accuracyM = location.accuracy,
                bearingDeg = if (location.hasBearing()) location.bearing else null,
                speedSamples = speedBuffer.toList(),
                lastFixElapsed = now,
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) {
            if (running) _state.value = _state.value.copy(hasFix = false)
        }
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            if (!running) return
            var used = 0
            for (index in 0 until status.satelliteCount) {
                if (status.usedInFix(index)) used++
            }
            _state.value = _state.value.copy(
                satsUsed = used,
                satsTotal = status.satelliteCount,
            )
        }
    }

    private fun ensureCallbackHandler(): Handler {
        callbackHandler?.let { return it }
        val thread = HandlerThread("SensorLab-location").apply { start() }
        worker = thread
        return Handler(thread.looper).also { callbackHandler = it }
    }

    /** Caller must hold ACCESS_FINE_LOCATION. Safe to call repeatedly. */
    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        if (!locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)) return false
        return try {
            val handler = ensureCallbackHandler()
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1_000L,
                0f,
                locationListener,
                handler.looper,
            )
            gnssRegistered = try {
                locationManager.registerGnssStatusCallback(gnssCallback, handler)
            } catch (_: RuntimeException) {
                false
            }
            running = true
            true
        } catch (_: SecurityException) {
            releaseCallbackThread()
            false
        } catch (_: IllegalArgumentException) {
            releaseCallbackThread()
            false
        }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        try {
            locationManager.removeUpdates(locationListener)
        } catch (_: RuntimeException) {
            // The location permission/provider may have changed while the app was paused.
        }
        if (gnssRegistered) {
            try {
                locationManager.unregisterGnssStatusCallback(gnssCallback)
            } catch (_: RuntimeException) {
                // The platform may already have dropped the callback.
            }
            gnssRegistered = false
        }
        lastLocation = null
        lastUpdateElapsed = 0L
        releaseCallbackThread()
        _state.value = _state.value.copy(
            hasFix = false,
            altitudeM = null,
            accuracyM = null,
            bearingDeg = null,
        )
    }

    private fun releaseCallbackThread() {
        worker?.quitSafely()
        worker = null
        callbackHandler = null
    }

    fun resetTrip() {
        // Serialize reset with location callbacks when tracking is active.
        val reset = {
            lastLocation = null
            movingTimeMs = 0L
            lastUpdateElapsed = 0L
            speedBuffer.clear()
            _state.value = _state.value.copy(
                speedKmh = 0f,
                maxKmh = 0f,
                avgKmh = 0f,
                distanceM = 0f,
                speedSamples = emptyList(),
            )
        }
        val handler = callbackHandler
        if (running && handler != null) handler.post { reset() } else reset()
    }
}
