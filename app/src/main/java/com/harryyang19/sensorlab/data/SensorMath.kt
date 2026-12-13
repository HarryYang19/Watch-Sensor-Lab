package com.harryyang19.sensorlab.data

import kotlin.math.pow
import kotlin.math.sqrt

object SensorMath {
    /** Standard-atmosphere altitude estimate from station pressure (hPa). */
    fun altitudeFromPressure(pressureHpa: Float): Float {
        if (!pressureHpa.isFinite() || pressureHpa <= 0f) return Float.NaN
        return 44_330f * (1f - (pressureHpa / 1_013.25f).pow(0.1903f))
    }

    fun magnitude3(x: Float, y: Float, z: Float): Float =
        sqrt(x * x + y * y + z * z)

    fun kmh(metersPerSecond: Float): Float = metersPerSecond * 3.6f

    /**
     * Exploratory short-window RMSSD from valid inter-beat intervals (milliseconds).
     * This is not a clinical HRV assessment. At least three intervals are required.
     */
    fun rmssdMs(intervalsMs: List<Int>): Float? {
        val valid = intervalsMs.takeLast(20).filter { it in 300..2_000 }
        if (valid.size < 3) return null
        val squaredDifferences = valid.zipWithNext { a, b ->
            val difference = (b - a).toDouble()
            difference * difference
        }
        if (squaredDifferences.isEmpty()) return null
        return sqrt(squaredDifferences.average()).toFloat()
    }

    fun pacePerKmSeconds(metersPerSecond: Float): Int? {
        if (!metersPerSecond.isFinite() || metersPerSecond < 0.2f) return null
        return (1_000f / metersPerSecond).toInt()
    }

    fun cardinal(degrees: Float): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((degrees % 360f) + 360f) % 360f
        return dirs[((normalized + 22.5f) / 45f).toInt() % 8]
    }

    fun formatPace(totalSeconds: Int?): String {
        if (totalSeconds == null || totalSeconds <= 0 || totalSeconds > 3_600) return "—"
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }
}
