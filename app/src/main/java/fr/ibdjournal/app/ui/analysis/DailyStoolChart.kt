package fr.ibdjournal.app.ui.analysis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.covers
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.theme.bristolColor
import fr.ibdjournal.app.domain.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Minimum days displayed, even with a shorter history. */
private const val MIN_DAYS = 14
private val BAR_WIDTH = 22.dp
private val BAR_SPACING = 6.dp
private val BAR_AREA_HEIGHT = 132.dp
private val BLOOD_DOT = 7.dp

/** Categories stacked from bottom to top; type 0 ("no stool") is not a stool. */
private enum class StoolCategory(val types: IntRange, val legendRes: Int) {
    HARD(1..2, R.string.analysis_legend_hard),
    NORMAL(3..4, R.string.analysis_legend_normal),
    LOOSE(5..7, R.string.analysis_legend_loose);

    val color: Color get() = bristolColor(types.first)
}

private class DayBar(val date: LocalDate, val stools: List<Stool>, val flare: Boolean) {
    val counts: Map<StoolCategory, Int> = StoolCategory.entries.associateWith { category ->
        stools.count { it.bristolType in category.types }
    }
    val total: Int = counts.values.sum()
    val blood: Boolean = stools.any { it.bloodLevel > 0 }
}

/**
 * Stools per day over the last [periodDays]: stacked bars by Bristol category, red dot
 * if blood was reported. The chart opens on today and scrolls into the past;
 * tapping a bar shows the day's detail. The scale is that of the entire period,
 * so that a bar's height does not change while scrolling.
 */
@Composable
fun DailyStoolChart(
    stools: List<Stool>,
    periodDays: Int,
    flares: List<Flare> = emptyList(),
    today: LocalDate = today(),
) {
    // From most recent to oldest: the reversed LazyRow starts on the right, on today.
    val days = remember(stools, periodDays, flares, today) {
        val byDate = stools.groupBy { it.date }
        val first = today.minus(periodDays.coerceAtLeast(MIN_DAYS) - 1, DateTimeUnit.DAY)
        generateSequence(today) { it.minus(1, DateTimeUnit.DAY) }
            .takeWhile { it >= first }
            .map { DayBar(it, byDate[it].orEmpty(), flares.any { flare -> flare.covers(it) }) }
            .toList()
    }
    val max = remember(days) { days.maxOf { it.total }.coerceAtLeast(1) }
    // Whole-number gridlines, at most four above zero.
    val gridTicks = remember(max) {
        val step = when {
            max <= 4 -> 1
            max <= 8 -> 2
            else -> (max + 3) / 4
        }
        ((0..max step step) + max).distinct().sorted()
    }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val listState = rememberLazyListState()
    // Months of the visible bars, recomputed while scrolling.
    val visibleMonths by remember(days) {
        derivedStateOf {
            val visible = listState.layoutInfo.visibleItemsInfo
            // The layout may still be that of a longer list.
            val newest = days[(visible.minOfOrNull { it.index } ?: 0).coerceAtMost(days.lastIndex)].date
            val oldest = days[(visible.maxOfOrNull { it.index } ?: 0).coerceAtMost(days.lastIndex)].date
            DateFormats.monthRange(oldest, newest)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.analysis_daily),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.analysis_daily_period),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = visibleMonths,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.Top) {
                // Scale markers, top to bottom.
                Column(
                    modifier = Modifier
                        .padding(top = BLOOD_DOT + 6.dp, end = 6.dp)
                        .height(BAR_AREA_HEIGHT),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    gridTicks.asReversed().forEach { AxisLabel(it.toString()) }
                }
                LazyRow(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    reverseLayout = true,
                    horizontalArrangement = Arrangement.spacedBy(BAR_SPACING),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    itemsIndexed(days, key = { _, day -> day.date.toEpochDays() }) { index, day ->
                        DayColumn(
                            day = day,
                            max = max,
                            gridTicks = gridTicks,
                            selected = day.date == selected,
                            dimmed = selected != null && day.date != selected,
                            isToday = day.date == today,
                            prevFlare = index < days.lastIndex && days[index + 1].flare,
                            nextFlare = index > 0 && days[index - 1].flare,
                            onClick = { selected = day.date.takeUnless { it == selected } },
                            showMonth = day.date.day == 1,
                            modifier = Modifier.width(BAR_WIDTH),
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            val detail = selected?.let { date -> days.first { it.date == date } }
            if (detail == null) {
                Text(
                    text = stringResource(R.string.analysis_daily_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                DayDetail(detail)
            }

            Spacer(Modifier.height(12.dp))
            Legend(showFlare = days.any { it.flare })
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DayColumn(
    day: DayBar,
    max: Int,
    gridTicks: List<Int>,
    selected: Boolean,
    dimmed: Boolean,
    isToday: Boolean,
    prevFlare: Boolean,
    nextFlare: Boolean,
    onClick: () -> Unit,
    showMonth: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha = if (dimmed) 0.45f else 1f
    val flareColor = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val ringColor = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val spacing = BAR_SPACING
    val emphasized = selected || isToday
    Column(
        modifier = modifier
            .drawBehind {
                // Flare band joined across adjacent days, rounded at the run's ends.
                if (day.flare) {
                    val half = spacing.toPx() / 2
                    val radius = 8.dp.toPx()
                    val startRadius = if (prevFlare) 0f else radius
                    val endRadius = if (nextFlare) 0f else radius
                    val band = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = -half,
                                top = 0f,
                                right = size.width + half,
                                bottom = size.height,
                                topLeftCornerRadius = CornerRadius(startRadius),
                                bottomLeftCornerRadius = CornerRadius(startRadius),
                                topRightCornerRadius = CornerRadius(endRadius),
                                bottomRightCornerRadius = CornerRadius(endRadius),
                            )
                        )
                    }
                    drawPath(band, flareColor)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(BLOOD_DOT), contentAlignment = Alignment.Center) {
            if (day.blood) {
                Box(
                    Modifier
                        .size(BLOOD_DOT)
                        .clip(CircleShape)
                        .background(bristolColor(0).copy(alpha = alpha))
                        .border(1.dp, surface, CircleShape),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BAR_AREA_HEIGHT)
                .drawBehind {
                    val half = spacing.toPx() / 2
                    gridTicks.forEach { tick ->
                        if (tick == 0) return@forEach
                        val lineY = size.height * (1f - tick.toFloat() / max)
                        drawLine(gridColor, Offset(-half, lineY), Offset(size.width + half, lineY), 1.dp.toPx())
                    }
                    if (emphasized) {
                        drawRoundRect(
                            ringColor,
                            Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                            Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                            CornerRadius(8.dp.toPx()),
                            style = Stroke(1.5.dp.toPx()),
                        )
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (day.total > 0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(BAR_AREA_HEIGHT * (day.total.toFloat() / max))
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)),
                ) {
                    // From top to bottom: soft, normal, hard.
                    StoolCategory.entries.reversed().forEach { category ->
                        val count = day.counts.getValue(category)
                        if (count > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(count.toFloat())
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                category.color.copy(alpha = alpha),
                                                category.color.copy(alpha = alpha * 0.72f),
                                            )
                                        )
                                    ),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = DateFormats.weekdayNarrow(day.date.dayOfWeek),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            color = if (emphasized) ringColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = day.date.day.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            color = if (emphasized) ringColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Month marker on the 1st of the month (the header always shows the visible month).
        Text(
            text = if (showMonth) DateFormats.monthShort(day.date) else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier.wrapContentWidth(unbounded = true),
        )
    }
}

@Composable
private fun DayDetail(day: DayBar) {
    val real = day.stools.filter { it.isRealStool }
    Column {
        Text(
            text = DateFormats.weekdayDayMonth(day.date),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        val summary = buildList {
            add(
                if (real.isEmpty()) {
                    stringResource(R.string.history_no_entry)
                } else {
                    pluralStringResource(R.plurals.stools_count, real.size, real.size)
                }
            )
            if (real.isNotEmpty()) {
                add(stringResource(R.string.analysis_detail_types, real.joinToString(", ") { it.bristolType.toString() }))
            }
            // Number of false urges of the day: a sign of flare-up, outside the stool count.
            val falseUrges = day.stools.count { it.falseUrge }
            if (falseUrges > 0) add(pluralStringResource(R.plurals.false_urge_count, falseUrges, falseUrges))
            if (day.blood) add(stringResource(R.string.stool_flag_blood))
        }
        Text(
            text = summary.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(showFlare: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        StoolCategory.entries.forEach { category ->
            LegendItem(category.color, stringResource(category.legendRes), square = true)
        }
        LegendItem(bristolColor(0), stringResource(R.string.analysis_legend_blood), square = false)
        if (showFlare) {
            LegendItem(
                MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
                stringResource(R.string.flaremark_chart_legend),
                square = true,
            )
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String, square: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(9.dp)
                .clip(if (square) RoundedCornerShape(2.dp) else CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
