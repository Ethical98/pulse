package com.devansh.pulse.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devansh.pulse.ui.theme.PulseColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(PulseColors.Surface)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.titleSmall, color = PulseColors.Muted, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted)
    }
}

/** Circular gauge. [progress] 0..1. */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    size: Dp,
    stroke: Dp = 12.dp,
    track: Color = PulseColors.SurfaceHi,
    band: ClosedFloatingPointRange<Float>? = null,
    content: @Composable () -> Unit = {},
) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(900), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val arcSize = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 135f, 270f, false, tl, arcSize, style = Stroke(s, cap = StrokeCap.Round))
            if (band != null) {
                drawArc(
                    color.copy(alpha = 0.25f), 135f + 270f * band.start, 270f * (band.endInclusive - band.start), false,
                    Offset(s / 2, s / 2), arcSize, style = Stroke(s, cap = StrokeCap.Butt),
                )
            }
            if (anim > 0f) drawArc(color, 135f, 270f * anim, false, tl, arcSize, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun BigNumber(value: String, unit: String? = null, color: Color = PulseColors.Text, sizeSp: Int = 34) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, fontSize = sizeSp.sp, fontWeight = FontWeight.Bold, color = color)
        if (unit != null) Text(" $unit", fontSize = (sizeSp * 0.42).sp, color = PulseColors.Muted, modifier = Modifier.padding(bottom = 5.dp))
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color = PulseColors.Text) {
    Column(modifier) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = PulseColors.Muted)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = color)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted)
    }
}

@Composable
fun StatRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun KeyValue(label: String, value: String, valueColor: Color = PulseColors.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = PulseColors.Muted, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = valueColor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun Legend(items: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
        items.forEach { (l, c) ->
            Row(verticalAlignment = Alignment.CenterVertically) { Dot(c); Spacer(Modifier.width(4.dp)); Text(l, style = MaterialTheme.typography.bodySmall, color = PulseColors.Muted) }
        }
    }
}

/** Simple vertical bars. Null = no data (drawn as a faint stub). */
@Composable
fun Bars(
    values: List<Double?>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    labels: List<String> = emptyList(),
    highlightLast: Boolean = false,
    goal: Double? = null,
    colorFor: ((Double) -> Color)? = null,
) {
    val max = maxOf(values.filterNotNull().maxOrNull() ?: 0.0, goal ?: 0.0).takeIf { it > 0 } ?: 1.0
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = (slot * 0.62f).coerceAtLeast(2f)
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - bw) / 2
                if (v == null) {
                    drawRoundRect(PulseColors.SurfaceHi, Offset(x, size.height - 3f), Size(bw, 3f))
                } else {
                    val h = (v / max * size.height).toFloat().coerceAtLeast(3f)
                    val c = colorFor?.invoke(v) ?: color
                    val a = if (highlightLast && i != values.lastIndex) 0.55f else 1f
                    drawRoundRect(c.copy(alpha = a), Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 3, bw / 3))
                }
            }
            if (goal != null) {
                val y = (size.height - goal / max * size.height).toFloat()
                drawLine(PulseColors.Muted, Offset(0f, y), Offset(size.width, y), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            }
        }
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = PulseColors.Muted, textAlign = TextAlign.Center, fontSize = 9.sp) }
            }
        }
    }
}

/** Line chart for a series with gaps. Optional shaded band (e.g. your normal range). */
@Composable
fun Line(
    values: List<Double?>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    band: Pair<Double, Double>? = null,
    minY: Double? = null,
    maxY: Double? = null,
    dots: Boolean = true,
) {
    val present = values.filterNotNull()
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (present.isEmpty()) return@Canvas
        var lo = minY ?: minOf(present.min(), band?.first ?: Double.MAX_VALUE)
        var hi = maxY ?: maxOf(present.max(), band?.second ?: -Double.MAX_VALUE)
        if (hi - lo < 1e-6) { lo -= 1; hi += 1 }
        val pad = (hi - lo) * 0.1
        if (minY == null) lo -= pad
        if (maxY == null) hi += pad
        fun y(v: Double) = (size.height - (v - lo) / (hi - lo) * size.height).toFloat()
        val step = if (values.size > 1) size.width / (values.size - 1) else size.width
        if (band != null) {
            drawRect(color.copy(alpha = 0.10f), Offset(0f, y(band.second)), Size(size.width, y(band.first) - y(band.second)))
        }
        val path = Path()
        var started = false
        values.forEachIndexed { i, v ->
            if (v == null) { started = false; return@forEachIndexed }
            val p = Offset(i * step, y(v))
            if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
        }
        drawPath(path, color, style = Stroke(5f, cap = StrokeCap.Round))
        if (dots) values.forEachIndexed { i, v -> if (v != null) drawCircle(color, 6f, Offset(i * step, y(v))) }
    }
}

@Composable
fun StackedBar(parts: List<Pair<Double, Color>>, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    val total = parts.sumOf { it.first }.takeIf { it > 0 } ?: 1.0
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(7.dp)).background(PulseColors.SurfaceHi)) {
        parts.forEach { (v, c) -> if (v > 0) Box(Modifier.weight((v / total).toFloat()).height(height).background(c)) }
    }
}

@Composable
fun ZoneBars(minutes: List<Double>, ranges: List<IntRange>? = null) {
    val total = minutes.sum().takeIf { it > 0 } ?: 1.0
    Column {
        minutes.forEachIndexed { i, m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Z${i + 1}", Modifier.width(28.dp), color = PulseColors.Zones[i], fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(PulseColors.SurfaceHi)) {
                    Box(Modifier.fillMaxWidth((m / total).toFloat().coerceIn(0f, 1f)).height(10.dp).background(PulseColors.Zones[i]))
                }
                Text(
                    "${m.toInt()}m" + (ranges?.getOrNull(i)?.let { "  ${it.first}–${it.last}" } ?: ""),
                    Modifier.width(96.dp), textAlign = TextAlign.End, color = PulseColors.Muted, fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
fun DateBar(date: LocalDate, onChange: (LocalDate) -> Unit, syncing: Boolean) {
    val today = LocalDate.now()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(date.minusDays(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
        Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(date.plusDays(1)) }, enabled = date < today) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day", tint = if (date < today) PulseColors.Text else PulseColors.Line)
        }
    }
    if (syncing) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = PulseColors.Green)
}

@Composable
fun EmptyNote(text: String) {
    Text(text, color = PulseColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
}

fun fmt0(v: Double?) = v?.let { "%,.0f".format(it) } ?: "—"
fun fmt1(v: Double?) = v?.let { "%.1f".format(it) } ?: "—"
