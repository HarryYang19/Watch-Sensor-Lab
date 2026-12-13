package com.harryyang19.sensorlab

import com.harryyang19.sensorlab.data.SensorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SensorMathTest {
    @Test
    fun standardPressureMapsToZeroMetres() {
        assertEquals(0f, SensorMath.altitudeFromPressure(1_013.25f), 0.05f)
    }

    @Test
    fun lowerPressureProducesHigherEstimatedAltitude() {
        val seaLevel = SensorMath.altitudeFromPressure(1_013.25f)
        val highPoint = SensorMath.altitudeFromPressure(900f)
        assertEquals(true, highPoint > seaLevel)
    }

    @Test
    fun magneticVectorMagnitudeIsEuclideanNorm() {
        assertEquals(13f, SensorMath.magnitude3(3f, 4f, 12f), 0.0001f)
    }

    @Test
    fun gpsSpeedConvertsToKilometresPerHour() {
        assertEquals(18f, SensorMath.kmh(5f), 0.0001f)
    }

    @Test
    fun paceIsUnavailableForNearZeroSpeed() {
        assertNull(SensorMath.pacePerKmSeconds(0.1f))
    }

    @Test
    fun rmssdUsesSuccessiveBeatIntervalDifferences() {
        assertEquals(10f, SensorMath.rmssdMs(listOf(800, 810, 800, 810))!!, 0.001f)
    }

    @Test
    fun rmssdNeedsAtLeastThreeValidIntervals() {
        assertNull(SensorMath.rmssdMs(listOf(800, 810)))
        assertNull(SensorMath.rmssdMs(listOf(100, 2_500, 800)))
    }

    @Test
    fun invalidPressureReturnsNan() {
        assertEquals(true, SensorMath.altitudeFromPressure(0f).isNaN())
        assertEquals(true, SensorMath.altitudeFromPressure(Float.NaN).isNaN())
    }

    @Test
    fun compassBearingNormalizesAcrossNorth() {
        assertEquals("N", SensorMath.cardinal(359f))
        assertEquals("E", SensorMath.cardinal(90f))
        assertEquals("W", SensorMath.cardinal(-90f))
    }
}
