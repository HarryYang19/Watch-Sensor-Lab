package com.sensorlab.watch.ui.screens

import android.content.pm.PackageManager
import android.hardware.Sensor
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.sensorlab.watch.data.hasSensor
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.components.StatusDot
import com.sensorlab.watch.ui.theme.OnSurfaceDim

private data class Tool(
    val route: String,
    val title: String,
    val subtitle: String,
    val available: Boolean,
)

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val tools = remember(context) {
        val hasGps = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
        val hasCompass = context.hasSensor(Sensor.TYPE_ROTATION_VECTOR) ||
            (context.hasSensor(Sensor.TYPE_MAGNETIC_FIELD) && context.hasSensor(Sensor.TYPE_ACCELEROMETER))
        listOf(
            Tool("compass", "Compass", "Heading & orientation", hasCompass),
            Tool("magnet", "Magnetic Field", "Field strength · metal finder", context.hasSensor(Sensor.TYPE_MAGNETIC_FIELD)),
            Tool("baro", "Alti-Barometer", "Altitude · pressure trend", context.hasSensor(Sensor.TYPE_PRESSURE)),
            Tool(
                "temp", "Temperature", "Ambient temp · wear state",
                context.hasSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) ||
                    context.hasSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT),
            ),
            Tool("motion", "Motion Lab", "G-force · tilt · steps · shake", context.hasSensor(Sensor.TYPE_ACCELEROMETER)),
            Tool("heart", "Heart Rate", "Live BPM waveform", context.hasSensor(Sensor.TYPE_HEART_RATE)),
            Tool("light", "Light Meter", "Lux · scene · photo EV", context.hasSensor(Sensor.TYPE_LIGHT)),
            Tool("gps", "GPS Speed", "Speed · pace · distance", hasGps),
            Tool("inventory", "Sensor Inventory", "All Android-visible sensors", true),
        )
    }

    LabScreen(title = "Sensor Lab") {
        item {
            Text(
                text = "Live tools for every sensor on your watch",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
        item { SectionLabel("Tools") }
        items(tools.size) { index ->
            val tool = tools[index]
            Chip(
                onClick = { onOpen(tool.route) },
                modifier = Modifier.fillMaxWidth(),
                colors = ChipDefaults.secondaryChipColors(),
                icon = { StatusDot(available = tool.available) },
                label = { Text(tool.title, fontSize = 17.sp, maxLines = 1) },
                secondaryLabel = {
                    Text(tool.subtitle, fontSize = 14.sp, maxLines = 2, color = OnSurfaceDim)
                },
            )
        }
        item {
            Text(
                text = "Green dot = sensor available on this model. Tools adapt automatically to other watches.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}
