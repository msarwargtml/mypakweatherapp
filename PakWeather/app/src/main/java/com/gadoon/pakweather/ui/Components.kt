package com.gadoon.pakweather.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gadoon.pakweather.domain.Sky
import kotlin.math.max
import kotlin.math.min

// ---------------------------------------------------------------------------------------------
// Dynamic sky background (sunny, cloudy, rainy, stormy, snowy, fog; day and night variants)
// ---------------------------------------------------------------------------------------------
@Composable
fun SkyBackground(sky: Sky, isDay: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = when (sky) {
        Sky.CLEAR -> if (isDay) listOf(Color(0xFF1E88E5), Color(0xFF64B5F6), Color(0xFFBBDEFB)) else listOf(Color(0xFF050B24), Color(0xFF0D1B4A), Color(0xFF1B2A6B))
        Sky.CLOUDY -> if (isDay) listOf(Color(0xFF546E8A), Color(0xFF7B93AD), Color(0xFFB0BEC5)) else listOf(Color(0xFF14192B), Color(0xFF283248), Color(0xFF3B465E))
        Sky.FOG -> if (isDay) listOf(Color(0xFF78858F), Color(0xFF9AA5AD), Color(0xFFCFD8DC)) else listOf(Color(0xFF1E2428), Color(0xFF38424A), Color(0xFF4F5B63))
        Sky.RAIN -> if (isDay) listOf(Color(0xFF2B4258), Color(0xFF3F5F7A), Color(0xFF6E8CA3)) else listOf(Color(0xFF0B1320), Color(0xFF16263A), Color(0xFF243B55))
        Sky.STORM -> if (isDay) listOf(Color(0xFF1C2433), Color(0xFF2E3A50), Color(0xFF4A5670)) else listOf(Color(0xFF07090F), Color(0xFF141A29), Color(0xFF232B40))
        Sky.SNOW -> if (isDay) listOf(Color(0xFF6C8CA8), Color(0xFF9DB8CE), Color(0xFFDCE9F2)) else listOf(Color(0xFF1B2638), Color(0xFF34455E), Color(0xFF51647E))
    }
    val t = rememberInfiniteTransition(label = "sky")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val glow by t.animateFloat(0.85f, 1.05f, infiniteRepeatable(tween(4000), RepeatMode.Reverse), label = "g")

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(colors))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (sky) {
                Sky.CLEAR -> if (isDay) {
                    drawCircle(Color(0x33FFF59D), radius = 180f * glow, center = Offset(w * 0.8f, h * 0.12f))
                    drawCircle(Color(0xFFFFF176), radius = 60f, center = Offset(w * 0.8f, h * 0.12f))
                } else {
                    for (i in 0 until 60) {
                        val x = ((i * 53) % 100) / 100f * w
                        val y = ((i * 31) % 70) / 100f * h
                        drawCircle(Color.White.copy(alpha = 0.3f + 0.5f * ((i % 5) / 5f) * glow.coerceAtMost(1f)), 2.5f, Offset(x, y))
                    }
                    drawCircle(Color(0xFFF5F5DC), 38f, Offset(w * 0.8f, h * 0.1f))
                }
                Sky.RAIN, Sky.STORM -> {
                    val n = if (sky == Sky.STORM) 90 else 70
                    for (i in 0 until n) {
                        val x = ((i * 37) % 100) / 100f * w
                        val y = ((((i * 53) % 100) / 100f) + phase * (1.2f + (i % 3) * 0.3f)) % 1f * h
                        drawLine(Color(0x88B3E5FC), Offset(x, y), Offset(x - 6f, y + 28f), 3f)
                    }
                    if (sky == Sky.STORM && phase in 0.50f..0.53f) drawRect(Color(0x33FFFFFF), size = Size(w, h))
                }
                Sky.SNOW -> for (i in 0 until 70) {
                    val x = (((i * 41) % 100) / 100f * w) + 14f * kotlin.math.sin((phase * 6.28f) + i)
                    val y = ((((i * 29) % 100) / 100f) + phase * (0.5f + (i % 4) * 0.12f)) % 1f * h
                    drawCircle(Color.White.copy(alpha = 0.85f), 3f + (i % 3), Offset(x, y))
                }
                Sky.CLOUDY, Sky.FOG -> {
                    for (i in 0 until 4) {
                        val x = ((phase + i * 0.27f) % 1f) * (w + 400f) - 200f
                        drawCircle(Color(0x22FFFFFF), 120f + i * 20f, Offset(x, h * (0.08f + i * 0.07f)))
                    }
                }
            }
        }
        content()
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0x33000000)),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String, color: Color = Color.Unspecified) {
    Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = color, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
fun StatCell(label: String, value: String, modifier: Modifier = Modifier, color: Color = Color.White, sub: String? = null) {
    Column(modifier.padding(vertical = 6.dp)) {
        Text(label, fontSize = 12.sp, color = color.copy(alpha = 0.7f))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = color)
        if (sub != null) Text(sub, fontSize = 11.sp, color = color.copy(alpha = 0.7f))
    }
}

@Composable
fun StatRow(vararg cells: Triple<String, String, String?>, color: Color = Color.White) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        cells.forEach { (l, v, s) -> StatCell(l, v, Modifier.weight(1f), color, s) }
    }
}

// ---------------------------------------------------------------------------------------------
// Charts (Canvas based, no extra library)
// ---------------------------------------------------------------------------------------------

private fun android.graphics.Canvas.label(text: String, x: Float, y: Float, paint: android.graphics.Paint) =
    drawText(text, x, y, paint)

private fun textPaint(color: Int, sizePx: Float, align: android.graphics.Paint.Align = android.graphics.Paint.Align.CENTER) =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = sizePx; textAlign = align
    }

/** Line chart with optional fill; nulls break the line. [labels] shown at ~5 evenly spaced positions. */
@Composable
fun LineChart(
    values: List<Double?>,
    labels: List<String>,
    unit: String,
    lineColor: Color,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    zeroLine: Boolean = false,
) {
    val nums = values.filterNotNull()
    if (nums.size < 2) {
        Text("No data", color = textColor.copy(alpha = 0.6f)); return
    }
    Canvas(modifier.fillMaxWidth().height(170.dp)) {
        val padL = 48f; val padR = 12f; val padT = 18f; val padB = 34f
        val w = size.width - padL - padR
        val h = size.height - padT - padB
        var lo = nums.min(); var hi = nums.max()
        if (zeroLine) { lo = min(lo, 0.0); hi = max(hi, 0.0) }
        if (hi - lo < 1e-6) { hi += 1; lo -= 1 }
        val pad = (hi - lo) * 0.1
        lo -= pad; hi += pad
        val n = values.size
        fun x(i: Int) = padL + w * i / (n - 1).coerceAtLeast(1)
        fun y(v: Double) = padT + h * (1 - ((v - lo) / (hi - lo))).toFloat()
        val grid = textColor.copy(alpha = 0.15f)
        val tp = textPaint(android.graphics.Color.argb(190, (textColor.red * 255).toInt(), (textColor.green * 255).toInt(), (textColor.blue * 255).toInt()), 24f)
        val tpL = textPaint(tp.color, 24f, android.graphics.Paint.Align.RIGHT)
        for (k in 0..3) {
            val v = lo + (hi - lo) * k / 3
            val yy = y(v)
            drawLine(grid, Offset(padL, yy), Offset(padL + w, yy), 1f)
            drawIntoCanvas { it.nativeCanvas.label(String.format(java.util.Locale.US, if (hi - lo > 8) "%.0f" else "%.1f", v), padL - 6f, yy + 8f, tpL) }
        }
        if (zeroLine && lo < 0 && hi > 0) drawLine(textColor.copy(alpha = 0.4f), Offset(padL, y(0.0)), Offset(padL + w, y(0.0)), 2f)
        val path = Path(); val fill = Path()
        var started = false
        var lastX = 0f
        values.forEachIndexed { i, v ->
            if (v == null) { started = false; return@forEachIndexed }
            if (!started) { path.moveTo(x(i), y(v)); fill.moveTo(x(i), padT + h); fill.lineTo(x(i), y(v)); started = true } else { path.lineTo(x(i), y(v)); fill.lineTo(x(i), y(v)) }
            lastX = x(i)
        }
        fill.lineTo(lastX, padT + h); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), Color.Transparent), startY = padT, endY = padT + h))
        drawPath(path, lineColor, style = Stroke(width = 4f))
        val step = max(1, (n - 1) / 4)
        var i = 0
        while (i < n) {
            if (i < labels.size) drawIntoCanvas { it.nativeCanvas.label(labels[i], x(i), size.height - 8f, tp) }
            i += step
        }
        drawIntoCanvas { it.nativeCanvas.label(unit, padL + 14f, 14f, textPaint(tp.color, 22f, android.graphics.Paint.Align.LEFT)) }
    }
}

/**
 * Hourly rain graph: BARS = expected rainfall (mm, left axis); LINE = probability of rain (%, 0–100).
 * These are different quantities, so they are drawn and labelled separately.
 */
@Composable
fun RainChart(
    mm: List<Double>,
    pop: List<Int?>,
    labels: List<String>,
    mmUnit: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    barColor: Color = Color(0xFF42A5F5),
    lineColor: Color = Color(0xFFFFB74D),
) {
    if (mm.isEmpty()) { Text("No data", color = textColor.copy(alpha = 0.6f)); return }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val padL = 52f; val padR = 40f; val padT = 18f; val padB = 34f
            val w = size.width - padL - padR
            val h = size.height - padT - padB
            val n = mm.size
            val maxMm = max(mm.max(), 2.0)  // at least a 2 mm scale so drizzle does not look like a storm
            val slot = w / n
            val argb = android.graphics.Color.argb(190, (textColor.red * 255).toInt(), (textColor.green * 255).toInt(), (textColor.blue * 255).toInt())
            val tp = textPaint(argb, 24f)
            val tpL = textPaint(argb, 24f, android.graphics.Paint.Align.RIGHT)
            val tpR = textPaint(argb, 24f, android.graphics.Paint.Align.LEFT)
            for (k in 0..2) {
                val yy = padT + h * (1 - k / 2f)
                drawLine(textColor.copy(alpha = 0.15f), Offset(padL, yy), Offset(padL + w, yy), 1f)
                drawIntoCanvas {
                    it.nativeCanvas.label(String.format(java.util.Locale.US, "%.1f", maxMm * k / 2), padL - 6f, yy + 8f, tpL)
                    it.nativeCanvas.label("${50 * k}%", padL + w + 6f, yy + 8f, tpR)
                }
            }
            mm.forEachIndexed { i, v ->
                val bh = (h * (v / maxMm)).toFloat()
                drawRect(barColor, Offset(padL + slot * i + slot * 0.15f, padT + h - bh), Size(slot * 0.7f, bh))
            }
            val path = Path()
            var started = false
            pop.forEachIndexed { i, p ->
                if (p == null) { started = false; return@forEachIndexed }
                val px = padL + slot * i + slot / 2
                val py = padT + h * (1 - p / 100f)
                if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
            }
            drawPath(path, lineColor, style = Stroke(width = 4f))
            val step = max(1, n / 5)
            var i = 0
            while (i < n) { drawIntoCanvas { it.nativeCanvas.label(labels[i], padL + slot * i + slot / 2, size.height - 8f, tp) }; i += step }
            drawIntoCanvas { it.nativeCanvas.label(mmUnit, padL + 14f, 14f, textPaint(argb, 22f, android.graphics.Paint.Align.LEFT)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 14.dp, height = 10.dp).background(barColor))
            Text(" Expected rainfall ($mmUnit)    ", fontSize = 12.sp, color = textColor.copy(alpha = 0.8f))
            Box(Modifier.size(width = 16.dp, height = 4.dp).background(lineColor))
            Text(" Chance of rain (%)", fontSize = 12.sp, color = textColor.copy(alpha = 0.8f))
        }
    }
}

/** Plain bar chart (daily rainfall, monthly climate, etc.). */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    unit: String,
    barColor: Color,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    if (values.isEmpty()) { Text("No data", color = textColor.copy(alpha = 0.6f)); return }
    Canvas(modifier.fillMaxWidth().height(170.dp)) {
        val padL = 48f; val padR = 12f; val padT = 18f; val padB = 34f
        val w = size.width - padL - padR
        val h = size.height - padT - padB
        val n = values.size
        val maxV = max(values.max(), 1.0)
        val slot = w / n
        val argb = android.graphics.Color.argb(190, (textColor.red * 255).toInt(), (textColor.green * 255).toInt(), (textColor.blue * 255).toInt())
        val tp = textPaint(argb, 22f)
        val tpL = textPaint(argb, 24f, android.graphics.Paint.Align.RIGHT)
        for (k in 0..2) {
            val yy = padT + h * (1 - k / 2f)
            drawLine(textColor.copy(alpha = 0.15f), Offset(padL, yy), Offset(padL + w, yy), 1f)
            drawIntoCanvas { it.nativeCanvas.label(String.format(java.util.Locale.US, if (maxV >= 10) "%.0f" else "%.1f", maxV * k / 2), padL - 6f, yy + 8f, tpL) }
        }
        values.forEachIndexed { i, v ->
            val bh = (h * (v / maxV)).toFloat()
            drawRect(barColor, Offset(padL + slot * i + slot * 0.15f, padT + h - bh), Size(slot * 0.7f, bh))
        }
        val step = max(1, n / 6)
        var i = 0
        while (i < n) { drawIntoCanvas { it.nativeCanvas.label(labels[i], padL + slot * i + slot / 2, size.height - 8f, tp) }; i += step }
        drawIntoCanvas { it.nativeCanvas.label(unit, padL + 14f, 14f, textPaint(argb, 22f, android.graphics.Paint.Align.LEFT)) }
    }
}
