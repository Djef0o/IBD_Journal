package fr.ibdjournal.app.ui.care

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.LabCategory
import fr.ibdjournal.app.data.model.LabQualifier
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.LabTest
import fr.ibdjournal.app.domain.LabStatus
import fr.ibdjournal.app.domain.ReferenceRange
import fr.ibdjournal.app.domain.latestWithReference
import fr.ibdjournal.app.domain.rangePosition
import fr.ibdjournal.app.domain.reference
import fr.ibdjournal.app.domain.status
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.BorderedCard
import fr.ibdjournal.app.ui.DividedRows
import fr.ibdjournal.app.ui.RowDivider
import fr.ibdjournal.app.ui.Section
import fr.ibdjournal.app.ui.TimeChart
import fr.ibdjournal.app.ui.smoothPath
import fr.ibdjournal.app.ui.display
import fr.ibdjournal.app.ui.displayValue
import fr.ibdjournal.app.ui.formatLabValue
import fr.ibdjournal.app.ui.labelRes
import fr.ibdjournal.app.ui.security.AppModalBottomSheet
import fr.ibdjournal.app.ui.settings.settingsRowColors
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate

/** Entry in progress: [result] null = new result, [test] = preselected test. */
internal data class LabEditing(val result: LabResult?, val test: LabTest)

/** Most recent first; on equal dates, the last entered. */
internal val newestFirst: Comparator<LabResult> =
    compareByDescending<LabResult> { it.date }.thenByDescending { it.id }

/** History per test, from most recent to oldest, in enum order. */
internal fun labHistories(results: List<LabResult>): Map<LabTest, List<LabResult>> =
    results.groupBy { it.test }
        .mapValues { (_, history) -> history.sortedWith(newestFirst) }
        .toSortedMap()

/** New result, on the first of the tests already followed. */
internal fun newLabEditing(histories: Map<LabTest, List<LabResult>>): LabEditing =
    LabEditing(null, histories.keys.firstOrNull() ?: LabTest.CRP)

/** Accepts the comma as well as the dot, whatever the keyboard; null if not a positive number. */
internal fun parseLabValue(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

/** Color of a result: theme accent, error outside the lab's reference values. */
@Composable
@ReadOnlyComposable
private fun labStatusColor(status: LabStatus?): Color =
    if (status == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

@get:StringRes
private val LabStatus.labelRes: Int
    get() = when (this) {
        LabStatus.BELOW -> R.string.lab_status_below
        LabStatus.ABOVE -> R.string.lab_status_above
    }

/** "Below" / "Above" chip for the lab's reference values. */
@Composable
private fun LabStatusLabel(status: LabStatus) {
    val color = labStatusColor(status)
    Text(
        text = stringResource(status.labelRes),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * Relative x-position (0..1) proportional to elapsed time; a single point is centered,
 * all-equal dates are spread out. [points] in chronological order.
 */
internal inline fun <T> timeFraction(points: List<T>, index: Int, date: (T) -> LocalDate): Float {
    if (points.size == 1) return 0.5f
    val first = date(points.first()).toEpochDays()
    val span = (date(points.last()).toEpochDays() - first).toFloat()
    return if (span == 0f) index.toFloat() / (points.size - 1)
    else (date(points[index]).toEpochDays() - first).toFloat() / span
}

// --- Follow-up section: by test or by panel ---

private enum class LabView(@StringRes val labelRes: Int) {
    BY_TEST(R.string.lab_view_by_test),
    BY_DATE(R.string.lab_view_by_date),
}

/**
 * Follow-up results, either by test (latest value and trend) or as a table of
 * panels. [histories] from most recent to oldest, in enum order.
 */
@Composable
internal fun LabResultsViews(
    histories: Map<LabTest, List<LabResult>>,
    onOpenTest: (LabTest) -> Unit,
    onEditResult: (LabResult) -> Unit,
) {
    var view by rememberSaveable { mutableStateOf(LabView.BY_TEST) }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        LabView.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = view == option,
                onClick = { view = option },
                shape = SegmentedButtonDefaults.itemShape(index, LabView.entries.size),
            ) {
                Text(stringResource(option.labelRes))
            }
        }
    }
    when (view) {
        LabView.BY_TEST -> LabTestList(histories, onOpenTest)
        LabView.BY_DATE -> {
            Spacer(Modifier.height(16.dp))
            BorderedCard(padding = 0.dp) { LabPanelTable(histories, onEditResult) }
        }
    }
}

/** Number of results plotted in each test's small chart. */
private const val SPARKLINE_POINTS = 8

/**
 * Tests outside the lab's reference values first, then the others grouped by category,
 * in enum order; an empty group is omitted.
 */
@Composable
private fun LabTestList(
    histories: Map<LabTest, List<LabResult>>,
    onOpenTest: (LabTest) -> Unit,
) {
    val (outside, others) = histories.entries.partition { (_, history) -> history.first().status() != null }
    val groups = listOf(R.string.lab_group_outside to outside) +
        LabCategory.entries.map { category -> category.labelRes to others.filter { it.key.category == category } }
    groups.forEach { (title, group) ->
        if (group.isEmpty()) return@forEach
        Spacer(Modifier.height(8.dp))
        Section(title = stringResource(title)) {
            DividedRows(group) { (test, history) ->
                LabTestRow(test = test, history = history, onClick = { onOpenTest(test) })
            }
        }
    }
}

/** Tests shown in the Care tab, more when more are outside the laboratory's values; the others are one tap away. */
private const val CARE_LAB_TESTS = 4

/**
 * Care section: the tests outside the laboratory's values, then those that have some, each placed
 * on them. [histories] from most recent to oldest.
 */
@Composable
internal fun LabRangesSection(
    histories: Map<LabTest, List<LabResult>>,
    onOpenTest: (LabTest) -> Unit,
    onOpenAll: () -> Unit,
    onAdd: () -> Unit,
) {
    val shown = remember(histories) {
        // Stable sort: enum order is kept within each group.
        histories.entries
            .sortedBy { (_, history) ->
                val latest = history.first()
                if (latest.status() != null) 0 else if (latest.reference() != null) 1 else 2
            }
            .take(maxOf(CARE_LAB_TESTS, histories.values.count { it.first().status() != null }))
    }
    Section(
        title = stringResource(R.string.lab_results_title),
        addLabel = stringResource(R.string.lab_result_add),
        onAdd = onAdd,
        emptyText = if (histories.isEmpty()) stringResource(R.string.lab_results_empty) else null,
    ) {
        DividedRows(shown) { (test, history) ->
            LabTestRow(test = test, history = history, onClick = { onOpenTest(test) })
        }
        RowDivider()
        ListItem(
            headlineContent = {
                Text(
                    text = pluralStringResource(R.plurals.lab_summary_tests, histories.size, histories.size),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            trailingContent = {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            modifier = Modifier.clickable(onClick = onOpenAll),
            colors = settingsRowColors(),
        )
    }
}

/** Detail of the test [detail] and entry sheet, for the screens that list lab results. */
@Composable
internal fun LabSheets(
    results: List<LabResult>,
    histories: Map<LabTest, List<LabResult>>,
    detail: LabTest?,
    onDetail: (LabTest?) -> Unit,
    editing: LabEditing?,
    onEditing: (LabEditing?) -> Unit,
    onSave: (LabResult) -> Unit,
    onDelete: (LabResult) -> Unit,
) {
    // The last result of a test deleted: its detail has nothing left to show.
    LaunchedEffect(histories, detail) {
        if (detail != null && detail !in histories) onDetail(null)
    }
    // The detail hides during entry to avoid stacking two sheets, then comes back.
    val history = detail?.let { histories[it] }
    if (detail != null && history != null && editing == null) {
        LabResultDetailSheet(
            test = detail,
            history = history,
            onDismiss = { onDetail(null) },
            onAdd = { onEditing(LabEditing(null, detail)) },
            onEdit = { onEditing(LabEditing(it, it.test)) },
        )
    }
    if (editing != null) {
        LabResultEditorSheet(
            editing = editing,
            results = results,
            onDismiss = { onEditing(null) },
            onSave = onSave,
            onDelete = onDelete,
        )
    }
}

/**
 * Latest value of a test, its place on the laboratory's values, and the curve of its last
 * [SPARKLINE_POINTS] results: panels spaced several months apart keep a readable trend.
 * [history] from most recent to oldest.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabTestRow(
    test: LabTest,
    history: List<LabResult>,
    onClick: () -> Unit,
) {
    val latest = history.first()
    val status = latest.status()
    val recent = remember(history) { history.take(SPARKLINE_POINTS).reversed() }
    ListItem(
        headlineContent = {
            // The badge goes under a name that needs the whole width.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(test.labelRes), fontWeight = FontWeight.SemiBold)
                if (status != null) LabStatusLabel(status)
            }
        },
        supportingContent = {
            Column {
                Text("${latest.displayValue()} · ${DateFormats.dayMonthYear(latest.date)}")
                latest.rangePosition()?.let {
                    RangeBar(position = it, color = labStatusColor(status), modifier = Modifier.padding(top = 4.dp))
                }
            }
        },
        trailingContent = {
            LabSparkline(points = recent, color = labStatusColor(status), modifier = Modifier.size(80.dp, 28.dp))
        },
        modifier = Modifier.clickable(onClick = onClick),
        colors = settingsRowColors(),
    )
}

/** Decorative mini-curve: smooth line, gradient area, marked last point. [points] chronological. */
@Composable
private fun LabSparkline(points: List<LabResult>, color: Color, modifier: Modifier) {
    val surface = MaterialTheme.colorScheme.surface
    Canvas(modifier) {
        if (points.isEmpty()) return@Canvas
        val radius = 2.5.dp.toPx()
        val width = size.width - 2 * radius
        val height = size.height - 2 * radius
        val min = points.minOf { it.value }
        val max = points.maxOf { it.value }
        fun offset(index: Int): Offset = Offset(
            radius + width * timeFraction(points, index) { it.date },
            if (max == min) size.height / 2
            else radius + height * ((max - points[index].value) / (max - min)).toFloat(),
        )
        val offsets = points.indices.map { offset(it) }
        if (offsets.size > 1) {
            val curve = smoothPath(offsets)
            val area = Path().apply {
                addPath(curve)
                lineTo(offsets.last().x, size.height)
                lineTo(offsets.first().x, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0f))))
            drawPath(curve, color, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
        }
        val last = offsets.last()
        drawCircle(surface, radius + 1.5.dp.toPx(), last)
        drawCircle(color, radius, last)
    }
}

// --- Panel table ---

private val TABLE_NAME_WIDTH = 110.dp
private val TABLE_CELL_WIDTH = 72.dp
private val TABLE_HEADER_HEIGHT = 40.dp
private val TABLE_ROW_HEIGHT = 60.dp
private val TABLE_CATEGORY_HEIGHT = 32.dp

/**
 * One row per test, grouped under a category row; one column per collection date
 * (most recent on the left). The names column stays fixed; the dates scroll
 * together horizontally.
 */
@Composable
private fun LabPanelTable(
    histories: Map<LabTest, List<LabResult>>,
    onEditResult: (LabResult) -> Unit,
) {
    // Categories in enum order, tests too (keys already sorted).
    val groups = remember(histories) { histories.keys.groupBy { it.category }.toSortedMap() }
    val dates = remember(histories) {
        histories.values.flatten().map { it.date }.distinct().sortedDescending()
    }
    // One result per test and per date: the last entered (histories already sorted).
    val cells = remember(histories) {
        histories.mapValues { (_, history) -> history.distinctBy { it.date }.associateBy { it.date } }
    }
    val currentYear = remember { today().year }
    val locale = Locale.getDefault()
    val dayMonth = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
    }
    val headerStyle = MaterialTheme.typography.labelMedium
    val headerColor = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Column(Modifier.width(TABLE_NAME_WIDTH)) {
            Box(Modifier.height(TABLE_HEADER_HEIGHT), contentAlignment = Alignment.CenterStart) {
                Text(stringResource(R.string.lab_table_test), style = headerStyle, color = headerColor)
            }
            groups.forEach { (category, tests) ->
                Box(Modifier.height(TABLE_CATEGORY_HEIGHT), contentAlignment = Alignment.BottomStart) {
                    // May overflow into the scrolling part, empty on this row.
                    Text(
                        stringResource(category.labelRes),
                        style = headerStyle,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier
                            .wrapContentWidth(Alignment.Start, unbounded = true)
                            .padding(bottom = 4.dp),
                    )
                }
                tests.forEach { test ->
                    Column(Modifier.height(TABLE_ROW_HEIGHT), verticalArrangement = Arrangement.Center) {
                        Text(
                            stringResource(test.labelRes),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(test.unit, style = MaterialTheme.typography.labelSmall, color = headerColor)
                    }
                }
            }
        }
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        ) {
            dates.forEach { date ->
                Column(Modifier.width(TABLE_CELL_WIDTH)) {
                    Column(
                        Modifier
                            .height(TABLE_HEADER_HEIGHT)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(date.toJavaLocalDate().format(dayMonth), style = headerStyle, color = headerColor, maxLines = 1)
                        if (date.year != currentYear) {
                            Text(date.year.toString(), style = MaterialTheme.typography.labelSmall, color = headerColor)
                        }
                    }
                    groups.values.forEach { tests ->
                        Spacer(Modifier.height(TABLE_CATEGORY_HEIGHT))
                        tests.forEach { test ->
                            LabTableCell(result = cells[test]?.get(date), onClick = onEditResult)
                        }
                    }
                }
            }
        }
    }
}

/** Value without unit; outside the lab's reference values on a tinted background; "–" without a result. */
@Composable
private fun LabTableCell(result: LabResult?, onClick: (LabResult) -> Unit) {
    Box(
        Modifier
            .height(TABLE_ROW_HEIGHT)
            .fillMaxWidth()
            .padding(3.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (result == null) {
            Text("–", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        } else {
            val status = result.status()
            val outside = status != null
            val color = labStatusColor(status)
            val statusText = status?.let { stringResource(it.labelRes) }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (outside) Modifier.background(color.copy(alpha = 0.12f)) else Modifier)
                    .clickable { onClick(result) }
                    .semantics { if (statusText != null) stateDescription = statusText },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    result.displayValue(withUnit = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (outside) FontWeight.SemiBold else null,
                    color = if (outside) color else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

// --- Entry ---

internal val LabQualifier.symbol: String
    get() = when (this) {
        LabQualifier.EXACT -> "="
        LabQualifier.BELOW -> "<"
        LabQualifier.ABOVE -> ">"
    }

@get:StringRes
private val LabQualifier.descriptionRes: Int
    get() = when (this) {
        LabQualifier.EXACT -> R.string.lab_qualifier_exact
        LabQualifier.BELOW -> R.string.lab_qualifier_below
        LabQualifier.ABOVE -> R.string.lab_qualifier_above
    }

/**
 * Test choice: dropdown menu grouped by category, name and unit; about forty
 * tests no longer fit in a row of chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabTestPicker(test: LabTest, onSelect: (LabTest) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = stringResource(test.labelRes),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.lab_result_test)) },
            suffix = { Text(test.unit) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LabCategory.entries.forEach { category ->
                val options = LabTest.entries.filter { it.category == category }
                if (options.isEmpty()) return@forEach
                Text(
                    text = stringResource(category.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.labelRes)) },
                        trailingIcon = {
                            Text(
                                option.unit,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }
}

/** A new result starts from the reference values of the latest one of the same test in [results]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabResultEditorSheet(
    editing: LabEditing,
    results: List<LabResult>,
    onDismiss: () -> Unit,
    onSave: (LabResult) -> Unit,
    onDelete: (LabResult) -> Unit,
) {
    val initial = editing.result
    var test by remember { mutableStateOf(initial?.test ?: editing.test) }
    var qualifier by remember { mutableStateOf(initial?.qualifier ?: LabQualifier.EXACT) }
    var valueText by remember { mutableStateOf(initial?.let { formatLabValue(it.value, grouping = false) }.orEmpty()) }
    var date by remember { mutableStateOf(initial?.date ?: today()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    // Latest result of the test, whose reference values a new result reuses.
    val source = remember(results, test) { if (initial == null) results.latestWithReference(test) else null }
    // Lab reference values printed on the report, optional.
    var lowText by remember { mutableStateOf(boundText((initial ?: source)?.referenceLow)) }
    var highText by remember { mutableStateOf(boundText((initial ?: source)?.referenceHigh)) }
    val value = parseLabValue(valueText)
    val invalid = valueText.isNotBlank() && value == null
    val low = parseLabBound(lowText)
    val high = parseLabBound(highText)
    val lowInvalid = lowText.isNotBlank() && low == null
    val highInvalid = highText.isNotBlank() && high == null
    val reversed = low != null && high != null && low > high
    val canSave = value != null && !lowInvalid && !highInvalid && !reversed
    val reused = source?.takeIf { lowText == boundText(it.referenceLow) && highText == boundText(it.referenceHigh) }

    LabSheet(onDismiss = onDismiss) {
        Text(
            text = stringResource(if (initial == null) R.string.lab_result_add else R.string.lab_result_edit),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        // Reference values apply to one test only: those of the new one, if known, replace them.
        LabTestPicker(test = test, onSelect = {
            if (it != test) {
                test = it
                val known = if (initial == null) results.latestWithReference(it) else null
                lowText = boundText(known?.referenceLow)
                highText = boundText(known?.referenceHigh)
            }
        })
        // Exact result, or only bounded by the lab's measurement threshold.
        SingleChoiceSegmentedButtonRow(Modifier.width(180.dp)) {
            LabQualifier.entries.forEachIndexed { index, option ->
                val description = stringResource(option.descriptionRes)
                SegmentedButton(
                    selected = qualifier == option,
                    onClick = { qualifier = option },
                    shape = SegmentedButtonDefaults.itemShape(index, LabQualifier.entries.size),
                    icon = {},
                ) {
                    Text(option.symbol, modifier = Modifier.clearAndSetSemantics { contentDescription = description })
                }
            }
        }
        OutlinedTextField(
            value = valueText,
            onValueChange = { valueText = it },
            label = { Text(stringResource(R.string.lab_result_value)) },
            prefix = if (qualifier == LabQualifier.EXACT) null else {
                { Text("${qualifier.symbol} ") }
            },
            suffix = { Text(test.unit) },
            isError = invalid,
            supportingText = if (invalid) {
                { Text(stringResource(R.string.lab_result_value_invalid)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        EditorDateRow(
            label = stringResource(R.string.lab_result_date),
            date = date,
            maxDate = today(),
            onPick = { date = it },
        )
        Text(stringResource(R.string.lab_result_reference_title), style = MaterialTheme.typography.bodyLarge)
        Text(
            // The laboratory may have changed: say where the values come from.
            if (reused != null) {
                stringResource(R.string.lab_result_reference_reused, DateFormats.dayMonthYear(reused.date))
            } else {
                stringResource(R.string.lab_result_reference_desc)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabBoundField(
                text = lowText,
                onChange = { lowText = it },
                label = R.string.lab_result_reference_low,
                unit = test.unit,
                error = when {
                    lowInvalid -> R.string.lab_result_number_invalid
                    reversed -> R.string.lab_result_reference_reversed
                    else -> null
                },
                modifier = Modifier.weight(1f),
            )
            LabBoundField(
                text = highText,
                onChange = { highText = it },
                label = R.string.lab_result_reference_high,
                unit = test.unit,
                error = if (highInvalid) R.string.lab_result_number_invalid else null,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.lab_result_note)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        EditorFooter(
            canDelete = initial != null,
            canSave = canSave,
            onDelete = {
                if (initial != null) onDelete(initial)
                onDismiss()
            },
            onSave = {
                if (value != null && canSave) {
                    val base = initial ?: LabResult(test = test, value = value, date = date)
                    onSave(
                        base.copy(
                            test = test,
                            value = value,
                            date = date,
                            note = note.trim(),
                            qualifier = qualifier,
                            referenceLow = low,
                            referenceHigh = high,
                        )
                    )
                }
                onDismiss()
            },
        )
    }
}

/** Lab bound: zero allowed ("0 – 5"); null if not a positive or zero number. */
private fun parseLabBound(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

private fun boundText(bound: Double?): String = bound?.let { formatLabValue(it, grouping = false) }.orEmpty()

/** Lab bound field, in the test's unit. */
@Composable
private fun LabBoundField(
    text: String,
    onChange: (String) -> Unit,
    @StringRes label: Int,
    unit: String,
    @StringRes error: Int?,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        suffix = { Text(unit) },
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

// --- Test detail ---

/** Chart window; [months] null = whole history. */
internal enum class ChartPeriod(val months: Int?, @StringRes val labelRes: Int) {
    SIX_MONTHS(6, R.string.lab_period_6_months),
    YEAR(12, R.string.lab_period_1_year),
    ALL(null, R.string.lab_period_all),
}

/** Chart then list of a test's results; [history] from most recent to oldest. */
@Composable
internal fun LabResultDetailSheet(
    test: LabTest,
    history: List<LabResult>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (LabResult) -> Unit,
) {
    // The lab's reference values from the latest report draw the band; none without them.
    val reference = history.first().reference()
    val byPeriod = remember(history) {
        val today = today()
        val chronological = history.reversed()
        ChartPeriod.entries.associateWith { period ->
            val months = period.months
            if (months == null) chronological
            else today.minus(months, DateTimeUnit.MONTH).let { since -> chronological.filter { it.date >= since } }
        }
    }
    var period by rememberSaveable { mutableStateOf(ChartPeriod.YEAR) }
    // No point in the chosen window: whole history.
    val shown = if (byPeriod.getValue(period).isEmpty()) ChartPeriod.ALL else period

    LabSheet(onDismiss = onDismiss) {
        Text(
            text = "${stringResource(test.labelRes)} (${test.unit})",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChartPeriod.entries.forEach { option ->
                FilterChip(
                    selected = shown == option,
                    onClick = { period = option },
                    enabled = byPeriod.getValue(option).isNotEmpty(),
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
        }
        LabChart(test = test, points = byPeriod.getValue(shown), reference = reference)
        if (reference != null) {
            Text(
                stringResource(R.string.lab_reference, "${reference.display()} ${test.unit}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column {
            history.forEach { result ->
                val status = result.status()
                ListItem(
                    headlineContent = { Text(result.displayValue()) },
                    supportingContent = {
                        Text(
                            listOf(DateFormats.dayMonthYear(result.date), result.note)
                                .filter { it.isNotBlank() }
                                .joinToString("\n")
                        )
                    },
                    trailingContent = status?.let { { LabStatusLabel(it) } },
                    modifier = Modifier.clickable { onEdit(result) },
                    colors = settingsRowColors(),
                )
            }
        }
        AddButton(onClick = onAdd, modifier = Modifier.align(Alignment.End))
    }
}

/**
 * Value chart, x-positions proportional to elapsed time, over the band of the lab's
 * reference values if any. The vertical axis spans values and bounds; without a lower bound
 * (CRP), it starts at zero. Filled points, in error color outside the lab's reference values,
 * hollow for a threshold ("< 1"). [points] in chronological order, non-empty.
 */
@Composable
private fun LabChart(test: LabTest, points: List<LabResult>, reference: ReferenceRange?) {
    val low = reference?.low
    val high = reference?.high
    val valuesMin = points.minOf { it.value }
    val min = when {
        low != null -> minOf(valuesMin, low)
        high != null -> 0.0
        else -> valuesMin
    }
    val max = listOfNotNull(points.maxOf { it.value }, low, high).max()
    val primary = MaterialTheme.colorScheme.primary
    val inRangeColor = labStatusColor(null)
    val outsideColor = labStatusColor(LabStatus.ABOVE)
    val belowText = stringResource(R.string.lab_status_below)
    val aboveText = stringResource(R.string.lab_status_above)
    val description = stringResource(R.string.lab_chart_description, stringResource(test.labelRes))
    val dates = remember(points) { points.map { it.date } }
    val values = remember(points) { points.map { it.value } }
    TimeChart(
        dates = dates,
        values = values,
        formatTick = ::formatLabValue,
        bubbleLines = { index ->
            val point = points[index]
            buildList {
                add(DateFormats.dayMonthYear(point.date))
                add(point.displayValue())
                when (point.status()) {
                    LabStatus.BELOW -> add(belowText)
                    LabStatus.ABOVE -> add(aboveText)
                    null -> {}
                }
            }
        },
        description = description,
        domainMin = min,
        domainMax = max,
        band = if (low != null || high != null) low to high else null,
        bandLabel = stringResource(R.string.lab_band_label),
        curveColor = primary,
        pointColor = { index -> if (points[index].status() == null) inRangeColor else outsideColor },
        pointHollow = { index -> points[index].qualifier != LabQualifier.EXACT },
        lastLabel = formatLabValue(points.last().value),
    )
}

/** Scrollable modal sheet, modeled on the profile editors. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LabSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}
