package fr.ibdjournal.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.QuickEntry
import fr.ibdjournal.app.R
import fr.ibdjournal.app.ui.rememberSaveFeedback
import fr.ibdjournal.app.ui.WeekBars
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.domain.DoseDue
import fr.ibdjournal.app.ui.CardTitle
import fr.ibdjournal.app.ui.calendar.CalendarUiState
import fr.ibdjournal.app.ui.calendar.CalendarViewModel
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.DayFeed
import fr.ibdjournal.app.ui.calendar.DiaryEditors
import fr.ibdjournal.app.ui.calendar.DiaryNoticeBar
import androidx.compose.material.icons.outlined.MedicalInformation
import fr.ibdjournal.app.ui.emergency.EmergencyChooserDialog
import fr.ibdjournal.app.ui.emergency.EmergencySheet
import fr.ibdjournal.app.ui.emergency.EmergencyViewModel
import fr.ibdjournal.app.ui.emergency.UrgentNeedCard
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.longestWordWidth
import fr.ibdjournal.app.domain.dayNumberOn
import fr.ibdjournal.app.domain.isCalmSoFar
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.ongoingOn
import fr.ibdjournal.app.domain.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Dashboard: day summary, quick actions, day feed and reminder. */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    quickEntry: QuickEntry? = null,
    onQuickEntryHandled: () -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel(),
    dosesViewModel: TodayDosesViewModel = hiltViewModel(),
    emergencyViewModel: EmergencyViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val flares by viewModel.flares.collectAsStateWithLifecycle()
    val doses by dosesViewModel.doses.collectAsStateWithLifecycle()
    var showQuickStool by rememberSaveable { mutableStateOf(false) }
    val saveFeedback = rememberSaveFeedback()
    // Asked from outside the app.
    LaunchedEffect(quickEntry) {
        when (quickEntry) {
            null -> return@LaunchedEffect
            QuickEntry.STOOL -> showQuickStool = true
            QuickEntry.MEAL -> {
                showQuickStool = false
                viewModel.addMealNow()
            }
        }
        onQuickEntryHandled()
    }
    var showEmergencyChooser by rememberSaveable { mutableStateOf(false) }
    var showUrgentCard by rememberSaveable { mutableStateOf(false) }
    var showEmergencySheet by rememberSaveable { mutableStateOf(false) }
    val emergencyData by emergencyViewModel.data.collectAsStateWithLifecycle()

    HomeContent(
        state = state,
        flares = flares,
        onOpenSettings = onOpenSettings,
        onOpenDay = onOpenDay,
        onAddMeal = { viewModel.addMeal(today()) },
        onAddStool = { showQuickStool = true },
        onEditMeal = viewModel::editMeal,
        onEditStool = viewModel::editStool,
        doses = doses,
        onEmergency = { showEmergencyChooser = true },
        onDose = { dose, status ->
            // Tapping the chosen answer again clears it.
            if (dose.status != status) saveFeedback()
            dosesViewModel.toggle(dose, status)
        },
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
                    saveFeedback()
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
    onOpenDay: (LocalDate) -> Unit,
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

    val dosesFirst = dosesBeforeFeed(doses)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Header(onOpenSettings = onOpenSettings, onEmergency = onEmergency)

        // Nothing until the journal is read: "0 stools" would be wrong.
        if (state.loadedDays != null) Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (ongoingFlare != null) {
                FlareCard(flare = ongoingFlare, today = today)
            }

            TodaySummary(
                stoolsByDay = state.stoolsByDay,
                mealsByDay = state.mealsByDay,
                today = today,
                calm = isCalmSoFar(stools, ongoingFlare = ongoingFlare != null),
                onOpenDay = onOpenDay,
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
                DayFeed(meals = meals, stools = stools, onEditMeal = onEditMeal, onEditStool = onEditStool)
            }

            if (doses.isNotEmpty() && !dosesFirst) {
                DosesCard(doses = doses, onDose = onDose)
            }

            if (state.reminder.enabled) {
                ReminderCard(hour = state.reminder.hour, minute = state.reminder.minute)
            }
        }
    }
}

/** The date in small, unlike the title of the other screens: today's count is what stands out. */
@Composable
private fun Header(onOpenSettings: () -> Unit, onEmergency: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = DateFormats.weekdayDayMonth(today()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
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
                contentDescription = stringResource(R.string.settings),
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

/** Today's count in large, then the last 7 days in bars and their figures. */
@Composable
private fun TodaySummary(
    stoolsByDay: Map<LocalDate, List<Stool>>,
    mealsByDay: Map<LocalDate, List<Meal>>,
    today: LocalDate,
    calm: Boolean,
    onOpenDay: (LocalDate) -> Unit,
) {
    val week = (0..6).map { today.minus(it, DateTimeUnit.DAY) }
    // Days without a stool (type 0) and false urges are not stools.
    val stools = week.flatMap { stoolsByDay[it].orEmpty() }.filter { it.isRealStool }
    val todayCount = stools.count { it.date == today }
    val meals = week.sumOf { mealsByDay[it].orEmpty().size }
    Column(Modifier.padding(horizontal = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = todayCount.toString(),
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(R.plurals.stools_today, todayCount),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (calm) {
                    Text(
                        text = stringResource(R.string.home_calm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        WeekBars(stoolsByDay = stoolsByDay, today = today, onOpenDay = onOpenDay)
        Spacer(Modifier.height(10.dp))
        Text(
            text = listOfNotNull(
                stringResource(R.string.widget_week_title),
                pluralStringResource(R.plurals.stools_count, stools.size, stools.size),
                if (stools.isEmpty()) null
                else stringResource(R.string.history_avg, formatDecimal(stools.map { it.bristolType }.average())),
                pluralStringResource(R.plurals.meals_count, meals, meals),
                // Lines only break between two figures.
            ).joinToString(" · ") { it.replace(' ', '\u00A0') },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/** The two entry buttons; the "+" goes above the title when it would cut a word beside it. */
@Composable
private fun ActionCards(onAddMeal: () -> Unit, onAddStool: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val meal = stringResource(R.string.home_action_meal)
    val stool = stringResource(R.string.home_action_stool)
    val titleWidth = longestWordWidth(
        listOf(meal, stool),
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
    )
    BoxWithConstraints {
        val cardWidth = (maxWidth - ACTION_GAP) / 2
        val iconBeside = titleWidth <= cardWidth - ACTION_PADDING * 2 - ACTION_ICON - ACTION_ICON_GAP
        Row(horizontalArrangement = Arrangement.spacedBy(ACTION_GAP)) {
            ActionCard(meal, iconBeside, colors.tertiaryContainer, colors.onTertiaryContainer, onAddMeal, Modifier.weight(1f))
            ActionCard(stool, iconBeside, colors.primaryContainer, colors.onPrimaryContainer, onAddStool, Modifier.weight(1f))
        }
    }
}

private val ACTION_GAP = 12.dp
private val ACTION_PADDING = 14.dp
private val ACTION_ICON = 22.dp
private val ACTION_ICON_GAP = 8.dp

@Composable
private fun ActionCard(
    title: String,
    iconBeside: Boolean,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label: @Composable () -> Unit = {
        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.add), modifier = Modifier.size(ACTION_ICON))
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
    ) {
        if (iconBeside) {
            Row(
                modifier = Modifier.padding(horizontal = ACTION_PADDING, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(ACTION_ICON_GAP, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) { label() }
        } else {
            Column(
                modifier = Modifier.padding(ACTION_PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { label() }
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
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    ) {
        Column(Modifier.padding(18.dp)) {
            CardTitle(stringResource(R.string.home_doses_title))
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
