package fr.ibdjournal.app.ui.care

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Weight
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.TimeChart
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.settings.settingsRowColors
import java.util.Locale
import kotlin.math.abs
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Accepted entry range, in kg. */
private val WEIGHT_RANGE = 1.0..400.0

/** Comma or dot, whatever the keyboard; null outside [WEIGHT_RANGE]. */
private fun parseWeight(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in WEIGHT_RANGE }

internal fun Weight.display(): String = "${formatDecimal(kg)} kg"

/** Most recent first; on equal dates, the last entered. */
private val newestWeightFirst: Comparator<Weight> =
    compareByDescending<Weight> { it.date }.thenByDescending { it.id }

/**
 * Care section card: latest weight, change since the previous weighing and the curve over
 * the chosen window. [weights] chronological, non-empty.
 */
@Composable
internal fun WeightCard(weights: List<Weight>, onOpenHistory: () -> Unit) {
    val latest = weights.last()
    val previous = weights.getOrNull(weights.lastIndex - 1)
    val dates = remember(weights) { weights.map { it.date } }
    val values = remember(weights) { weights.map { it.kg } }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(latest.display(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.weight_latest, DateFormats.dayMonthYear(latest.date)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (previous != null) {
                val delta = latest.kg - previous.kg
                val since = DateFormats.dayMonthYear(previous.date)
                Text(
                    // Rounded like the displayed weights: "+0,0" would read as a change.
                    text = if (abs(delta) < 0.05) stringResource(R.string.weight_unchanged, since)
                    else stringResource(R.string.weight_change, String.format(Locale.getDefault(), "%+.1f", delta), since),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PeriodTimeSeries(
                dates = dates,
                values = values,
                formatValue = ::formatDecimal,
                unit = "kg",
                description = stringResource(R.string.weight_chart_description),
            )
            TextButton(onClick = onOpenHistory, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.weight_history))
            }
        }
    }
}

/**
 * Period chips (6 months / 1 year / all) above a [TimeSeriesChart] of the chosen window.
 * [dates] chronological, non-empty, same size as [values].
 */
@Composable
internal fun PeriodTimeSeries(
    dates: List<LocalDate>,
    values: List<Double>,
    formatValue: (Double) -> String,
    description: String,
    defaultPeriod: ChartPeriod = ChartPeriod.SIX_MONTHS,
    unit: String? = null,
) {
    // Index of the first point of each window; -1 = no point in the window.
    val windowStart = remember(dates) {
        val today = today()
        ChartPeriod.entries.associateWith { period ->
            val months = period.months
            if (months == null) 0
            else today.minus(months, DateTimeUnit.MONTH).let { since -> dates.indexOfFirst { it >= since } }
        }
    }
    var period by rememberSaveable { mutableStateOf(defaultPeriod) }
    // No point in the chosen window: whole history.
    val shown = if (windowStart.getValue(period) == -1) ChartPeriod.ALL else period
    val from = windowStart.getValue(shown)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChartPeriod.entries.forEach { option ->
            FilterChip(
                selected = shown == option,
                onClick = { period = option },
                enabled = windowStart.getValue(option) != -1,
                label = { Text(stringResource(option.labelRes)) },
            )
        }
    }
    val shownValues = values.subList(from, values.size)
    if (shownValues.size >= 2) {
        val delta = shownValues.last() - shownValues.first()
        // Rounded like the displayed weights: "+0,0" would read as a change.
        if (abs(delta) >= 0.05) {
            val amount = String.format(Locale.getDefault(), "%+.1f", delta) + (unit?.let { " $it" } ?: "")
            Text(
                text = stringResource(R.string.weight_period_change, amount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    TimeSeriesChart(
        dates = dates.subList(from, dates.size),
        values = shownValues,
        formatValue = formatValue,
        description = description,
        unit = unit,
    )
}

/**
 * Curve of a value over time, drawn by the shared [TimeChart]; [unit] is appended to the
 * touch bubble's value. [dates] chronological, non-empty, same size as [values].
 */
@Composable
internal fun TimeSeriesChart(
    dates: List<LocalDate>,
    values: List<Double>,
    formatValue: (Double) -> String,
    description: String,
    unit: String? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    TimeChart(
        dates = dates,
        values = values,
        formatTick = formatValue,
        bubbleLines = { index ->
            listOf(
                DateFormats.dayMonthYear(dates[index]),
                formatValue(values[index]) + (unit?.let { " $it" } ?: ""),
            )
        },
        description = description,
        curveColor = primary,
        pointColor = { primary },
    )
}

/** All weighings, most recent first; a tap opens the entry. */
@Composable
internal fun WeightHistorySheet(
    weights: List<Weight>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Weight) -> Unit,
) {
    val newestFirst = remember(weights) { weights.sortedWith(newestWeightFirst) }
    LabSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.weight_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Column {
            newestFirst.forEach { weight ->
                ListItem(
                    headlineContent = { Text(weight.display()) },
                    supportingContent = { Text(DateFormats.dayMonthYear(weight.date)) },
                    modifier = Modifier.clickable { onEdit(weight) },
                    colors = settingsRowColors(),
                )
            }
        }
        FilledTonalButton(onClick = onAdd, modifier = Modifier.align(Alignment.End)) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add))
        }
    }
}

/**
 * Weight entry: [initial] null = new weighing, dated today by default. It starts from the
 * latest of [weights], selected with the keyboard open: typing replaces it, or it is
 * corrected by a few digits.
 */
@Composable
internal fun WeightEditorSheet(
    initial: Weight?,
    weights: List<Weight>,
    onDismiss: () -> Unit,
    onSave: (Weight) -> Unit,
    onDelete: (Weight) -> Unit,
) {
    val latest = remember { if (initial == null) weights.minWithOrNull(newestWeightFirst) else null }
    var kgField by remember {
        val text = (initial ?: latest)?.let { formatDecimal(it.kg) }.orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(if (initial == null) 0 else text.length, text.length)))
    }
    val kgFocus = remember { FocusRequester() }
    var date by remember { mutableStateOf(initial?.date ?: today()) }
    var pickDate by remember { mutableStateOf(false) }
    val kg = parseWeight(kgField.text)
    val invalid = kgField.text.isNotBlank() && kg == null

    LabSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(if (initial == null) R.string.weight_add else R.string.weight_edit),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        OutlinedTextField(
            value = kgField,
            onValueChange = { kgField = it },
            label = { Text(stringResource(R.string.weight_title)) },
            suffix = { Text("kg") },
            isError = invalid,
            supportingText = when {
                invalid -> {
                    { Text(stringResource(R.string.weight_value_invalid)) }
                }
                latest != null -> {
                    { Text(stringResource(R.string.weight_latest, DateFormats.dayMonthYear(latest.date))) }
                }
                else -> null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().focusRequester(kgFocus),
        )
        if (initial == null) LaunchedEffect(Unit) { kgFocus.requestFocus() }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.weight_date), style = MaterialTheme.typography.bodyLarge)
                Text(
                    DateFormats.dayMonthYear(date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { pickDate = true }) { Text(stringResource(R.string.modify)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (initial != null) {
                TextButton(onClick = { onDelete(initial); onDismiss() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (kg != null) onSave((initial ?: Weight(date = date, kg = kg)).copy(date = date, kg = kg))
                    onDismiss()
                },
                enabled = kg != null,
            ) { Text(stringResource(R.string.save)) }
        }
    }

    if (pickDate) {
        DatePickerDialogFor(
            initial = date,
            maxDate = today(),
            onDismiss = { pickDate = false },
            onPick = { date = it },
        )
    }
}
