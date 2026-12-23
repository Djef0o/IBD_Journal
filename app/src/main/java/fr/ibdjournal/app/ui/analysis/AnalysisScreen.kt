package fr.ibdjournal.app.ui.analysis

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.domain.AnalysisPeriod
import fr.ibdjournal.app.domain.AnalysisSummary
import fr.ibdjournal.app.domain.Symptom
import fr.ibdjournal.app.domain.FoodAnalysis
import fr.ibdjournal.app.domain.FoodLink
import fr.ibdjournal.app.domain.WellbeingFactor
import fr.ibdjournal.app.domain.WellbeingLink
import androidx.annotation.StringRes
import fr.ibdjournal.app.domain.MIN_FOOD_OCCURRENCES
import fr.ibdjournal.app.domain.SymptomDays
import fr.ibdjournal.app.ui.chipRes
import fr.ibdjournal.app.ui.formatDecimal
import fr.ibdjournal.app.ui.labelRes
import fr.ibdjournal.app.ui.theme.bristolColor
import fr.ibdjournal.app.report.shareReport
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AnalysisScreen(
    viewModel: AnalysisViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportingReport by viewModel.exportingReport.collectAsStateWithLifecycle()
    val foods by viewModel.foods.collectAsStateWithLifecycle()
    val flares by viewModel.flares.collectAsStateWithLifecycle()
    val wellbeingLinks by viewModel.wellbeingLinks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Activity context: the share sheet opens on top of the app.
    LaunchedEffect(viewModel) {
        viewModel.reports.collect { result ->
            result
                .onSuccess { uri -> shareReport(context, uri) }
                .onFailure { error ->
                    Log.e("AnalysisScreen", "Report generation failed", error)
                    Toast.makeText(context, R.string.report_error, Toast.LENGTH_LONG).show()
                }
        }
    }
    AnalysisContent(
        state = state,
        onPeriodChange = viewModel::setPeriod,
        exportingReport = exportingReport,
        onExportReport = viewModel::exportReport,
        foods = foods,
        flares = flares,
        wellbeingLinks = wellbeingLinks,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisContent(
    state: AnalysisSummary,
    onPeriodChange: (AnalysisPeriod) -> Unit,
    exportingReport: Boolean,
    onExportReport: () -> Unit,
    foods: FoodAnalysis?,
    flares: List<Flare> = emptyList(),
    wellbeingLinks: List<WellbeingLink> = emptyList(),
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
            Text(
                text = stringResource(state.period.labelRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.analysis_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            // Drives everything below, and the report.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AnalysisPeriod.entries.forEachIndexed { index, period ->
                    SegmentedButton(
                        selected = state.period == period,
                        onClick = { onPeriodChange(period) },
                        shape = SegmentedButtonDefaults.itemShape(index, AnalysisPeriod.entries.size),
                    ) {
                        Text(stringResource(period.chipRes))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // PDF report of the chosen period, to share with the doctor.
            OutlinedButton(
                onClick = onExportReport,
                enabled = !exportingReport,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (exportingReport) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (exportingReport) R.string.report_generating else R.string.report_action),
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.stools.isNotEmpty()) {
                // Another period: back to today, with no day selected.
                key(state.period) { DailyStoolChart(state.stools, state.periodDays, flares) }
            }
            FiguresCard(state)
            if (state.stools.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                ) {
                    Text(
                        text = stringResource(R.string.analysis_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                SymptomsCard(state)
            }
            foods?.let { FoodLinksCard(it) }
            if (wellbeingLinks.isNotEmpty()) WellbeingLinksCard(wellbeingLinks)
        }
    }
}

/** Difference from the previous period, rounded as displayed: [label] is "↑ 3", "↓ 3" or "=". */
private class Change(delta: Double, format: (Double) -> String) {
    private val size = format(abs(delta))
    private val sign = if (size == format(0.0)) 0 else if (delta > 0) 1 else -1

    val label: String = when (sign) {
        1 -> "↑ $size"
        -1 -> "↓ $size"
        else -> "="
    }

    /** For a figure whose rise is a worsening. */
    val severityColor: Color
        @Composable get() = when (sign) {
            1 -> MaterialTheme.colorScheme.error
            -1 -> bristolColor(4)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
}

private fun formatCount(value: Double): String = value.roundToInt().toString()

/** Narrowest figure column, at the normal font size, before switching to several rows. */
private val MIN_FIGURE_WIDTH = 60.dp

/** Key figures of the period side by side, each with its difference from the previous period. */
@Composable
private fun FiguresCard(state: AnalysisSummary) {
    val now = state.figures
    val before = state.previousFigures

    fun change(current: Double?, previous: Double?, format: (Double) -> String) =
        if (current == null || previous == null) null else Change(current - previous, format)

    val stools = change(now.stools.toDouble(), before?.stools?.toDouble(), ::formatCount)
    val bristol = change(now.averageBristol, before?.averageBristol, ::formatDecimal)
    val liquid = change(now.liquidPerDay, before?.liquidPerDay, ::formatDecimal)
    val meals = change(now.meals.toDouble(), before?.meals?.toDouble(), ::formatCount)
    val days = change(now.daysTracked.toDouble(), before?.daysTracked?.toDouble(), ::formatCount)
    // Only liquid stools have a good and a bad direction.
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    val figures: List<@Composable (Modifier) -> Unit> = listOf(
        { Figure(now.stools.toString(), R.string.analysis_stools, stools, neutral, it) },
        { Figure(now.averageBristol?.let(::formatDecimal) ?: "—", R.string.analysis_avg, bristol, neutral, it) },
        {
            Figure(
                now.liquidPerDay?.let(::formatDecimal) ?: "—",
                R.string.analysis_liquid_short,
                liquid,
                liquid?.severityColor ?: neutral,
                it,
            )
        },
        { Figure(now.meals.toString(), R.string.analysis_meals, meals, neutral, it) },
        { Figure(now.daysTracked.toString(), R.string.analysis_days, days, neutral, it) },
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 14.dp)) {
            BoxWithConstraints {
                val fits = maxWidth / figures.size >= MIN_FIGURE_WIDTH * LocalDensity.current.fontScale
                val perRow = if (fits) figures.size else 3
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    figures.chunked(perRow).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { figure -> figure(Modifier.weight(1f)) }
                            if (row.size < perRow) Spacer(Modifier.weight((perRow - row.size).toFloat()))
                        }
                    }
                }
            }
            val periodDays = state.period.days
            if (before != null && periodDays != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.analysis_compare, periodDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = neutral,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun Figure(
    value: String,
    @StringRes label: Int,
    change: Change?,
    changeColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        change?.let {
            Text(
                text = it.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = changeColor,
                maxLines = 1,
            )
        }
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelSmall.copy(hyphens = Hyphens.Auto),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Days affected per symptom over the period, with the difference from the previous period. */
@Composable
private fun SymptomsCard(state: AnalysisSummary) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.analysis_symptoms),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = state.period.days?.let { stringResource(R.string.analysis_symptoms_compare, it.toInt()) }
                    ?: stringResource(R.string.analysis_symptoms_days),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            state.symptomDays.forEach { row -> SymptomRow(row, state.periodDays) }
        }
    }
}

@Composable
private fun SymptomRow(row: SymptomDays, periodDays: Int) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(row.symptom.labelRes),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = pluralStringResource(R.plurals.analysis_symptom_days, row.days, row.days),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            row.previousDays?.let { previous ->
                val change = Change((row.days - previous).toDouble(), ::formatCount)
                val fontSize = MaterialTheme.typography.labelLarge.fontSize
                // Same width on every row, wide enough for an arrow and two digits.
                val width = with(LocalDensity.current) { fontSize.toDp() } * 2.6f
                Spacer(Modifier.width(10.dp))
                Text(
                    text = change.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = change.severityColor,
                    modifier = Modifier.width(width),
                    textAlign = TextAlign.End,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((row.days.toFloat() / periodDays).coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (row.symptom == Symptom.BLOOD) bristolColor(0) else MaterialTheme.colorScheme.primary
                    ),
            )
        }
    }
}

/** Foods that came before bad days more often than usual: an observation, never advice. */
@Composable
private fun FoodLinksCard(foods: FoodAnalysis) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.foodlink_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            if (foods.links.isEmpty()) {
                val usualRate = ((foods.baseline ?: 0.0) * 100).roundToInt()
                Text(
                    text = when {
                        foods.comparedFoods == 0 -> stringResource(R.string.foodlink_empty, MIN_FOOD_OCCURRENCES)
                        foods.mostlyBadDays -> stringResource(R.string.foodlink_mostly_bad, usualRate)
                        else -> stringResource(R.string.foodlink_none, usualRate)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                foods.links.forEach { FoodLinkRow(it) }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.foodlink_caveat),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.foodlink_definition),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Food with its bad-day rate as a bar; the tick marks the usual rate over all days with meals. */
@Composable
private fun FoodLinkRow(link: FoodLink) {
    val badDays = Math.round(link.badRate * link.occurrences).toInt()
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(
            text = link.item.replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = stringResource(
                R.string.foodlink_row,
                badDays,
                link.occurrences,
                Math.round(link.baseline * 100).toInt(),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        RateBar(link.badRate, link.baseline)
    }
}

/** Rate of bad days as a bullet bar: gradient fill, diamond at the usual rate, percent at the end. */
@Composable
private fun RateBar(rate: Double, baseline: Double) {
    val fraction = rate.toFloat().coerceIn(0f, 1f)
    val baseFraction = baseline.toFloat().coerceIn(0f, 1f)
    val color = when {
        rate <= baseline -> MaterialTheme.colorScheme.primary
        rate <= baseline * 1.5 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val marker = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val animated by animateFloatAsState(fraction, tween(600), label = "rate")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(track),
            )
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .height(12.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.7f), color))),
            )
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width * baseFraction
                val cy = size.height / 2
                val r = 5.5.dp.toPx()
                val diamond = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                drawPath(diamond, surface)
                drawPath(diamond, marker, style = Stroke(width = 1.5.dp.toPx()))
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${Math.round(rate * 100)}%",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End,
        )
    }
}

/** Sleep, stress, mood or period that came with bad days more often than usual: shown only when there is one. */
@Composable
private fun WellbeingLinksCard(links: List<WellbeingLink>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = stringResource(R.string.wellbeing_link_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            links.forEach { link ->
                val badDays = Math.round(link.badRate * link.days).toInt()
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(text = stringResource(link.factor.labelRes()), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = stringResource(
                            R.string.wellbeing_link_row,
                            badDays,
                            link.days,
                            Math.round(link.baseline * 100).toInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    RateBar(link.badRate, link.baseline)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.wellbeing_link_caveat),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.wellbeing_link_definition),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@StringRes
internal fun WellbeingFactor.labelRes(): Int = when (this) {
    WellbeingFactor.POOR_SLEEP -> R.string.wellbeing_factor_poor_sleep
    WellbeingFactor.HIGH_STRESS -> R.string.wellbeing_factor_high_stress
    WellbeingFactor.LOW_MOOD -> R.string.wellbeing_factor_low_mood
    WellbeingFactor.PERIOD -> R.string.wellbeing_factor_period
}
