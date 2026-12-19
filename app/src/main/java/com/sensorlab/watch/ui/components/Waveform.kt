package com.sensorlab.watch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sensorlab.watch.data.Sample
import com.sensorlab.watch.ui.theme.SurfaceDark
import kotlin.math.max
import kotlin.math.min

/** Lightweight Canvas waveform for the already-bounded sensor history. */
@Composable
fun Waveform(
    samples: List<Sample>,
    modifier: Modifier = Modifier,
    color: Color,
    channel: Int = 0,
    heightDp: Int = 100,
    fixedMin: Float? = null,
    fixedMax: Float? = null,
    minSpan: Float = 0.5f,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(horizontal = 2.dp),
    ) {
        drawChartBackground()
        if (samples.size < 2) {
            drawBaseline(color)
            return@Canvas
        }

        // One pass for range and one compact array for path generation. The
        // feed caps chart snapshots, so this never walks the full raw history.
        val points = FloatArray(samples.size)
        var count = 0
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (sample in samples) {
            val value = sample.v.getOrNull(channel)?.takeIf { it.isFinite() } ?: continue
            points[count++] = value
            lo = min(lo, value)
            hi = max(hi, value)
        }
        if (count < 2) {
            drawBaseline(color)
            return@Canvas
        }
        if (fixedMin != null) lo = fixedMin
        if (fixedMax != null) hi = fixedMax
        val range = hi - lo
        if (range < minSpan) {
            val mid = (hi + lo) / 2f
            lo = mid - minSpan / 2f
            hi = mid + minSpan / 2f
        } else if (fixedMin == null || fixedMax == null) {
            val pad = range * 0.12f
            if (fixedMin == null) lo -= pad
            if (fixedMax == null) hi += pad
        }
        drawSeries(points, count, lo, hi, color, fill = true)
    }
}

/** Multi-series waveform (e.g. magnetometer X/Y/Z) sharing one Y scale. */
@Composable
fun MultiWaveform(
    samples: List<Sample>,
    channels: Int,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    heightDp: Int = 104,
    minSpan: Float = 5f,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(horizontal = 2.dp),
    ) {
        drawChartBackground()
        if (samples.size < 2 || channels < 1 || colors.isEmpty()) {
            drawBaseline(colors.firstOrNull() ?: Color.White)
            return@Canvas
        }

        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        val safeChannels = min(channels, 3)
        for (sample in samples) {
            for (channel in 0 until safeChannels) {
                val value = sample.v.getOrNull(channel)?.takeIf { it.isFinite() } ?: continue
                lo = min(lo, value)
                hi = max(hi, value)
            }
        }
        if (!lo.isFinite() || !hi.isFinite()) {
            drawBaseline(colors.first())
            return@Canvas
        }
        if (hi - lo < minSpan) {
            val mid = (hi + lo) / 2f
            lo = mid - minSpan / 2f
            hi = mid + minSpan / 2f
        } else {
            val pad = (hi - lo) * 0.12f
            lo -= pad
            hi += pad
        }

        if (lo < 0f && hi > 0f) {
            val y = size.height * (1f - (0f - lo) / (hi - lo))
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            )
        }
        for (channel in 0 until safeChannels) {
            val points = FloatArray(samples.size)
            var count = 0
            for (sample in samples) {
                val value = sample.v.getOrNull(channel)?.takeIf { it.isFinite() } ?: continue
                points[count++] = value
            }
            if (count >= 2) drawSeries(points, count, lo, hi, colors[channel % colors.size], fill = false)
        }
    }
}

private fun DrawScope.drawChartBackground() {
    drawRoundRect(
        color = SurfaceDark.copy(alpha = 0.55f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
    )
    val midY = size.height / 2f
    drawLine(
        color = Color.White.copy(alpha = 0.10f),
        start = Offset(0f, midY),
        end = Offset(size.width, midY),
        strokeWidth = 1f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
    )
}

private fun DrawScope.drawBaseline(color: Color) {
    drawLine(
        color = color.copy(alpha = 0.4f),
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 2f,
    )
}

private fun DrawScope.drawSeries(
    points: FloatArray,
    count: Int,
    lo: Float,
    hi: Float,
    color: Color,
    fill: Boolean,
) {
    if (count < 2 || hi <= lo) return
    val width = size.width
    val height = size.height
    val span = hi - lo
    fun x(index: Int) = width * index / (count - 1)
    fun y(value: Float) = height * (1f - (value - lo) / span)

    val line = Path().apply {
        moveTo(x(0), y(points[0]))
        for (index in 1 until count) lineTo(x(index), y(points[index]))
    }

    if (fill) {
        val area = Path().apply {
            addPath(line)
            lineTo(width, height)
            lineTo(0f, height)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)),
            ),
        )
    }
    drawPath(
        path = line,
        color = color,
        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawCircle(color = color, radius = 3.dp.toPx(), center = Offset(width, y(points[count - 1])))
}
