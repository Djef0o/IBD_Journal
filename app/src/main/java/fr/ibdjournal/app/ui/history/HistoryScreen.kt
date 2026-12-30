package fr.ibdjournal.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.ui.ScreenHeader
import fr.ibdjournal.app.ui.StoolCategory
import fr.ibdjournal.app.ui.WeekBars
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.covers
import fr.ibdjournal.app.ui.BigFigure
import fr.ibdjournal.app.ui.SoftCard
import fr.ibdjournal.app.ui.inset
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.theme.bristolColor
import fr.ibdjournal.app.domain.today
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.monthsUntil
import kotlinx.datetime.onDay
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth

/** The pages are the months from January 1970 through the end of the century. */
private val FIRST_MONTH = YearMonth(1970, 1)
private val MONTH_PAGES = FIRST_MONTH.monthsUntil(YearMonth(2100, 1))

private fun YearMonth.toPage(): Int = FIRST_MONTH.monthsUntil(this).coerceIn(0, MONTH_PAGES - 1)

private fun monthOf(page: Int): YearMonth = FIRST_MONTH.plus(page, DateTimeUnit.MONTH)

/** Calendar and figures of a month. A swipe or the arrows change the month. */
@Composable
fun HistoryScreen(
    onOpenDay: (LocalDate) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = today().yearMonth.toPage()) { MONTH_PAGES }
    val scope = rememberCoroutineScope()

    // From halfway through a swipe: the months around the new one load before it ends.
    LaunchedEffect(pager, viewModel) {
        snapshotFlow { pager.currentPage }.collect { viewModel.showMonth(monthOf(it)) }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = stringResource(R.string.history_title),
            overline = DateFormats.monthYear(monthOf(pager.currentPage)),
        )
        BoxWithConstraints(Modifier.weight(1f)) {
            val visibleHeight = maxHeight
            // Around the pages: the calendar stays at the same height from one month to the next.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                HorizontalPager(
                    state = pager,
                    // Swipes also work below a short month.
                    modifier = Modifier.fillMaxWidth().heightIn(min = visibleHeight),
                    verticalAlignment = Alignment.Top,
                ) { page ->
                    val month = monthOf(page)
                    // Blank rather than a month that looks empty.
                    if (state.loadedMonths?.contains(month) == true) {
                        MonthContent(
                            month = month,
                            state = state,
                            // Without animation: a tap on a moving page would only stop it.
                            onPreviousMonth = { scope.launch { pager.scrollToPage(pager.currentPage - 1) } },
                            onNextMonth = { scope.launch { pager.scrollToPage(pager.currentPage + 1) } },
                            onOpenDay = onOpenDay,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthContent(
    month: YearMonth,
    state: HistoryUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val stoolsByDay = remember(state.stoolsByDay, month) { state.stoolsByDay.filterKeys { it.yearMonth == month } }
    val realStools = remember(stoolsByDay) { stoolsByDay.values.flatten().filter { it.isRealStool } }
    val isCurrentMonth = month == today().yearMonth

    Column(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val average = if (realStools.isEmpty()) null else realStools.map { it.bristolType }.average()
        BigFigure(
            value = realStools.size.toString(),
            label = pluralStringResource(R.plurals.stools_label, realStools.size),
            details = listOfNotNull(
                if (isCurrentMonth) stringResource(R.string.history_month) else DateFormats.monthYear(month),
                average?.let { stringResource(R.string.history_avg, formatDecimal(it)) },
                // Lines only break between the two.
            ).joinToString(" · ") { it.replace(' ', '\u00A0') },
        )

        MonthCard(
            month = month,
            state = state,
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth,
            onOpenDay = onOpenDay,
        )

        if (isCurrentMonth && stoolsByDay.isNotEmpty()) {
            SoftCard {
                Text(
                    text = stringResource(R.string.history_chart_caption),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                // All the stools read: these days can start in the previous month.
                WeekBars(stoolsByDay = state.stoolsByDay, today = today(), onOpenDay = onOpenDay)
            }
        }

        RecentDays(
            stoolsByDay = stoolsByDay,
            onOpenDay = onOpenDay,
        )
    }
}

@Composable
private fun MonthCard(
    month: YearMonth,
    state: HistoryUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val firstDay = month.firstDay
    val leading = firstDay.dayOfWeek.isoDayNumber - 1
    val totalCells = leading + month.numberOfDays
    val rows = (totalCells + 6) / 7
    val today = today()
    val flareDays = remember(state.flares, month) {
        (1..month.numberOfDays).map { month.onDay(it) }.filter { date -> state.flares.any { it.covers(date) } }.toSet()
    }

    SoftCard(shape = 24.dp, padding = 14.dp) {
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
        ?: MaterialTheme.colorScheme.inset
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
                TypeMark(lastType)
            }
        }
    }
}

/** Color of the day's last stool, in dashes when it is loose: too thin for the stripes of the bars. */
@Composable
private fun TypeMark(type: Int) {
    Row(Modifier.width(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(if (type in StoolCategory.LOOSE.types) 3 else 1) {
            Box(
                Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(bristolColor(type)),
            )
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
        val label: @Composable (String) -> Unit = { text ->
            Text(text = text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        label(stringResource(R.string.history_legend))
        Spacer(Modifier.width(8.dp))
        label("0")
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
        label("7")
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
        SoftCard(shape = 20.dp, padding = 0.dp) {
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
                                .background(MaterialTheme.colorScheme.inset),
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
