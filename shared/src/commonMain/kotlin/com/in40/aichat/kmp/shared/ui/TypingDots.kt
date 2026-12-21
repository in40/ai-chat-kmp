package com.in40.aichat.kmp.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.TimeSource

/** Три «думающие» точки (порт боевого TypingDots): бегущая волна альфы. */
@Composable
fun TypingDots(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF00AAFF),
) {
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = TimeSource.Monotonic.markNow()
        while (true) {
            clock = t0.elapsedNow().inWholeNanoseconds / 1_000_000_000f
            delay(33)
        }
    }
    Canvas(modifier) {
        val r = size.minDimension * 0.14f
        val gap = size.minDimension * 0.34f
        val cx = size.width / 2f
        val cy = size.height / 2f
        for (i in 0..2) {
            val phase = (clock * 2.4f - i * 0.25f) % 1f
            val alpha = 0.35f + 0.65f * (0.5f + 0.5f * sin((phase * 2 * PI).toFloat()))
            drawCircle(color.copy(alpha = alpha), radius = r, center = Offset(cx + (i - 1) * gap, cy))
        }
    }
}
