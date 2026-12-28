package fr.ibdjournal.app.ui.analysis

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.StoolSpan
import fr.ibdjournal.app.domain.TrendStep
import fr.ibdjournal.app.domain.shareOf
import fr.ibdjournal.app.domain.stoolSpans
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.BorderedCard
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.StoolCategory
import fr.ibdjournal.app.ui.WeekBars
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.theme.bristolColor
import kotlin.math.ceil
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

private val CHART_HEIGHT = 132.dp

/** Weeks of the chosen month, below the months. */
private val DETAIL_HEIGHT = 84.dp

/**
 * The whole period at a glance: one bar per week, or per month for a long history ([step]), as
 * high as the stools per logged day. A tap on a month shows its weeks, on a week its days, on a
 * day opens it.
 *
 * [history] holds all the stools: the first week or month can start before the period.
 */
@Composable
internal fun TrendChart(
    history: List<Stool>,
    step: TrendStep,
    periodDays: Int,
    flares: List<Flare>,
    onOpenDay: (LocalDate) -> Unit,
    today: LocalDate = today(),
) {
    val from = today.minus(periodDays - 1, DateTimeUnit.DAY)
    val spans = remember(history, step, from, today) { stoolSpans(history, step, from, today) }
    // First day of the chosen bars; kept while a day is open.
    var openMonth by rememberSaveable { mutableStateOf<Long?>(null) }
    var openWeek by rememberSaveable { mutableStateOf<Long?>(null) }
    val month = if (step == TrendStep.MONTH) spans.startingOn(openMonth) else null
    val weeks = remember(history, step, spans, month?.first, today) {
        when {
            step == TrendStep.WEEK -> spans
            month != null -> stoolSpans(history, TrendStep.WEEK, month.first, minOf(month.last, today))
            else -> emptyList()
        }
    }
    val week = weeks.startingOn(openWeek)
    val onWeek = { span: StoolSpan -> openWeek = span.first.toEpochDays().takeUnless { it == openWeek } }

    BorderedCard {
        Text(
            text = stringResource(R.string.analysis_daily),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(if (step == TrendStep.MONTH) R.string.trends_monthly else R.string.trends_weekly),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = DateFormats.monthRange(spans.first().first, today),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        SpanBars(
            spans = spans,
            step = step,
            selected = if (step == TrendStep.MONTH) month else week,
            flares = flares,
            today = today,
            height = CHART_HEIGHT,
            onSelect = { span ->
                if (step == TrendStep.MONTH) {
                    openMonth = span.first.toEpochDays().takeUnless { it == openMonth }
                    openWeek = null
                } else {
                    onWeek(span)
                }
            },
        )
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)

        if (month != null) {
            SpanSummary(month, TrendStep.MONTH)
            Spacer(Modifier.height(10.dp))
            SpanBars(
                spans = weeks,
                step = TrendStep.WEEK,
                selected = week,
                flares = flares,
                today = today,
                height = DETAIL_HEIGHT,
                onSelect = onWeek,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (week != null) {
            val byDay = remember(history, week.first) {
                history.filter { it.date in week.first..week.last }.groupBy { it.date }
            }
            // Below the bars, the days can be under the bottom of the screen.
            val bringIntoView = remember { BringIntoViewRequester() }
            LaunchedEffect(week.first) {
                withFrameNanos {}
                bringIntoView.bringIntoView()
            }
            Column(Modifier.bringIntoViewRequester(bringIntoView)) {
                SpanSummary(week, TrendStep.WEEK)
                Spacer(Modifier.height(8.dp))
                WeekBars(stoolsByDay = byDay, today = today, onOpenDay = onOpenDay, lastDay = week.last)
            }
        } else {
            Text(
                text = stringResource(
                    if (step == TrendStep.MONTH && month == null) R.string.trends_month_hint else R.string.trends_week_hint
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
        ChartLegend(showFlare = flares.any { it.shareOf(spans.first().first, spans.last().last, today) != null })
    }
}

private fun List<StoolSpan>.startingOn(epochDay: Long?): StoolSpan? = find { it.first.toEpochDays() == epochDay }

/** Dates and figures of the chosen week or month. */
@Composable
private fun SpanSummary(span: StoolSpan, step: TrendStep) {
    Text(
        text = span.title(step),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        // Lines only break between two figures.
        text = span.figures().joinToString(" · ") { it.replace(' ', '\u00A0') },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun StoolSpan.title(step: TrendStep): String =
    if (step == TrendStep.MONTH) DateFormats.monthRange(first, first)
    else DateFormats.dayMonth(first) + " – " + DateFormats.dayMonthInline(last)

@Composable
private fun StoolSpan.figures(): List<String> {
    val average = perDay ?: return listOf(stringResource(R.string.history_no_entry))
    return listOfNotNull(
        stringResource(R.string.trends_per_day, formatDecimal(average)),
        pluralStringResource(R.plurals.stools_count, count, count),
        averageBristol?.let { stringResource(R.string.history_avg, formatDecimal(it)) },
        pluralStringResource(R.plurals.trends_days_logged, loggedDays, loggedDays),
        if (bloodDays > 0) pluralStringResource(R.plurals.trends_blood_days, bloodDays, bloodDays) else null,
    )
}

@Composable
private fun SpanBars(
    spans: List<StoolSpan>,
    step: TrendStep,
    selected: StoolSpan?,
    flares: List<Flare>,
    today: LocalDate,
    height: Dp,
    onSelect: (StoolSpan) -> Unit,
) {
    val ticks = remember(spans) { gridTicks(ceil(spans.maxOf { it.perDay ?: 0.0 }).toInt().coerceAtLeast(1)) }
    val labels = remember(spans, step) { axisLabels(spans, step) }
    // Taller with a large font, so that the scale fits.
    val lineHeight = with(LocalDensity.current) { MaterialTheme.typography.labelSmall.lineHeight.toDp() }
    val barHeight = maxOf(height, lineHeight * ticks.size)
    Row(verticalAlignment = Alignment.Top) {
        AxisLabels(ticks, barHeight)
        spans.forEachIndexed { index, span ->
            SpanColumn(
                span = span,
                description = (listOf(span.title(step)) + span.figures()).joinToString(", "),
                label = labels[index],
                ticks = ticks,
                flareShares = flares.mapNotNull { it.shareOf(span.first, span.last, today) },
                selected = span === selected,
                dimmed = selected != null && span !== selected,
                height = barHeight,
                onClick = { onSelect(span) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SpanColumn(
    span: StoolSpan,
    description: String,
    label: String?,
    ticks: List<Int>,
    flareShares: List<ClosedFloatingPointRange<Float>>,
    selected: Boolean,
    dimmed: Boolean,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha = if (dimmed) 0.45f else 1f
    val flareColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val ringColor = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            },
    ) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(BAR_TOP + height)
                .drawBehind {
                    flareShares.forEach { share ->
                        drawRect(
                            flareColor,
                            Offset(size.width * share.start, 0f),
                            Size(size.width * (share.endInclusive - share.start), size.height),
                        )
                    }
                    val top = BAR_TOP.toPx()
                    val unit = (size.height - top) / ticks.last()
                    ticks.forEach { tick ->
                        if (tick == 0) return@forEach
                        val y = size.height - tick * unit
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }

                    val barWidth = (size.width * 0.76f).coerceAtMost(26.dp.toPx())
                    val left = (size.width - barWidth) / 2
                    val total = ((span.perDay ?: 0.0) * unit).toFloat()
                    if (total > 0f) {
                        val radius = CornerRadius(7.dp.toPx().coerceAtMost(barWidth / 3))
                        val outline = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    Rect(left, size.height - total, left + barWidth, size.height),
                                    topLeft = radius,
                                    topRight = radius,
                                )
                            )
                        }
                        clipPath(outline) {
                            var bottom = size.height
                            StoolCategory.entries.forEach { category ->
                                val part = (span.perDay(category.types) * unit).toFloat()
                                drawRect(category.color, Offset(left, bottom - part), Size(barWidth, part), alpha)
                                bottom -= part
                            }
                        }
                    }
                    if (span.bloodDays > 0) {
                        val dot = (BLOOD_DOT.toPx() / 2).coerceAtMost(size.width / 2.5f)
                        drawCircle(bristolColor(0), dot, Offset(size.width / 2, BLOOD_DOT.toPx() / 2), alpha)
                    }
                    if (selected) {
                        val outset = 1.5.dp.toPx()
                        drawRoundRect(
                            ringColor,
                            Offset(left - outset, top - outset),
                            Size(barWidth + 2 * outset, size.height - top + 2 * outset),
                            CornerRadius(8.dp.toPx().coerceAtMost(barWidth / 2)),
                            style = Stroke(1.5.dp.toPx()),
                        )
                    }
                },
        )
        Text(
            text = label.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier
                .padding(top = 4.dp)
                .wrapContentWidth(Alignment.Start, unbounded = true),
        )
    }
}

/**
 * Labels below the bars, spaced far enough apart to stay readable: the month in the week that holds
 * its 1st, some months within a year, and only the years of a longer history.
 */
private fun axisLabels(spans: List<StoolSpan>, step: TrendStep): List<String?> {
    if (step == TrendStep.WEEK) {
        // The weeks of one month: their first day.
        if (spans.size <= 6) return spans.map { it.first.day.toString() }
        return spans.map { span -> if (span.last.day <= 7) DateFormats.monthShort(span.last) else null }
    }
    if (spans.size > 12) return spans.map { span -> span.first.year.toString().takeIf { span.first.month.ordinal == 0 } }
    return spans.mapIndexed { index, span -> if (index % 2 == 0) DateFormats.monthShort(span.first) else null }
}
