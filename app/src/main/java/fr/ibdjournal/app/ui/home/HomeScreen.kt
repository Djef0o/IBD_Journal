package fr.ibdjournal.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.domain.DoseDue
import fr.ibdjournal.app.ui.summaryText
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.calendar.CalendarUiState
import fr.ibdjournal.app.ui.calendar.CalendarViewModel
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.calendar.DiaryEditors
import fr.ibdjournal.app.ui.calendar.DiaryNoticeBar
import fr.ibdjournal.app.ui.calendar.stoolSummary
import fr.ibdjournal.app.ui.calendar.stoolTitle
import androidx.compose.material.icons.outlined.MedicalInformation
import fr.ibdjournal.app.ui.emergency.EmergencyChooserDialog
import fr.ibdjournal.app.ui.emergency.EmergencySheet
import fr.ibdjournal.app.ui.emergency.EmergencyViewModel
import fr.ibdjournal.app.ui.emergency.UrgentNeedCard
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.longestWordWidth
import fr.ibdjournal.app.domain.localDateTimeAt
import fr.ibdjournal.app.domain.dayNumberOn
import fr.ibdjournal.app.domain.isCalmSoFar
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.ongoingOn
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.labelRes
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Dashboard: day summary, quick actions, day feed and reminder. */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    quickStoolRequested: Boolean = false,
    onQuickStoolHandled: () -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel(),
    dosesViewModel: TodayDosesViewModel = hiltViewModel(),
    emergencyViewModel: EmergencyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val flares by viewModel.flares.collectAsStateWithLifecycle()
    val doses by dosesViewModel.doses.collectAsStateWithLifecycle()
    var showQuickStool by rememberSaveable { mutableStateOf(false) }
    // Asked from the home-screen button.
    LaunchedEffect(quickStoolRequested) {
        if (quickStoolRequested) {
            showQuickStool = true
            onQuickStoolHandled()
        }
    }
    var showEmergencyChooser by rememberSaveable { mutableStateOf(false) }
    var showUrgentCard by rememberSaveable { mutableStateOf(false) }
    var showEmergencySheet by rememberSaveable { mutableStateOf(false) }
    val emergencyData by emergencyViewModel.data.collectAsStateWithLifecycle()

    HomeContent(
        state = state,
        flares = flares,
        onOpenSettings = onOpenSettings,
        onAddMeal = { viewModel.addMeal(today()) },
        onAddStool = { showQuickStool = true },
        onEditMeal = viewModel::editMeal,
        onEditStool = viewModel::editStool,
        doses = doses,
        onEmergency = { showEmergencyChooser = true },
        onDose = dosesViewModel::toggle,
    )

    if (showQuickStool) {
        QuickStoolSheet(
            onDismiss = { showQuickStool = false },
            onDetails = {
                showQuickStool = false
                viewModel.addStool(today())
            },
            onSave = { type, falseUrge ->
                // A double tap must not record two stools.
                if (showQuickStool) {
                    showQuickStool = false
                    viewModel.saveQuickStool(type, falseUrge)
                }
            },
        )
    }

    if (showEmergencyChooser) {
        EmergencyChooserDialog(
            onDismiss = { showEmergencyChooser = false },
            onUrgentCard = {
                showEmergencyChooser = false
                showUrgentCard = true
            },
            onSheet = {
                showEmergencyChooser = false
                showEmergencySheet = true
            },
        )
    }
    if (showUrgentCard) UrgentNeedCard(onDismiss = { showUrgentCard = false })
    if (showEmergencySheet) EmergencySheet(data = emergencyData, onDismiss = { showEmergencySheet = false })

    DiaryNoticeBar(viewModel)
    DiaryEditors(viewModel)
}

@Composable
fun HomeContent(
    state: CalendarUiState,
    onOpenSettings: () -> Unit,
    onAddMeal: () -> Unit,
    onAddStool: () -> Unit,
    onEditMeal: (Meal) -> Unit = {},
    onEditStool: (Stool) -> Unit = {},
    doses: List<DoseDue> = emptyList(),
    onDose: (DoseDue, DoseStatus) -> Unit = { _, _ -> },
    onEmergency: () -> Unit = {},
    flares: List<Flare> = emptyList(),
) {
    val today = today()
    val ongoingFlare = flares.ongoingOn(today)
    val meals = state.mealsByDay[today].orEmpty()
    val stools = state.stoolsByDay[today].orEmpty()

    val weekStart = today.minus(6, DateTimeUnit.DAY)
    val weekStools = (0..6).flatMap { state.stoolsByDay[weekStart.plus(it, DateTimeUnit.DAY)].orEmpty() }
    val weekMeals = (0..6).flatMap { state.mealsByDay[weekStart.plus(it, DateTimeUnit.DAY)].orEmpty() }
    val weekAverage = weekStools.filter { it.isRealStool }.map { it.bristolType }.average().takeIf { !it.isNaN() }
    val dosesFirst = dosesBeforeFeed(doses)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Header(onOpenSettings = onOpenSettings, onEmergency = onEmergency)

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (ongoingFlare != null) {
                FlareCard(flare = ongoingFlare, today = today)
            }

            SummaryCard(
                stools = stools,
                meals = meals,
                calm = isCalmSoFar(stools, ongoingFlare = ongoingFlare != null),
            )

            ActionCards(onAddMeal = onAddMeal, onAddStool = onAddStool)

            if (doses.isNotEmpty() && dosesFirst) {
                DosesCard(doses = doses, onDose = onDose)
            }

            Text(
                text = stringResource(R.string.home_feed),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )

            if (meals.isEmpty() && stools.isEmpty()) {
                EmptyFeed()
            } else {
                Feed(meals = meals, stools = stools, onEditMeal = onEditMeal, onEditStool = onEditStool)
            }

            if (doses.isNotEmpty() && !dosesFirst) {
                DosesCard(doses = doses, onDose = onDose)
            }

            WeekCard(
                stools = weekStools,
                meals = weekMeals,
                average = weekAverage,
            )

            if (state.reminder.enabled) {
                ReminderCard(hour = state.reminder.hour, minute = state.reminder.minute)
            }
        }
    }
}

@Composable
private fun Header(onOpenSettings: () -> Unit, onEmergency: () -> Unit) {
    val date = DateFormats.weekdayDayMonth(today())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_greeting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = date,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        IconButton(onClick = onEmergency) {
            Icon(
                Icons.Outlined.MedicalInformation,
                contentDescription = stringResource(R.string.emergency_chooser_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.nav_settings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Reminder that a flare is in progress; informational only. */
@Composable
private fun FlareCard(flare: Flare, today: LocalDate) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = stringResource(
                R.string.flaremark_home,
                DateFormats.dayMonthYear(flare.start),
                flare.dayNumberOn(today) ?: 1,
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun SummaryCard(stools: List<Stool>, meals: List<Meal>, calm: Boolean) {
    val average = stools.filter { it.isRealStool }.map { it.bristolType }.average().takeIf { !it.isNaN() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_today).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (calm) {
                    Pill(text = stringResource(R.string.home_calm))
                }
            }
            Spacer(Modifier.height(14.dp))
            val realCount = stools.count { it.isRealStool }
            Stats(
                listOf(
                    Stat(realCount.toString(), pluralStringResource(R.plurals.stools_label, realCount, realCount)),
                    Stat(meals.size.toString(), pluralStringResource(R.plurals.meals_label, meals.size, meals.size)),
                    Stat(average?.let { formatDecimal(it) } ?: "—", stringResource(R.string.home_stat_bristol)),
                ),
            )
        }
    }
}

private data class Stat(val value: String, val label: String)

/** Figures side by side, or one per line when a column would cut a word. */
@Composable
private fun Stats(stats: List<Stat>) {
    val valueStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
    val labelStyle = MaterialTheme.typography.bodySmall
    val valueWidth = longestWordWidth(stats.map { it.value }, valueStyle)
    val labelWidth = longestWordWidth(stats.map { it.label }, labelStyle)
    val value: @Composable (Stat, Modifier) -> Unit = { stat, modifier ->
        Text(text = stat.value, style = valueStyle, modifier = modifier)
    }
    val label: @Composable (Stat, Modifier) -> Unit = { stat, modifier ->
        Text(
            text = stat.label,
            style = labelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
    BoxWithConstraints {
        val separators = (SEPARATOR_MARGIN * 2 + 1.dp) * (stats.size - 1)
        val columnWidth = (maxWidth - separators) / stats.size
        if (maxOf(valueWidth, labelWidth) <= columnWidth) {
            // Aligned at the top: a label on two lines leaves the figures level.
            Row {
                stats.forEachIndexed { index, stat ->
                    if (index > 0) VerticalSeparator(Modifier.align(Alignment.CenterVertically))
                    Column(Modifier.weight(1f)) {
                        value(stat, Modifier)
                        label(stat, Modifier)
                    }
                }
            }
        } else {
            Column {
                stats.forEach { stat ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        value(stat, Modifier.alignByBaseline().widthIn(min = valueWidth))
                        label(stat, Modifier.alignByBaseline().weight(1f))
                    }
                }
            }
        }
    }
}

private val SEPARATOR_MARGIN = 10.dp

@Composable
private fun VerticalSeparator(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(horizontal = SEPARATOR_MARGIN)
            .width(1.dp)
            .height(34.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
private fun Pill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

/**
 * True while a dose waits for an answer: the doses then come before the day feed, otherwise
 * after it. Once answered they stay in place until the screen is shown again, so that the card
 * does not slip away under the finger and a wrong answer can be corrected at once.
 */
@Composable
private fun dosesBeforeFeed(doses: List<DoseDue>): Boolean {
    val awaiting = doses.any { it.isAwaitingAnswer(now()) }
    val currentDoses by rememberUpdatedState(doses)
    var kept by remember { mutableStateOf(false) }
    LaunchedEffect(awaiting) { if (awaiting) kept = true }
    LifecycleResumeEffect(Unit) {
        kept = currentDoses.any { it.isAwaitingAnswer(now()) }
        onPauseOrDispose {}
    }
    return awaiting || kept
}

/** The two entry buttons; the icon goes above the title when it would cut a word beside it. */
@Composable
private fun ActionCards(onAddMeal: () -> Unit, onAddStool: () -> Unit) {
    val meal = stringResource(R.string.home_action_meal)
    val stool = stringResource(R.string.home_action_stool)
    val titleWidth = longestWordWidth(
        listOf(meal, stool),
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
    )
    BoxWithConstraints {
        val cardWidth = (maxWidth - ACTION_GAP) / 2
        val iconBeside = titleWidth <= cardWidth - ACTION_PADDING * 2 - ACTION_ICON - ACTION_ICON_GAP
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
        ) {
            ActionCard(
                modifier = Modifier.weight(1f),
                title = meal,
                subtitle = stringResource(R.string.home_action_meal_sub),
                icon = { Icon(Icons.Outlined.Restaurant, contentDescription = null, modifier = Modifier.size(20.dp)) },
                iconBeside = iconBeside,
                accent = MaterialTheme.colorScheme.tertiary,
                container = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                onClick = onAddMeal,
            )
            ActionCard(
                modifier = Modifier.weight(1f),
                title = stool,
                subtitle = stringResource(R.string.home_action_stool_sub),
                icon = { Icon(Icons.Outlined.WaterDrop, contentDescription = null, modifier = Modifier.size(20.dp)) },
                iconBeside = iconBeside,
                accent = MaterialTheme.colorScheme.primary,
                container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                onClick = onAddStool,
            )
        }
    }
}

private val ACTION_GAP = 12.dp
private val ACTION_PADDING = 14.dp
private val ACTION_ICON = 38.dp
private val ACTION_ICON_GAP = 10.dp

@Composable
private fun ActionCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    iconBeside: Boolean,
    accent: Color,
    container: Color,
    onClick: () -> Unit,
) {
    val badge: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(ACTION_ICON)
                .clip(RoundedCornerShape(12.dp))
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides accent
            ) { icon() }
        }
    }
    val heading: @Composable () -> Unit = {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Surface(
        onClick = onClick,
        // Same height for the cards of the row; grows with the font size.
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(ACTION_PADDING)) {
            if (iconBeside) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ACTION_ICON_GAP),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    badge()
                    heading()
                }
                Spacer(Modifier.height(8.dp))
            } else {
                badge()
                // Fixed gap, so that the titles stay level when one subtitle wraps.
                Spacer(Modifier.height(10.dp))
                heading()
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyFeed() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Text(
            text = stringResource(R.string.home_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp),
        )
    }
}

private sealed interface FeedEntry {
    val sortKey: Int

    data class MealEntry(val meal: Meal) : FeedEntry {
        override val sortKey: Int
            get() = when (meal.type) {
                MealType.BREAKFAST -> 8 * 60
                MealType.LUNCH -> 13 * 60
                MealType.SNACK -> 16 * 60
                MealType.DINNER -> 19 * 60 + 30
            }
    }

    data class StoolEntry(val stool: Stool) : FeedEntry {
        override val sortKey: Int
            get() {
                val time = localDateTimeAt(stool.createdAt)
                return time.hour * 60 + time.minute
            }
    }
}

@Composable
private fun Feed(
    meals: List<Meal>,
    stools: List<Stool>,
    onEditMeal: (Meal) -> Unit,
    onEditStool: (Stool) -> Unit,
) {
    val entries: List<FeedEntry> =
        (meals.map { FeedEntry.MealEntry(it) } + stools.map { FeedEntry.StoolEntry(it) })
            .sortedBy { it.sortKey }

    Box {
        if (entries.size > 1) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(start = 9.dp, top = 18.dp, bottom = 46.dp),
            ) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        Column {
            entries.forEach { entry ->
                FeedRow(
                    entry = entry,
                    onClick = {
                        when (entry) {
                            is FeedEntry.MealEntry -> onEditMeal(entry.meal)
                            is FeedEntry.StoolEntry -> onEditStool(entry.stool)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FeedRow(entry: FeedEntry, onClick: () -> Unit) {
    val dotColor = when (entry) {
        is FeedEntry.MealEntry -> MaterialTheme.colorScheme.tertiary
        is FeedEntry.StoolEntry -> MaterialTheme.colorScheme.primary
    }

    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight(),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick)
                .padding(bottom = 18.dp)
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = when (entry) {
                        is FeedEntry.MealEntry -> stringResource(entry.meal.type.labelRes)
                        is FeedEntry.StoolEntry -> stoolTitle(entry.stool)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val subtitle = when (entry) {
                    is FeedEntry.MealEntry -> entry.meal.summaryText()
                    is FeedEntry.StoolEntry -> stoolSummary(entry.stool)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (entry is FeedEntry.StoolEntry) {
                Text(
                    text = DateFormats.time(entry.stool.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when (entry) {
                    is FeedEntry.MealEntry -> Icon(
                        Icons.Outlined.Restaurant,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    is FeedEntry.StoolEntry -> BristolIcon(entry.stool.bristolType, Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.edit),
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun WeekCard(stools: List<Stool>, meals: List<Meal>, average: Double?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.home_week).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            // Days without a stool (type 0) and false urges are not stools.
            val realCount = stools.count { it.isRealStool }
            Stats(
                listOf(
                    Stat(realCount.toString(), pluralStringResource(R.plurals.stools_label, realCount, realCount)),
                    Stat(average?.let { formatDecimal(it) } ?: "—", stringResource(R.string.home_stat_bristol)),
                    Stat(meals.size.toString(), stringResource(R.string.home_week_meals)),
                ),
            )
        }
    }
}

@Composable
private fun ReminderCard(hour: Int, minute: Int) {
    val time = DateFormats.time(hour, minute)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.home_reminder, time),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.home_reminder_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Today's doses: quick confirmation, tapping the active status again cancels it. */
@Composable
private fun DosesCard(doses: List<DoseDue>, onDose: (DoseDue, DoseStatus) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.home_doses_title).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            doses.forEach { dose ->
                Spacer(Modifier.height(10.dp))
                // The buttons move below when the treatment does not fit beside them.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.padding(end = 8.dp)) {
                        Text(
                            text = listOf(dose.medication.name, dose.medication.dosage)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = DateFormats.time(dose.at.hour, dose.at.minute),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = dose.status == DoseStatus.TAKEN,
                            onClick = { onDose(dose, DoseStatus.TAKEN) },
                            label = { Text(stringResource(R.string.dose_taken)) },
                        )
                        FilterChip(
                            selected = dose.status == DoseStatus.MISSED,
                            onClick = { onDose(dose, DoseStatus.MISSED) },
                            label = { Text(stringResource(R.string.dose_missed)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                        )
                    }
                }
            }
        }
    }
}
