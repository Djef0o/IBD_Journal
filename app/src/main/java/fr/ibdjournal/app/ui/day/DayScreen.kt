package fr.ibdjournal.app.ui.day

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.ui.summaryText
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.calendar.CalendarViewModel
import fr.ibdjournal.app.ui.calendar.DiaryEditors
import fr.ibdjournal.app.ui.calendar.DiaryNoticeBar
import fr.ibdjournal.app.ui.calendar.stoolSummary
import fr.ibdjournal.app.ui.calendar.stoolTitle
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.domain.activeOn
import fr.ibdjournal.app.domain.dayNumberOn
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.labelRes
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** One page per day since January 1, 1970, through the end of the century. */
private val DAY_PAGES = LocalDate(2100, 1, 1).toEpochDays().toInt()

private fun LocalDate.toPage(): Int = toEpochDays().toInt().coerceIn(0, DAY_PAGES - 1)

/**
 * Detail of a day: meals and stools, with add, edit and delete. A swipe or the arrows change the day.
 * Replaces the former "detailed view" (month/week/day) with a single screen
 * consistent with the rest of the application.
 */
@Composable
fun DayScreen(
    onBack: () -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val flares by viewModel.flares.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = viewModel.openedDay.toPage()) { DAY_PAGES }
    val scope = rememberCoroutineScope()

    // From halfway through a swipe: the days around the new one load before it ends.
    LaunchedEffect(pager, viewModel) {
        snapshotFlow { pager.currentPage }.collect { viewModel.showDay(LocalDate.fromEpochDays(it)) }
    }

    Column(Modifier.fillMaxSize()) {
        Header(
            date = LocalDate.fromEpochDays(pager.currentPage),
            onBack = onBack,
            // From the page being reached: quick taps each count.
            onPrevious = { scope.launch { pager.animateScrollToPage(pager.targetPage - 1) } },
            onNext = { scope.launch { pager.animateScrollToPage(pager.targetPage + 1) } },
        )
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val date = LocalDate.fromEpochDays(page)
            // Blank rather than a day that looks empty.
            if (state.loadedDays?.contains(date) == true) {
                DayContent(
                    date = date,
                    meals = state.mealsByDay[date].orEmpty(),
                    stools = state.stoolsByDay[date].orEmpty(),
                    flare = flares.activeOn(date),
                    onToday = { scope.launch { pager.animateScrollToPage(today().toPage()) } },
                    viewModel = viewModel,
                )
            } else {
                Box(Modifier.fillMaxSize())
            }
        }
    }

    DiaryNoticeBar(viewModel)
    DiaryEditors(viewModel)
}

@Composable
private fun DayContent(
    date: LocalDate,
    meals: List<Meal>,
    stools: List<Stool>,
    flare: Flare?,
    onToday: () -> Unit,
    viewModel: CalendarViewModel,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (date != today()) {
            TextButton(onClick = onToday, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.today))
            }
        }

        if (flare != null) {
            FlareChip(flare = flare, date = date)
        }

        SummaryCard(
            stools = stools,
            meals = meals,
        )

        if (date <= today()) {
            DayExtrasCard(date = date)
            DayWellbeingCard(date = date)
        }

        EntrySection(
            title = stringResource(R.string.meals_section),
            items = meals,
            onAdd = { viewModel.addMeal(date) },
        ) { meal ->
            MealRow(
                meal = meal,
                onClick = { viewModel.editMeal(meal) },
                onDelete = { viewModel.deleteMeal(meal) },
            )
        }

        EntrySection(
            title = stringResource(R.string.stools_section),
            items = stools,
            onAdd = { viewModel.addStool(date) },
        ) { stool ->
            StoolRow(
                stool = stool,
                onClick = { viewModel.editStool(stool) },
                onDelete = { viewModel.deleteStool(stool) },
            )
        }
    }
}

/** Banner shown when the day falls within a flare: day number since the start, hospitalization. */
@Composable
private fun FlareChip(flare: Flare, date: LocalDate) {
    val text = buildList {
        add(
            flare.dayNumberOn(date)?.let { stringResource(R.string.flaremark_day, it) }
                ?: stringResource(R.string.flaremark_chart_legend),
        )
        if (flare.hospitalized) add(stringResource(R.string.flaremark_hospitalized))
    }.joinToString(" · ")
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun Header(
    date: LocalDate,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.cancel),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.day_journal),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = DateFormats.weekdayDayMonth(date),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPrevious) {
            Icon(
                Icons.Outlined.ChevronLeft,
                contentDescription = stringResource(R.string.previous),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onNext) {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = stringResource(R.string.next),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryCard(stools: List<Stool>, meals: List<Meal>) {
    val average = stools.filter { it.isRealStool }.map { it.bristolType }.average().takeIf { !it.isNaN() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DayStat(
                value = stools.count { it.isRealStool }.toString(),
                label = stringResource(R.string.stools_section),
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(32.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            DayStat(
                value = meals.size.toString(),
                label = stringResource(R.string.meals_section),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            )
            Box(
                Modifier
                    .width(1.dp)
                    .height(32.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
            DayStat(
                value = average?.let { formatDecimal(it) } ?: "—",
                label = stringResource(R.string.home_stat_bristol),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            )
        }
    }
}

@Composable
private fun DayStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionHeader(title: String, addLabel: String, onAdd: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAdd) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(addLabel)
        }
    }
}

@Composable
private fun ListCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column { content() }
    }
}

@Composable
private fun EmptyCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Text(
            text = stringResource(R.string.empty_day),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/** Section with an add button, an empty card or a list of [row] separated by dividers. */
@Composable
private fun <T> EntrySection(
    title: String,
    items: List<T>,
    onAdd: () -> Unit,
    row: @Composable (T) -> Unit,
) {
    SectionHeader(title = title, addLabel = stringResource(R.string.add), onAdd = onAdd)
    if (items.isEmpty()) {
        EmptyCard()
    } else {
        ListCard {
            items.forEachIndexed { index, item ->
                row(item)
                if (index != items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
        }
    }
}

/** Tappable row: coloured icon box, title, one-line subtitle, delete on the right. */
@Composable
private fun EntryRow(
    iconBackground: Color,
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun MealRow(meal: Meal, onClick: () -> Unit, onDelete: () -> Unit) {
    EntryRow(
        iconBackground = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
        icon = {
            Icon(
                Icons.Outlined.Restaurant,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
        },
        title = stringResource(meal.type.labelRes),
        subtitle = meal.summaryText(),
        onClick = onClick,
        onDelete = onDelete,
    )
}

@Composable
private fun StoolRow(stool: Stool, onClick: () -> Unit, onDelete: () -> Unit) {
    EntryRow(
        iconBackground = MaterialTheme.colorScheme.surfaceVariant,
        icon = { BristolIcon(stool.bristolType, Modifier.size(28.dp)) },
        title = stoolTitle(stool),
        subtitle = DateFormats.time(stool.createdAt) + " · " + stoolSummary(stool),
        onClick = onClick,
        onDelete = onDelete,
    )
}
