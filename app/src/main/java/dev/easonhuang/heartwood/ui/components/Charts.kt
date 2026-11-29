package dev.easonhuang.heartwood.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.easonhuang.heartwood.R
import dev.easonhuang.heartwood.data.SeriesPoint
import kotlin.math.roundToInt

/** Tiny inline trend line for dashboard cards. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    if (values.size < 2) {
        Spacer(modifier)
        return
    }
    Canvas(modifier) {
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val stepX = size.width / (values.size - 1)
        val line = Path()
        val fill = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val y = size.height - ((v - min) / range) * size.height * 0.9f - size.height * 0.05f
            if (i == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, size.height)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(size.width, size.height)
        fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(line, color, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * 7/14-day bar chart with weekday labels for daily-total metrics. When [goal] is set, a dashed
 * threshold line is drawn at that value and bars below it are muted so goal days stand out.
 *
 * Passing [onSelect] makes each bar tappable (and a selectable node for TalkBack, described by
 * [barDescription]); the [selected] bar keeps its color while the others fade.
 */
@Composable
fun BarChart(
    points: List<SeriesPoint>,
    color: Color,
    modifier: Modifier = Modifier,
    goal: Float? = null,
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
    barDescription: (Int) -> String = { points[it].label },
) {
    val goalLineColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier) {
        // Scale includes the goal so the line always stays inside the chart.
        val max = maxOf(points.maxOfOrNull { it.value } ?: 0f, goal ?: 0f).takeIf { it > 0f } ?: 1f
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Canvas(Modifier.fillMaxSize()) {
                val n = points.size
                if (n == 0) return@Canvas
                val slot = size.width / n
                val barW = slot * 0.55f
                points.forEachIndexed { i, p ->
                    val h = (p.value / max) * size.height
                    val left = i * slot + (slot - barW) / 2f
                    val top = size.height - h
                    val base = when {
                        p.value <= 0f -> color.copy(alpha = 0.18f)
                        goal != null && p.value < goal -> color.copy(alpha = 0.4f)
                        else -> color
                    }
                    val barColor = if (selected != null && i != selected) base.copy(alpha = base.alpha * 0.35f) else base
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, if (p.value > 0f) top else size.height - 3.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(barW, if (p.value > 0f) h else 3.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW / 2.4f, barW / 2.4f),
                    )
                }
                if (goal != null && goal > 0f) {
                    val stroke = 1.5.dp.toPx()
                    // Keep the full stroke visible when the goal sits at the top of the scale.
                    val y = (size.height - (goal / max) * size.height).coerceAtLeast(stroke / 2f)
                    drawLine(
                        color = goalLineColor.copy(alpha = 0.8f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                    )
                }
            }
            if (onSelect != null) {
                // One full-height hit target per bar slot; tapping the selected bar clears it.
                Row(Modifier.fillMaxSize()) {
                    points.indices.forEach { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .selectable(
                                    selected = i == selected,
                                    interactionSource = null,
                                    indication = null,
                                    onClick = { onSelect(if (i == selected) null else i) },
                                )
                                .semantics { contentDescription = barDescription(i) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        BarLabels(points, selected, color)
    }
}

/**
 * Each non-blank label centred under its bar and kept inside the row. Callers can blank some
 * labels to give the rest room: a month's bars are too narrow for a date under each one.
 */
@Composable
private fun BarLabels(points: List<SeriesPoint>, selected: Int?, color: Color) {
    val labelled = points.indices.filter { points[it].label.isNotBlank() }
    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            labelled.forEach { i ->
                Text(
                    text = points[i].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (i == selected) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val slot = if (points.isEmpty()) 0f else width.toFloat() / points.size
        // A label may spread into neighbouring slots only as far as the nearest other label, so
        // when every bar is labelled each label gets just its own slot, clipped as before.
        val placeables = measurables.mapIndexed { n, measurable ->
            val gap = listOfNotNull(labelled.getOrNull(n - 1), labelled.getOrNull(n + 1))
                .minOfOrNull { kotlin.math.abs(it - labelled[n]) } ?: points.size
            measurable.measure(Constraints(maxWidth = (gap * slot).toInt().coerceIn(0, width)))
        }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            placeables.forEachIndexed { n, placeable ->
                val centre = (labelled[n] + 0.5f) * slot
                val x = (centre - placeable.width / 2f).roundToInt().coerceIn(0, (width - placeable.width).coerceAtLeast(0))
                placeable.place(x, 0)
            }
        }
    }
}

/** Smooth-ish line chart with min/max guide labels for sampled metrics. */
@Composable
fun LineChart(
    points: List<SeriesPoint>,
    color: Color,
    modifier: Modifier = Modifier,
    format: (Float) -> String = { "%.0f".format(it) },
) {
    if (points.size < 2) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.chart_not_enough_data), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val values = points.map { it.value }
    val min = values.min()
    val max = values.max()
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.chart_max, format(max)), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.chart_min, format(min)), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val range = (max - min).takeIf { it > 0f } ?: 1f
            val stepX = size.width / (points.size - 1)
            val line = Path()
            val fill = Path()
            points.forEachIndexed { i, p ->
                val x = i * stepX
                val y = size.height - ((p.value - min) / range) * size.height * 0.85f - size.height * 0.08f
                if (i == 0) {
                    line.moveTo(x, y); fill.moveTo(x, size.height); fill.lineTo(x, y)
                } else {
                    line.lineTo(x, y); fill.lineTo(x, y)
                }
            }
            fill.lineTo(size.width, size.height); fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)))
            drawPath(line, color, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(points.first().label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(points.last().label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
