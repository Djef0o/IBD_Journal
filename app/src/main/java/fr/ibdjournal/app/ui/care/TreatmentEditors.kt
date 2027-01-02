package fr.ibdjournal.app.ui.care

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.CheckupType
import fr.ibdjournal.app.data.model.DEFAULT_LOW_STOCK_DOSES
import fr.ibdjournal.app.data.model.DEFAULT_REFILL_HOUR
import fr.ibdjournal.app.data.model.DEFAULT_REFILL_LEAD_DAYS
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RefillBasis
import fr.ibdjournal.app.data.model.RepeatUnit
import fr.ibdjournal.app.data.model.StandardMedication
import fr.ibdjournal.app.data.model.StandardMedications
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.security.AppAlertDialog
import fr.ibdjournal.app.ui.security.AppDatePickerDialog
import fr.ibdjournal.app.ui.security.AppModalBottomSheet
import fr.ibdjournal.app.ui.settings.settingsRowColors
import fr.ibdjournal.app.domain.RefillAlert
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.refillAlertAt
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.displayName
import fr.ibdjournal.app.ui.labelRes
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private const val MAX_REPEAT_EVERY = 99

/** Time of the doses of a new treatment, unless the user chooses otherwise. */
private const val DEFAULT_DOSE_HOUR = 18
private const val DEFAULT_DOSE_MINUTE = 30

/** Longest stock count typed: 4 digits. */
private const val MAX_STOCK_DIGITS = 4

private const val MAX_BOX_DIGITS = 3

private val REFILL_LEAD_RANGE = 1..60

/** Doses offered as the start of a box; more than any box of spaced-out doses holds. */
private const val MAX_BOX_CHOICES = 12

/** The DatePicker works in UTC milliseconds at midnight: epoch day × length of a day. */
private const val MILLIS_PER_DAY = 86_400_000L

// --- Treatment ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationEditorSheet(
    initial: Medication?,
    onDismiss: () -> Unit,
    onSave: (Medication) -> Unit,
    onDelete: (Medication) -> Unit,
    lastRefillAlert: RefillAlert? = null,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var dosage by remember { mutableStateOf(initial?.dosage.orEmpty()) }
    var schedule by remember {
        mutableStateOf(
            initial?.schedule
                ?: defaultSchedule(RepeatUnit.DAY).copy(hour = DEFAULT_DOSE_HOUR, minute = DEFAULT_DOSE_MINUTE)
        )
    }
    var showPicker by remember { mutableStateOf(initial == null) }
    var refillAlert by remember { mutableStateOf(initial?.refillAlert ?: false) }
    var stockEndDate by remember { mutableStateOf(initial?.stockEndDate) }
    var boxText by remember {
        mutableStateOf(initial?.dosesPerBox?.takeIf { it > 1 }?.toString().orEmpty())
    }
    var newBoxDate by remember { mutableStateOf(initial?.newBoxDate) }
    var refillLeadDays by remember { mutableStateOf(initial?.refillLeadDays ?: DEFAULT_REFILL_LEAD_DAYS) }
    var refillHour by remember { mutableStateOf(initial?.refillHour ?: DEFAULT_REFILL_HOUR) }
    var refillMinute by remember { mutableStateOf(initial?.refillMinute ?: 0) }
    var stockText by remember { mutableStateOf(initial?.stockDoses?.toString().orEmpty()) }
    var lowStockText by remember {
        mutableStateOf(initial?.lowStockDoses?.takeIf { it != DEFAULT_LOW_STOCK_DOSES }?.toString().orEmpty())
    }

    val draft = Medication(
        id = initial?.id ?: 0,
        name = name.trim(),
        dosage = dosage.trim(),
        schedule = schedule,
        refillAlert = refillAlert,
        stockEndDate = stockEndDate,
        stockDoses = stockText.toIntOrNull(),
        lowStockDoses = lowStockText.toIntOrNull() ?: DEFAULT_LOW_STOCK_DOSES,
        dosesPerBox = boxText.toIntOrNull()?.coerceAtLeast(1) ?: 1,
        newBoxDate = newBoxDate,
        refillLeadDays = refillLeadDays,
        refillHour = refillHour,
        refillMinute = refillMinute,
    )
    // In "end of stock" mode, the alert makes no sense without the date.
    val refillIncomplete = refillAlert && draft.refillBasis == RefillBasis.STOCK_END &&
        stockEndDate == null && draft.stockDoses == null

    EditorSheet(
        title = stringResource(if (initial == null) R.string.treatment_add else R.string.treatment_edit),
        canSave = name.isNotBlank() && !refillIncomplete,
        onDismiss = onDismiss,
        onSave = {
            onSave(draft)
            onDismiss()
        },
        onDelete = initial?.let { { onDelete(it); onDismiss() } },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.treatment_name)) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showPicker = true }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.List,
                        contentDescription = stringResource(R.string.treatment_choose),
                    )
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = dosage,
            onValueChange = { dosage = it },
            label = { Text(stringResource(R.string.treatment_dosage)) },
            placeholder = { Text(stringResource(R.string.treatment_dosage_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ScheduleEditor(
            schedule = schedule,
            dateLabel = stringResource(R.string.treatment_start_date),
            onChange = { schedule = it },
            showTime = false,
        )
        OutlinedTextField(
            value = boxText,
            onValueChange = { boxText = it.filter(Char::isDigit).take(MAX_BOX_DIGITS) },
            label = { Text(stringResource(R.string.box_doses)) },
            placeholder = { Text("1") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        RefillEditor(
            medication = draft,
            lastAlert = lastRefillAlert,
            onRefillAlert = { refillAlert = it },
            onStockEnd = { stockEndDate = it },
            onNewBox = { newBoxDate = it },
        )
        StockEditor(
            stock = stockText,
            low = lowStockText,
            dosesPerBox = draft.dosesPerBox,
            showDefault = !draft.hasSpacedDoses,
            onStock = { stockText = it.filter(Char::isDigit).take(MAX_STOCK_DIGITS) },
            onLow = { lowStockText = it.filter(Char::isDigit).take(MAX_STOCK_DIGITS) },
        )
        AdvancedSettings(
            medication = draft,
            onDoseTime = { hour, minute -> schedule = schedule.copy(hour = hour, minute = minute) },
            onLeadDays = { refillLeadDays = it },
            onRefillTime = { hour, minute -> refillHour = hour; refillMinute = minute },
        )
    }

    if (showPicker) {
        MedicationPickerDialog(
            initialQuery = name,
            onDismiss = { showPicker = false },
            onPick = { name = it; showPicker = false },
        )
    }
}

/**
 * "Remember to reorder" alert. The mode depends on the frequency: before the first dose of each box
 * for a spaced-out treatment, before the stock end date for a daily treatment.
 */
@Composable
private fun RefillEditor(
    medication: Medication,
    lastAlert: RefillAlert?,
    onRefillAlert: (Boolean) -> Unit,
    onStockEnd: (LocalDate) -> Unit,
    onNewBox: (LocalDate) -> Unit,
) {
    var pickDate by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onRefillAlert(!medication.refillAlert) },
        ) {
            Checkbox(checked = medication.refillAlert, onCheckedChange = onRefillAlert)
            Text(
                text = stringResource(R.string.refill_alert_label),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        if (medication.refillAlert) {
            val lead = pluralStringResource(R.plurals.refill_lead, medication.refillLeadDays, medication.refillLeadDays)
            when (medication.refillBasis) {
                RefillBasis.BEFORE_DOSE -> when {
                    medication.hasCountedStock -> Hint(stringResource(R.string.refill_hint_counted, lead))
                    medication.dosesPerBox > 1 && medication.schedule.repeatUnit != RepeatUnit.ONCE -> {
                        NewBoxPicker(medication, onNewBox)
                        Hint(stringResource(R.string.refill_hint_box, lead))
                    }
                    else -> Hint(stringResource(R.string.refill_hint_dose, lead))
                }
                RefillBasis.STOCK_END -> {
                    FieldRow(
                        label = stringResource(R.string.refill_stock_end),
                        value = medication.stockEndDate?.let(DateFormats::dayMonthYear)
                            ?: stringResource(R.string.profile_not_set),
                    ) {
                        TextButton(onClick = { pickDate = true }) { Text(stringResource(R.string.modify)) }
                    }
                    Hint(stringResource(R.string.refill_hint_stock, lead))
                }
            }
            refillStatus(medication, lastAlert)?.let { Hint(it) }
        }
    }

    if (pickDate) {
        DatePickerDialogFor(
            initial = medication.stockEndDate ?: today().plus(30, DateTimeUnit.DAY),
            maxDate = null,
            onDismiss = { pickDate = false },
            onPick = onStockEnd,
        )
    }
}

/** Folded until asked for: time of the doses, then how many days ahead and at what time to order. */
@Composable
private fun AdvancedSettings(
    medication: Medication,
    onDoseTime: (Int, Int) -> Unit,
    onLeadDays: (Int) -> Unit,
    onRefillTime: (Int, Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(stringResource(R.string.treatment_advanced))
            Spacer(Modifier.width(4.dp))
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.day_card_collapse else R.string.day_card_expand
                ),
            )
        }
        if (expanded) {
            TimeRow(
                label = stringResource(R.string.dose_time),
                hour = medication.schedule.hour,
                minute = medication.schedule.minute,
                onPick = onDoseTime,
            )
            if (medication.refillAlert) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.refill_lead_label),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    CounterRow(value = medication.refillLeadDays, range = REFILL_LEAD_RANGE, onChange = onLeadDays)
                }
                TimeRow(
                    label = stringResource(R.string.refill_time),
                    hour = medication.refillHour,
                    minute = medication.refillMinute,
                    onPick = onRefillTime,
                )
            }
        }
    }
}

/** Time of day, with a button to change it. */
@Composable
private fun TimeRow(label: String, hour: Int, minute: Int, onPick: (Int, Int) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    FieldRow(label = label, value = DateFormats.time(hour, minute)) {
        TextButton(onClick = { picking = true }) { Text(stringResource(R.string.modify)) }
    }
    if (picking) {
        TimePickerDialogFor(hour = hour, minute = minute, onDismiss = { picking = false }, onPick = onPick)
    }
}

/** Which of the next doses starts a new box: the app cannot know how many are left in the current one. */
@Composable
private fun NewBoxPicker(medication: Medication, onPick: (LocalDate) -> Unit) {
    val now = now()
    val selected = medication.nextBoxDose(now)
    Text(stringResource(R.string.box_next), style = MaterialTheme.typography.bodyLarge)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(medication.dosesPerBox.coerceAtMost(MAX_BOX_CHOICES)) { skipping ->
            medication.schedule.nextOccurrence(now, skipping)?.let { dose ->
                FilterChip(
                    selected = dose == selected,
                    onClick = { onPick(dose.date) },
                    label = { Text(DateFormats.weekdayDayMonth(dose.date)) },
                )
            }
        }
    }
}

/** "Order: alert on Monday, November 23 at 08:00", or null without an upcoming alert after [last]. */
@Composable
fun refillStatus(medication: Medication, last: RefillAlert?): String? {
    val next = medication.refillAlertAt(last, now()) ?: return null
    return stringResource(
        R.string.refill_next,
        stringResource(
            R.string.date_at,
            DateFormats.weekdayDayMonth(next.date),
            DateFormats.time(next.hour, next.minute),
        ),
    )
}

/** "12 intakes left", with a reorder hint at or below the threshold; null when the stock is not counted. */
@Composable
fun stockStatus(medication: Medication): String? {
    val left = medication.stockDoses ?: return null
    val text = pluralStringResource(R.plurals.stock_left, left, left)
    return if (medication.isLowStock) stringResource(R.string.stock_status_low, text) else text
}

/** Filterable standard list; "Other" keeps the entered text as is. */
@Composable
private fun MedicationPickerDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    val labels = StandardMedications.all.associateWith { it.displayName() }
    val matches = StandardMedications.all.filter { labels.getValue(it).contains(query.trim(), ignoreCase = true) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.treatment_choose)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.treatment_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item {
                        ListItem(
                            headlineContent = {
                                Text(
                                    if (query.isBlank()) {
                                        stringResource(R.string.treatment_other)
                                    } else {
                                        stringResource(R.string.treatment_other_named, query.trim())
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = { Text(stringResource(R.string.treatment_other_desc)) },
                            modifier = Modifier.clickable {
                                if (query.isBlank()) onDismiss() else onPick(query.trim())
                            },
                            colors = settingsRowColors(),
                        )
                    }
                    matches.groupBy { it.category }.forEach { (category, meds) ->
                        item(key = category.name) {
                            HorizontalDivider()
                            Text(
                                text = stringResource(category.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                        items(meds, key = { labels.getValue(it) }) { med ->
                            val label = labels.getValue(med)
                            val indications = med.indications.map { stringResource(it.labelRes) }.joinToString(" · ")
                            ListItem(
                                headlineContent = { Text(label) },
                                supportingContent = if (indications.isEmpty()) null else {
                                    { Text(indications) }
                                },
                                modifier = Modifier.clickable { onPick(label) },
                                colors = settingsRowColors(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

// --- Monitoring (blood test, stools) ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckupEditorSheet(
    initial: Checkup?,
    onDismiss: () -> Unit,
    onSave: (Checkup) -> Unit,
    onDelete: (Checkup) -> Unit,
) {
    var type by remember { mutableStateOf(initial?.type ?: CheckupType.BLOOD_TEST) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var schedule by remember { mutableStateOf(initial?.schedule ?: defaultSchedule(RepeatUnit.ONCE)) }

    EditorSheet(
        title = stringResource(if (initial == null) R.string.checkup_add else R.string.checkup_edit),
        canSave = true,
        onDismiss = onDismiss,
        onSave = {
            onSave(Checkup(id = initial?.id ?: 0, type = type, note = note.trim(), schedule = schedule))
            onDismiss()
        },
        onDelete = initial?.let { { onDelete(it); onDismiss() } },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckupType.entries.forEach { option ->
                FilterChip(
                    selected = type == option,
                    onClick = { type = option },
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.checkup_note)) },
            placeholder = { Text(stringResource(R.string.checkup_note_hint)) },
            modifier = Modifier.fillMaxWidth(),
        )
        ScheduleEditor(
            schedule = schedule,
            dateLabel = stringResource(R.string.checkup_date),
            onChange = { schedule = it },
        )
    }
}

// --- Shared elements ---

private fun defaultSchedule(unit: RepeatUnit) = ReminderSchedule(startDate = today(), repeatUnit = unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorSheet(
    title: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    LabSheet(onDismiss = onDismiss) {
        EditorTitle(title)
        content()
        EditorFooter(
            canDelete = onDelete != null,
            canSave = canSave,
            onDelete = { onDelete?.invoke() },
            onSave = onSave,
        )
    }
}

/** Label, value and action, aligned with the input fields (without a ListItem's inset). */
@Composable
internal fun FieldRow(label: String, value: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

/** Date, time, recurrence and notification toggle. Without [showTime], the toggle tells the time. */
@Composable
private fun ScheduleEditor(
    schedule: ReminderSchedule,
    dateLabel: String,
    onChange: (ReminderSchedule) -> Unit,
    showTime: Boolean = true,
) {
    var pickDate by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldRow(label = dateLabel, value = DateFormats.dayMonthYear(schedule.startDate)) {
            TextButton(onClick = { pickDate = true }) { Text(stringResource(R.string.modify)) }
        }
        if (showTime) {
            TimeRow(
                label = stringResource(R.string.hour),
                hour = schedule.hour,
                minute = schedule.minute,
                onPick = { h, m -> onChange(schedule.copy(hour = h, minute = m)) },
            )
        }
        Text(
            text = stringResource(R.string.repeat_label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            RepeatUnit.entries.forEach { unit ->
                FilterChip(
                    selected = schedule.repeatUnit == unit,
                    onClick = { onChange(schedule.copy(repeatUnit = unit)) },
                    label = { Text(stringResource(unit.labelRes)) },
                )
            }
        }
        if (schedule.repeatUnit != RepeatUnit.ONCE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = repeatSummary(schedule),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                CounterRow(
                    value = schedule.repeatEvery,
                    range = 1..MAX_REPEAT_EVERY,
                    onChange = { onChange(schedule.copy(repeatEvery = it)) },
                )
            }
        }
        FieldRow(
            label = stringResource(R.string.reminder_enabled),
            value = if (showTime) {
                stringResource(R.string.reminder_enabled_desc)
            } else {
                stringResource(R.string.reminder_enabled_at, DateFormats.time(schedule.hour, schedule.minute))
            },
        ) {
            Switch(checked = schedule.enabled, onCheckedChange = { onChange(schedule.copy(enabled = it)) })
        }
    }

    if (pickDate) {
        DatePickerDialogFor(
            initial = schedule.startDate,
            maxDate = null,
            onDismiss = { pickDate = false },
            onPick = { onChange(schedule.copy(startDate = it)) },
        )
    }
}

/** "Every day", "Every 2 weeks", "Once". */
@Composable
fun repeatSummary(schedule: ReminderSchedule): String {
    val n = schedule.repeatEvery
    return when (schedule.repeatUnit) {
        RepeatUnit.ONCE -> stringResource(R.string.repeat_once)
        RepeatUnit.DAY -> pluralStringResource(R.plurals.repeat_every_days, n, n)
        RepeatUnit.WEEK -> pluralStringResource(R.plurals.repeat_every_weeks, n, n)
        RepeatUnit.MONTH -> pluralStringResource(R.plurals.repeat_every_months, n, n)
    }
}

/**
 * Status line: recurrence and next due date (the bell icon shows whether it will be
 * notified). A past one-time due date simply shows its date.
 */
@Composable
fun scheduleStatus(schedule: ReminderSchedule): String {
    val repeat = repeatSummary(schedule)
    val next = schedule.nextOccurrence(now())
    val date = if (next == null) {
        DateFormats.dayMonthYear(schedule.startDate)
    } else {
        stringResource(
            R.string.schedule_next,
            stringResource(
                R.string.date_at,
                DateFormats.weekdayDayMonth(next.date),
                DateFormats.time(next.hour, next.minute),
            ),
        )
    }
    return "$repeat · $date"
}

/** The DatePicker works in UTC milliseconds at midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickerDialogFor(
    initial: LocalDate,
    maxDate: LocalDate?,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val maxMillis = maxDate?.let { it.toEpochDays() * MILLIS_PER_DAY }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toEpochDays() * MILLIS_PER_DAY,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = maxMillis == null || utcTimeMillis <= maxMillis
            override fun isSelectableYear(year: Int) = maxDate == null || year <= maxDate.year
        },
    )
    AppDatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onPick(LocalDate.fromEpochDays(Math.floorDiv(it, MILLIS_PER_DAY)))
                    }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerDialogFor(
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onPick: (Int, Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = hour,
        initialMinute = minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(state.hour, state.minute); onDismiss() }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
            }
        },
    )
}

/**
 * Optional count of intakes left, counted down when a dose is confirmed taken; once a number is
 * entered, the threshold of the low-stock notification can be changed. A button adds a whole box
 * when it holds several doses.
 */
@Composable
private fun StockEditor(
    stock: String,
    low: String,
    dosesPerBox: Int,
    showDefault: Boolean,
    onStock: (String) -> Unit,
    onLow: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = stock,
            onValueChange = onStock,
            label = { Text(stringResource(R.string.stock_field)) },
            supportingText = { Text(stringResource(R.string.stock_field_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        if (dosesPerBox > 1) {
            TextButton(onClick = { onStock(((stock.toIntOrNull() ?: 0) + dosesPerBox).toString()) }) {
                Text(stringResource(R.string.stock_add_box, dosesPerBox))
            }
        }
        if (stock.isNotEmpty()) {
            OutlinedTextField(
                value = low,
                onValueChange = onLow,
                label = { Text(stringResource(R.string.stock_low_field)) },
                supportingText = if (showDefault) ({ Text(stringResource(R.string.stock_low_hint)) }) else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
