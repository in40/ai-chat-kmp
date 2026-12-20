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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.TimeSource

/**
 * «ИИ думает»: три кольца на противокачественно вращающихся эллипсах
 * (два синих в противофазе + золотое с иридесцентным sweep-градиентом).
 * Порт боевого OrbRipples; тайминг — собственный счётчик (не зависит от
 * системного animator scale).
 */
@Composable
fun OrbRipples(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF00AAFF),
    gold: Color = Color(0xFFFFB300),
    speed: Float = 1.0f,
    strokePulse: Boolean = false,
) {
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val t0 = TimeSource.Monotonic.markNow()
        while (true) {
            clock = t0.elapsedNow().inWholeNanoseconds / 1_000_000_000f
            delay(33) // ~30 fps
        }
    }
    val sp = speed.coerceIn(0.2f, 3f)
    Canvas(modifier) {
        val c = center
        val minDim = size.minDimension
        val rMin = minDim * 0.10f
        val rMax = minDim * 0.46f
        val baseStroke = minDim * 0.018f
        val breathPeriod = 3.2f / sp
        val orbitMovePeriod = 7.0f / sp
        val ellipseSpinPeriod = 16.0f / sp
        val twoPi = (2.0 * PI).toFloat()
        val ringColor = arrayOf(color, color, gold)
        val ringAlpha = floatArrayOf(0.85f, 0.5f, 0.95f)
        val breathPhase = floatArrayOf(0f, 0.5f, 0.25f)
        val ellipseDir = floatArrayOf(1f, -1f, 1f)
        val orbitA = floatArrayOf(minDim * 0.15f, minDim * 0.15f, minDim * 0.19f)
        val orbitB = floatArrayOf(minDim * 0.075f, minDim * 0.075f, minDim * 0.10f)
        val thickPeriod = floatArrayOf(1.3f, 1.7f, 2.1f)
        val irid = listOf(
            Color(0xFFFFE08A), Color(0xFFFF6EC7), Color(0xFF7DF9FF),
            Color(0xFFB967FF), Color(0xFFFFD24D), Color(0xFFFFE08A),
        )
        for (i in 0..2) {
            val ph = (clock / breathPeriod + breathPhase[i]) % 1f
            val d = if (ph < 0.5f) ph * 2f else (1f - ph) * 2f
            val eased = -(cos(PI.toFloat() * d) - 1f) / 2f
            val r = rMin + (rMax - rMin) * eased
            val stroke = if (strokePulse) {
                val p = 0.5f - 0.5f * cos(twoPi * clock / thickPeriod[i])
                baseStroke * (1f + 4f * p)
            } else {
                baseStroke
            }
            val dir = ellipseDir[i]
            val phi = twoPi * clock / orbitMovePeriod + i * (PI.toFloat() / 3f)
            val theta = dir * twoPi * clock / ellipseSpinPeriod
            val ex = orbitA[i] * cos(phi)
            val ey = orbitB[i] * sin(phi)
            val cx = c.x + ex * cos(theta) - ey * sin(theta)
            val cy = c.y + ex * sin(theta) + ey * cos(theta)
            if (i == 2) {
                val spin = -dir * 360f * clock / (6.0f / sp)
                rotate(degrees = spin, pivot = Offset(cx, cy)) {
                    drawCircle(
                        brush = Brush.sweepGradient(colors = irid, center = Offset(cx, cy)),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = stroke * 1.4f),
                    )
                }
            } else {
                drawCircle(
                    color = ringColor[i].copy(alpha = ringAlpha[i]),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}
