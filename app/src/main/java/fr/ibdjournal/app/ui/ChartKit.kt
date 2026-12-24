package fr.ibdjournal.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.ui.care.timeFraction
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlinx.datetime.LocalDate

/**
 * Shared drawing kit of the time charts: rounded value ticks, a smooth curve through the
 * points, a reveal animation, month markers and a touch bubble that follows the finger.
 */

/** Tick values on a 1/2/5 × 10ⁿ step covering [min]..[max]; a flat range is widened first. */
internal fun niceTicks(min: Double, max: Double, target: Int = 4): List<Double> {
    if (max - min < 1e-9) {
        val pad = if (min == 0.0) 1.0 else abs(min) * 0.05
        return niceTicks(min - pad, max + pad, target)
    }
    val rawStep = (max - min) / target
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val normalized = rawStep / magnitude
    val step = when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 5.0 -> 5.0
        else -> 10.0
    } * magnitude
    val start = floor(min / step) * step
    val end = ceil(max / step) * step
    return generateSequence(start) { it + step }.takeWhile { it <= end + step * 1e-9 }.toList()
}

/** Catmull-Rom curve through [points], as cubic Béziers; no overshoot handling needed at this scale. */
internal fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 1) return path
    for (i in 0 until points.lastIndex) {
        val p0 = points[(i - 1).coerceAtLeast(0)]
        val p1 = points[i]
        val p2 = points[i + 1]
        val p3 = points[(i + 2).coerceAtMost(points.lastIndex)]
        path.cubicTo(
            p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
            p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
            p2.x, p2.y,
        )
    }
    return path
}

/** Indices where the month changes, for the x-axis markers. */
internal fun monthTickIndices(dates: List<LocalDate>): List<Int> =
    dates.indices.filter { i ->
        i > 0 && (dates[i].year != dates[i - 1].year || dates[i].month != dates[i - 1].month)
    }

/** 0 → 1 on first composition; the curve is revealed left to right. */
@Composable
internal fun rememberChartReveal(): Float {
    val animatable = remember { Animatable(0f) }
    LaunchedEffect(Unit) { animatable.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    return animatable.value
}

/** Press or drag selects the point nearest to the finger's x; the selection stays after release. */
internal fun Modifier.chartTouch(xPositions: List<Float>, onSelect: (Int) -> Unit): Modifier =
    if (xPositions.isEmpty()) this
    else pointerInput(xPositions) {
        awaitEachGesture {
            val down = awaitFirstDown()
            fun pick(position: Offset) {
                var best = 0
                var bestDistance = Float.MAX_VALUE
                xPositions.forEachIndexed { index, x ->
                    val distance = abs(position.x - x)
                    if (distance < bestDistance) {
                        bestDistance = distance
                        best = index
                    }
                }
                onSelect(best)
            }
            pick(down.position)
            drag(down.id) { change ->
                pick(change.position)
                change.consume()
            }
        }
    }

/** Rounded bubble above [anchor] (below when there is no room), clamped to the canvas. */
internal fun DrawScope.drawChartBubble(
    lines: List<String>,
    anchor: Offset,
    measurer: TextMeasurer,
    style: TextStyle,
    background: Color,
    border: Color,
    textColor: Color,
) {
    if (lines.isEmpty()) return
    val padH = 8.dp.toPx()
    val padV = 6.dp.toPx()
    val gap = 2.dp.toPx()
    val layouts = lines.mapIndexed { index, line ->
        measurer.measure(
            line,
            style.copy(color = textColor, fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal),
        )
    }
    val width = layouts.maxOf { it.size.width } + 2 * padH
    val height = layouts.sumOf { it.size.height } + 2 * padV + (lines.size - 1) * gap
    val x = (anchor.x - width / 2).coerceIn(2.dp.toPx(), (size.width - width - 2.dp.toPx()).coerceAtLeast(2.dp.toPx()))
    var y = anchor.y - height - 12.dp.toPx()
    if (y < 2.dp.toPx()) y = anchor.y + 12.dp.toPx()
    val corner = CornerRadius(8.dp.toPx())
    drawRoundRect(background, Offset(x, y), Size(width, height), corner)
    drawRoundRect(border, Offset(x, y), Size(width, height), corner, style = Stroke(1.dp.toPx()))
    var textY = y + padV
    layouts.forEach { layout ->
        drawText(layout, topLeft = Offset(x + padH, textY))
        textY += layout.size.height + gap
    }
}

/**
 * Time chart shared by weight and lab results: rounded ticks and grid, smooth curve with a
 * gradient area, month markers, an emphasized last point, and a bubble on touch. [dates]
 * chronological, non-empty, same size as [values]. [band] is an optional reference range
 * (null bound = open side); [pointColor]/[pointHollow] style each point; [lastLabel] is drawn
 * next to the last point while nothing is selected.
 */
@Composable
internal fun TimeChart(
    dates: List<LocalDate>,
    values: List<Double>,
    formatTick: (Double) -> String,
    bubbleLines: (Int) -> List<String>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    leftGutter: Dp = 40.dp,
    domainMin: Double? = null,
    domainMax: Double? = null,
    band: Pair<Double?, Double?>? = null,
    bandLabel: String? = null,
    curveColor: Color,
    pointColor: (Int) -> Color,
    pointHollow: (Int) -> Boolean = { false },
    lastLabel: String? = null,
) {
    val ticks = remember(values, band, domainMin, domainMax) {
        niceTicks(
            domainMin ?: minOf(values.min(), band?.first ?: values.min()),
            domainMax ?: maxOf(values.max(), band?.second ?: values.max()),
        )
    }
    val low = ticks.first()
    val high = ticks.last()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val bandColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    val bandEdge = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val labelStyle = MaterialTheme.typography.labelSmall
    val bubbleStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val reveal = rememberChartReveal()
    var selected by remember(dates) { mutableIntStateOf(-1) }
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val left = with(density) { leftGutter.toPx() }
        val right = with(density) { 8.dp.toPx() }
        val top = with(density) { 10.dp.toPx() }
        val bottom = with(density) { 22.dp.toPx() }
        val plotWidth = widthPx - left - right
        val plotHeight = heightPx - top - bottom

        fun x(index: Int): Float = left + plotWidth * timeFraction(dates, index) { it }
        fun y(value: Double): Float =
            if (high == low) top + plotHeight / 2
            else top + plotHeight * ((high - value) / (high - low)).toFloat()

        val points = values.indices.map { Offset(x(it), y(values[it])) }
        val monthTicks = remember(dates) { monthTickIndices(dates) }

        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .chartTouch(points.map { it.x }) { selected = it }
        ) {
            val tickLabelStyle = labelStyle.copy(color = labelColor)
            // Reference band, with its label inside when tall enough.
            if (band != null && (band.first != null || band.second != null)) {
                val bandTop = band.second?.let { y(it) } ?: 0f
                val bandBottom = band.first?.let { y(it) } ?: heightPx
                drawRect(bandColor, Offset(left, bandTop), Size(plotWidth, bandBottom - bandTop))
                listOf(bandTop, bandBottom).forEach { edge ->
                    drawLine(bandEdge, Offset(left, edge), Offset(left + plotWidth, edge), 1.dp.toPx())
                }
                if (bandLabel != null && bandBottom - bandTop > 20.dp.toPx()) {
                    val layout = measurer.measure(bandLabel, tickLabelStyle.copy(color = bandEdge))
                    drawText(layout, topLeft = Offset(left + 6.dp.toPx(), bandTop + 3.dp.toPx()))
                }
            }
            // Grid and value ticks.
            ticks.forEach { tick ->
                val lineY = y(tick)
                drawLine(gridColor, Offset(left, lineY), Offset(left + plotWidth, lineY), 1.dp.toPx())
                val layout = measurer.measure(formatTick(tick), tickLabelStyle)
                drawText(
                    layout,
                    topLeft = Offset(left - 6.dp.toPx() - layout.size.width, lineY - layout.size.height / 2f),
                )
            }
            // Month markers, or the window's ends when it spans less than two months.
            val axisStyle = tickLabelStyle
            if (monthTicks.size >= 2) {
                monthTicks.forEach { index ->
                    val layout = measurer.measure(DateFormats.monthShort(dates[index]), axisStyle)
                    val labelX = (x(index) - layout.size.width / 2)
                        .coerceIn(left, left + plotWidth - layout.size.width)
                    drawText(layout, topLeft = Offset(labelX, heightPx - bottom + 6.dp.toPx()))
                }
            } else {
                val firstLayout = measurer.measure(DateFormats.dayMonthYear(dates.first()), axisStyle)
                drawText(firstLayout, topLeft = Offset(left, heightPx - bottom + 6.dp.toPx()))
                if (dates.size > 1) {
                    val lastLayout = measurer.measure(DateFormats.dayMonthYear(dates.last()), axisStyle)
                    drawText(
                        lastLayout,
                        topLeft = Offset(left + plotWidth - lastLayout.size.width, heightPx - bottom + 6.dp.toPx()),
                    )
                }
            }

            // Reveals up to the canvas edge: the last point overflows the plot by its radius.
            clipRect(left = 0f, top = 0f, right = left + (plotWidth + right) * reveal, bottom = heightPx) {
                if (points.size > 1) {
                    val curve = smoothPath(points)
                    val area = Path().apply {
                        addPath(curve)
                        lineTo(points.last().x, top + plotHeight)
                        lineTo(points.first().x, top + plotHeight)
                        close()
                    }
                    drawPath(
                        area,
                        Brush.verticalGradient(
                            listOf(curveColor.copy(alpha = 0.25f), curveColor.copy(alpha = 0f)),
                            startY = top,
                            endY = top + plotHeight,
                        ),
                    )
                    drawPath(curve, curveColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                }
                // Dense histories keep only the last point; short ones show them all.
                val showAll = points.size <= 40
                points.forEachIndexed { index, center ->
                    val isLast = index == points.lastIndex
                    if (!showAll && !isLast && index != selected) return@forEachIndexed
                    val radius = if (isLast) 4.5.dp.toPx() else 3.dp.toPx()
                    val color = pointColor(index)
                    drawCircle(surface, radius + 1.5.dp.toPx(), center)
                    if (pointHollow(index)) {
                        drawCircle(color, radius, center, style = Stroke(width = 2.dp.toPx()))
                    } else {
                        drawCircle(color, radius, center)
                    }
                }
                if (lastLabel != null && selected == -1 && points.isNotEmpty()) {
                    val layout = measurer.measure(lastLabel, labelStyle.copy(color = labelColor, fontWeight = FontWeight.SemiBold))
                    val last = points.last()
                    val labelX = (last.x - layout.size.width - 8.dp.toPx()).coerceAtLeast(left)
                    val labelY = (last.y - layout.size.height - 6.dp.toPx()).coerceAtLeast(0f)
                    drawText(layout, topLeft = Offset(labelX, labelY))
                }
            }

            if (selected in points.indices) {
                val center = points[selected]
                drawLine(
                    labelColor.copy(alpha = 0.5f),
                    Offset(center.x, top),
                    Offset(center.x, top + plotHeight),
                    1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
                drawCircle(surface, 6.5.dp.toPx(), center)
                drawCircle(pointColor(selected), 5.dp.toPx(), center)
                drawChartBubble(
                    lines = bubbleLines(selected),
                    anchor = center,
                    measurer = measurer,
                    style = bubbleStyle,
                    background = surface,
                    border = gridColor,
                    textColor = onSurface,
                )
            }
        }
    }
}
