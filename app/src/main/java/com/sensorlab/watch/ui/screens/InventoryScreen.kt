package com.sensorlab.watch.ui.screens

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
import com.sensorlab.watch.data.sensorManager
import com.sensorlab.watch.ui.components.LabScreen
import com.sensorlab.watch.ui.components.SectionLabel
import com.sensorlab.watch.ui.theme.OnSurfaceDim

@Composable
fun InventoryScreen(onOpen: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val sensors = remember {
        context.sensorManager().getSensorList(Sensor.TYPE_ALL)
            .sortedWith(compareBy({ it.name.lowercase() }, { it.type }, { it.id }))
    }

    LabScreen(title = "Sensor Inventory") {
        item { SectionLabel("${sensors.size} sensors exposed") }
        items(sensors.size) { i ->
            val s = sensors[i]
            Chip(
                onClick = { onOpen(s.type, s.id) },
                modifier = Modifier.fillMaxWidth(),
                colors = ChipDefaults.secondaryChipColors(),
                label = { Text(s.name, fontSize = 15.sp, maxLines = 2) },
                secondaryLabel = {
                    Text(
                        "type ${s.type} · ID ${s.id} · ${"%.2f".format(s.power)} mA",
                        fontSize = 14.sp,
                        color = OnSurfaceDim,
                        maxLines = 1,
                    )
                },
            )
        }
        item {
            Text(
                text = "Everything this watch exposes to apps, including vendor sensors. Tap one for live raw values and a waveform. Other watch models list their own hardware here automatically.",
                fontSize = 14.sp,
                color = OnSurfaceDim,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}
