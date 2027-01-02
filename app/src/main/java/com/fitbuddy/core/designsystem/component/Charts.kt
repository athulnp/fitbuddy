package com.fitbuddy.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import com.fitbuddy.core.designsystem.theme.ChartMark
import kotlin.math.abs

// Single-series charts drawn on a Canvas: thin marks, a recessive grid with labels on one
// axis, and a tap-to-read value line above the plot. Text uses text colours, never the mark
// colour. Every chart sits next to a list of the same values, which is its table view.

data class ChartPoint(val x: Float, val y: Float, val label: String)

/**
 * Line chart for a value over time. Tap the plot to read the nearest point; the line above
 * it shows [summary] until then. [valueText] formats axis labels and readouts.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    valueText: (Float) -> String,
    summary: String,
    modifier: Modifier = Modifier,
    testTag: String = "line_chart",
) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface

    Column(modifier) {
        ReadoutLine(selected?.let { points[it] }?.let { "${it.label} · ${valueText(it.y)}" } ?: summary, testTag)
        if (points.isEmpty()) return@Column
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        val pad = if (maxY - minY < 1e-3f) maxOf(abs(maxY) * 0.05f, 1f) else (maxY - minY) * 0.12f
        val low = minY - pad
        val high = maxY + pad
        val minX = points.minOf { it.x }
        val spanX = (points.maxOf { it.x } - minX).takeIf { it > 0f } ?: 1f
        // A lone point sits in the middle; one value needs only one grid line.
        val single = points.map { it.x }.distinct().size == 1
        val flat = maxY - minY < 1e-3f
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .testTag(testTag)
                .semantics { contentDescription = summary }
                .pointerInput(points) {
                    detectTapGestures { tap ->
                        val left = 44.dp.toPx()
                        val width = size.width - left - 8.dp.toPx()
                        selected = points.indices.minByOrNull {
                            val x = if (single) left + width / 2 else left + (points[it].x - minX) / spanX * width
                            abs(x - tap.x)
                        }
                    }
                },
        ) {
            val left = 44.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 8.dp.toPx()
            val width = size.width - left - 8.dp.toPx()
            fun px(p: ChartPoint) = Offset(
                if (single) left + width / 2 else left + (p.x - minX) / spanX * width,
                bottom - (p.y - low) / (high - low) * (bottom - top),
            )
            // Recessive grid: three lines labelled with their values on the single y axis.
            (if (flat) listOf(minY) else listOf(low + pad, (low + high) / 2, high - pad)).forEach { value ->
                val y = bottom - (value - low) / (high - low) * (bottom - top)
                drawLine(grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                val text = measurer.measure(valueText(value), labelStyle)
                drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y - text.size.height / 2))
            }
            val offsets = points.map(::px)
            if (offsets.size > 1) {
                val path = Path().apply {
                    moveTo(offsets[0].x, offsets[0].y)
                    offsets.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path, ChartMark, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            offsets.forEachIndexed { index, offset ->
                val radius = if (index == selected) 6.dp.toPx() else 4.dp.toPx()
                drawCircle(surface, radius + 2.dp.toPx(), offset)
                drawCircle(ChartMark, radius, offset)
            }
        }
    }
}

/** Bar chart for counts per period, with each bar's label underneath. */
@Composable
fun BarChart(
    bars: List<ChartPoint>,
    valueText: (Float) -> String,
    summary: String,
    modifier: Modifier = Modifier,
    testTag: String = "bar_chart",
) {
    var selected by remember(bars) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val labelStyle: TextStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val selectedColor = MaterialTheme.colorScheme.primary

    Column(modifier) {
        ReadoutLine(selected?.let { bars[it] }?.let { "${it.label} · ${valueText(it.y)}" } ?: summary, testTag)
        if (bars.isEmpty()) return@Column
        val max = bars.maxOf { it.y }.coerceAtLeast(1f)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .testTag(testTag)
                .semantics { contentDescription = summary }
                .pointerInput(bars) {
                    detectTapGestures { tap ->
                        val slot = size.width / bars.size
                        selected = (tap.x / slot).toInt().coerceIn(0, bars.lastIndex)
                    }
                },
        ) {
            val labels = bars.map { measurer.measure(it.label, labelStyle) }
            val bottom = size.height - labels.maxOf { it.size.height } - 4.dp.toPx()
            val slot = size.width / bars.size
            // Label every bar if they fit, otherwise every second, third, ... counted back from the newest.
            val every = ceil((labels.maxOf { it.size.width } + 4.dp.toPx()) / slot).toInt().coerceAtLeast(1)
            val gap = 2.dp.toPx()
            val barWidth = (slot * 0.6f).coerceAtLeast(4.dp.toPx())
            drawLine(grid, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
            bars.forEachIndexed { index, bar ->
                val centre = slot * index + slot / 2
                val height = (bar.y / max) * (bottom - 12.dp.toPx())
                if (height > 0f) {
                    // Rounded data end, square at the baseline, with a surface gap above it.
                    val radius = 4.dp.toPx()
                    val rect = RoundRect(
                        left = centre - barWidth / 2,
                        top = bottom - height,
                        right = centre + barWidth / 2,
                        bottom = bottom - gap,
                        topLeftCornerRadius = CornerRadius(radius),
                        topRightCornerRadius = CornerRadius(radius),
                    )
                    drawPath(Path().apply { addRoundRect(rect) }, if (index == selected) selectedColor else ChartMark)
                }
                if ((bars.lastIndex - index) % every == 0) {
                    val text = labels[index]
                    val left = (centre - text.size.width / 2).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                    drawText(text, topLeft = Offset(left, bottom + 3.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun ReadoutLine(text: String, testTag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.heightIn(min = 24.dp).testTag("${testTag}_readout"),
    )
}
