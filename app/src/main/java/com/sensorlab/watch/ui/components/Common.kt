package com.sensorlab.watch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.Vignette
import androidx.wear.compose.material.VignettePosition
import com.sensorlab.watch.ui.theme.LabBlue
import com.sensorlab.watch.ui.theme.OnSurfaceDim
import com.sensorlab.watch.ui.theme.SurfaceDark

/** Round-screen scaffold with One UI Watch-style scrolling and rotary support. */
@Composable
fun LabScreen(
    title: String,
    content: ScalingLazyListScope.() -> Unit,
) {
    val listState: ScalingLazyListState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Scaffold(
        timeText = { TimeText() },
        vignette = { Vignette(vignettePosition = VignettePosition.TopAndBottom) },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .rotaryScrollable(
                    RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester,
                )
                .focusRequester(focusRequester),
            state = listState,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 26.dp,
                bottom = 28.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = LabBlue,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.padding(top = 6.dp, bottom = 5.dp),
                )
            }
            content()
        }
    }
}

/** High-contrast section heading. */
@Composable
fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = OnSurfaceDim,
        modifier = Modifier.padding(top = 11.dp, bottom = 4.dp),
        textAlign = TextAlign.Center,
        letterSpacing = 0.8.sp,
    )
}

/** Static info surface (no click semantics, so no disabled-state dimming). */
@Composable
fun InfoSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(18.dp))
            .padding(horizontal = 11.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) { content() }
}

/** Main measurement card. Large figures are prioritized over captions. */
@Composable
fun ValueCard(
    value: String,
    unit: String,
    label: String,
    accent: Color = LabBlue,
) {
    val valueFontSize = when {
        value.length >= 7 -> 28.sp
        value.length >= 6 -> 31.sp
        value.length >= 5 -> 34.sp
        else -> 36.sp
    }
    InfoSurface {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            Text(
                text = value,
                fontSize = valueFontSize,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = unit,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = OnSurfaceDim,
                modifier = Modifier.padding(bottom = 5.dp),
                maxLines = 1,
            )
        }
        Text(
            text = label,
            fontSize = 14.sp,
            color = OnSurfaceDim,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Compact secondary readout. */
@Composable
fun RowScope.MiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = Color.White,
) {
    Column(
        modifier = modifier
            .weight(1f)
            .background(SurfaceDark, RoundedCornerShape(14.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            fontSize = 14.sp,
            color = OnSurfaceDim,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** Explanatory card shown when a sensor is not exposed on this watch model. */
@Composable
fun UnavailableCard(title: String, detail: String) {
    InfoSurface {
        Text(
            title,
            color = MaterialTheme.colors.error,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            maxLines = 2,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            detail,
            fontSize = 14.sp,
            color = OnSurfaceDim,
            textAlign = TextAlign.Center,
        )
    }
}

/** Full-width action chip. */
@Composable
fun ActionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    Chip(
        onClick = onClick,
        label = {
            Text(
                label,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 15.sp,
                maxLines = 2,
            )
        },
        colors = if (primary) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Availability dot used on the home list. */
@Composable
fun StatusDot(available: Boolean) {
    Spacer(
        Modifier
            .size(8.dp)
            .background(if (available) Color(0xFF5BD778) else Color(0xFF5A5E66), CircleShape)
    )
}
