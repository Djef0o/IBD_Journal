package fr.ibdjournal.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.covers
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.theme.bristolColor
import fr.ibdjournal.app.domain.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.onDay
import kotlinx.datetime.yearMonth

@Composable
fun HistoryScreen(
    onOpenDay: (LocalDate) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HistoryContent(
        state = state,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onOpenDay = onOpenDay,
    )
}

@Composable
fun HistoryContent(
    state: HistoryUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val monthLabel = DateFormats.monthYear(state.month)

    val monthStools = state.stoolsByDay.values.flatten()
    val average = monthStools.filter { it.isRealStool }.map { it.bristolType }.average().takeIf { !it.isNaN() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MonthCard(
                state = state,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onOpenDay = onOpenDay,
            )

            StatsCard(
                stools = monthStools,
                average = average,
                showLastWeek = state.month == today().yearMonth,
                stoolsByDay = state.stoolsByDay,
            )

            RecentDays(
                stoolsByDay = state.stoolsByDay,
                onOpenDay = onOpenDay,
            )
        }
    }
}

@Composable
private fun MonthCard(
    state: HistoryUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val month = state.month
    val firstDay = month.firstDay
    val leading = firstDay.dayOfWeek.isoDayNumber - 1
    val totalCells = leading + month.numberOfDays
    val rows = (totalCells + 6) / 7
    val today = today()
    val flareDays = remember(state.flares, month) {
        (1..month.numberOfDays).map { month.onDay(it) }.filter { date -> state.flares.any { it.covers(date) } }.toSet()
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.previous))
                }
                Text(
                    text = DateFormats.monthYear(month),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = stringResource(R.string.next))
                }
            }

            Row(Modifier.fillMaxWidth()) {
                DateFormats.weekdaysNarrow.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))

            for (row in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (column in 0 until 7) {
                        val cellIndex = row * 7 + column
                        val dayNumber = cellIndex - leading + 1
                        if (dayNumber in 1..month.numberOfDays) {
                            val date = month.onDay(dayNumber)
                            DayCell(
                                date = date,
                                stools = state.stoolsByDay[date].orEmpty(),
                                isToday = date == today,
                                isFlare = date in flareDays,
                                onClick = { onOpenDay(date) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Legend()
            Spacer(Modifier.height(4.dp))
            MarksLegend(showFlare = flareDays.isNotEmpty())
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.history_legend_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    stools: List<Stool>,
    isToday: Boolean,
    isFlare: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val realStools = stools.filter { it.isRealStool }
    // A false urge does not hide the consistency of the day's last stool.
    val lastType = (realStools.ifEmpty { stools }).maxByOrNull { it.createdAt }?.bristolType
    val hasBlood = stools.any { it.bloodLevel > 0 }
    val dayColor = lastType?.let { bristolColor(it) }
    val shape = RoundedCornerShape(11.dp)
    val background = dayColor?.copy(alpha = 0.16f)
        ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val border = if (isToday) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) else null
    // Two lines of text and the color bar: the cell grows with the font size. Summed from the
    // real line heights, because Android enlarges small text more than large text.
    val typography = MaterialTheme.typography
    val height = with(LocalDensity.current) {
        typography.labelSmall.lineHeight.toDp() + typography.titleSmall.lineHeight.toDp() + 12.dp
    }.coerceAtLeast(48.dp)
    val fullDate = DateFormats.fullDate(date)
    val description = listOfNotNull(
        if (isFlare) stringResource(R.string.flaremark_day_desc, fullDate) else fullDate,
        if (lastType == null) {
            stringResource(R.string.history_no_entry)
        } else {
            pluralStringResource(R.plurals.stools_count, realStools.size, realStools.size)
        },
        if (realStools.isEmpty()) null else stringResource(R.string.history_day_last_type, lastType ?: 0),
        if (hasBlood) stringResource(R.string.stool_flag_blood) else null,
    ).joinToString(", ")

    Box(
        modifier = modifier
            .padding(2.dp)
            .height(height)
            .clip(shape)
            .background(background)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (isFlare) FlareMark(Modifier.align(Alignment.TopCenter))
        if (hasBlood) BloodDot(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 5.dp))
        Column(
            modifier = Modifier.clearAndSetSemantics {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = date.day.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (lastType != null) {
                Text(
                    text = realStools.size.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    Modifier
                        .width(16.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(bristolColor(lastType)),
                )
            }
        }
    }
}

@Composable
private fun BloodDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(bristolColor(0)),
    )
}

/** Thin bar along the top edge of a flare day: adjacent days read as one continuous stretch. */
@Composable
private fun FlareMark(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
    )
}

/** What the number, the red dot and the top bar of a day mean. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarksLegend(showFlare: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LegendText(stringResource(R.string.history_count_legend))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BloodDot()
            Spacer(Modifier.width(6.dp))
            LegendText(stringResource(R.string.analysis_legend_blood))
        }
        if (showFlare) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(16.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                )
                Spacer(Modifier.width(6.dp))
                LegendText(stringResource(R.string.flaremark_legend))
            }
        }
    }
}

@Composable
private fun LegendText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Legend() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.history_legend),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))
        for (type in 0..7) {
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(bristolColor(type)),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = "7",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatsCard(
    stools: List<Stool>,
    average: Double?,
    showLastWeek: Boolean,
    stoolsByDay: Map<LocalDate, List<Stool>>,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.history_month).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stools.count { it.isRealStool }.let { pluralStringResource(R.plurals.history_month_stools, it, it) },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                // Neutral colors: the average is a figure, not a verdict.
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = stringResource(
                            R.string.history_avg,
                            average?.let { formatDecimal(it) } ?: "—",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            if (showLastWeek && stools.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.history_chart_caption),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val today = today()
                val days = (6 downTo 0).map { offset -> today.minus(offset, DateTimeUnit.DAY) }
                val counts = days.map { date -> stoolsByDay[date].orEmpty().count { it.isRealStool } }
                val max = counts.max().coerceAtLeast(1)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    days.forEachIndexed { index, date ->
                        val count = counts[index]
                        val dayStools = stoolsByDay[date].orEmpty()
                        val color = dayStools.maxByOrNull { it.createdAt }?.let { bristolColor(it.bristolType) }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (count == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            // Fixed-height bar area: the day label always has room.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(if (count == 0) 3.dp else (8 + 32 * count / max).dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            color
                                                ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        ),
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = "${DateFormats.weekdayNarrow(date.dayOfWeek)} ${date.day}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentDays(
    stoolsByDay: Map<LocalDate, List<Stool>>,
    onOpenDay: (LocalDate) -> Unit,
) {
    val days = stoolsByDay.entries
        .filter { it.value.isNotEmpty() }
        .sortedByDescending { it.key }
        .take(5)

    if (days.isEmpty()) return

    Column {
        Text(
            text = stringResource(R.string.history_recent),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                days.forEachIndexed { index, (date, stools) ->
                    val stool = stools.maxByOrNull { it.createdAt } ?: return@forEachIndexed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDay(date) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            BristolIcon(stool.bristolType, Modifier.size(26.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = DateFormats.weekdayDayMonth(date),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stools.count { it.isRealStool }.let { pluralStringResource(R.plurals.stools_count, it, it) } +
                                    " · " + stringResource(R.string.analysis_type, stool.bristolType),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = DateFormats.time(stool.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (index != days.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 56.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }
                }
            }
        }
    }
}
