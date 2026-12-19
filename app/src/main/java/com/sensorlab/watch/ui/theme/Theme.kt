package com.sensorlab.watch.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Typography

// One UI Watch inspired palette: pure black AMOLED background, Samsung-style
// blue primary, high-contrast white text, dark elevated surfaces.
val LabBlue = Color(0xFF4C8DFF)
val LabBlueDim = Color(0xFF2A4E8F)
val LabTeal = Color(0xFF38D9C0)
val LabOrange = Color(0xFFFFA24C)
val LabRed = Color(0xFFFF5C6C)
val LabGreen = Color(0xFF5BD778)
val LabPurple = Color(0xFFB78CFF)
val SurfaceDark = Color(0xFF1B1D22)
val SurfaceDark2 = Color(0xFF23262D)
val OnSurfaceDim = Color(0xFFA6ABB5)

private val LabColors = Colors(
    primary = LabBlue,
    primaryVariant = LabBlueDim,
    secondary = LabTeal,
    secondaryVariant = Color(0xFF1F7A6C),
    background = Color.Black,
    surface = SurfaceDark,
    error = LabRed,
    onPrimary = Color.Black,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = OnSurfaceDim,
    onError = Color.Black,
)

@Composable
fun SensorLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = LabColors,
        typography = Typography(),
        content = content,
    )
}
