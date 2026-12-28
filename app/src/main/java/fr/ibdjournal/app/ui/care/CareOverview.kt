package fr.ibdjournal.app.ui.care

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bloodtype
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.CheckupType
import fr.ibdjournal.app.data.model.DoseLog
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.REFILL_LEAD_DAYS
import fr.ibdjournal.app.domain.RangePosition
import fr.ibdjournal.app.domain.UpcomingCare
import fr.ibdjournal.app.domain.doseAnswers
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.notification.examStepTitle
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.IconTile
import fr.ibdjournal.app.ui.labelRes
import kotlin.math.roundToInt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/** Rows of the "Up next" card: the page of each topic lists everything. */
internal const val UPCOMING_SHOWN = 5

private val BADGE_SIZE = 36.dp

/** Stock shown as a full bar: a month of treatment ahead. */
private const val STOCK_SCALE_DAYS = 30

/** Doses of the last days, for the adherence. */
private const val ADHERENCE_DAYS = 30

/** Below this number of doses, the segments keep a fixed width instead of filling the row. */
private const val WIDE_STRIP_DOSES = 10

internal val CheckupType.icon: ImageVector
    get() = when (this) {
        CheckupType.BLOOD_TEST -> Icons.Outlined.Bloodtype
        CheckupType.STOOL_TEST -> Icons.Outlined.Science
    }

@Composable
internal fun Checkup.title(): String {
    val name = stringResource(type.labelRes)
    return if (note.isBlank()) name else "$name · $note"
}

internal val Medication.title: String get() = listOf(name, dosage).filter { it.isNotBlank() }.joinToString(" · ")

/** What comes next, along a line: the nearest item stands out, a tap opens it. [items] nearest first. */
@Composable
internal fun UpcomingTimeline(items: List<UpcomingCare>, today: LocalDate, onOpen: (UpcomingCare) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        items.forEachIndexed { index, item ->
            UpcomingRow(
                item = item,
                today = today,
                first = index == 0,
                last = index == items.lastIndex,
                onClick = { onOpen(item) },
            )
        }
    }
}

@Composable
private fun UpcomingRow(item: UpcomingCare, today: LocalDate, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    val days = today.daysUntil(item.at.date)
    val delay = when (days) {
        0 -> stringResource(R.string.today)
        1 -> stringResource(R.string.upcoming_tomorrow)
        else -> pluralStringResource(R.plurals.upcoming_in_days, days, days)
    }
    // Large text: the delay goes under the date instead of squeezing the title.
    val delayBelow = LocalDensity.current.fontScale > 1.3f
    val delayText: @Composable () -> Unit = {
        Text(
            text = delay,
            style = MaterialTheme.typography.labelLarge,
            color = if (first) colors.primary else colors.onSurfaceVariant,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .drawBehind {
                val x = (16.dp + BADGE_SIZE / 2).toPx()
                val middle = size.height / 2
                drawLine(
                    color = line,
                    start = Offset(x, if (first) middle else 0f),
                    end = Offset(x, if (last) middle else size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(BADGE_SIZE).background(if (first) colors.primary else colors.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon(),
                contentDescription = null,
                tint = if (first) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = if (item.allDay) DateFormats.weekdayDayMonth(item.at.date) else dateTimeLabel(item.at),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            if (delayBelow) delayText()
        }
        if (!delayBelow) {
            Spacer(Modifier.width(8.dp))
            delayText()
        }
    }
}

private fun UpcomingCare.icon(): ImageVector = when (this) {
    is UpcomingCare.Dose -> Icons.Outlined.Medication
    is UpcomingCare.Order -> Icons.Outlined.ShoppingCart
    is UpcomingCare.Test -> checkup.type.icon
    is UpcomingCare.ExamStage -> Icons.Outlined.MedicalServices
    is UpcomingCare.Visit -> Icons.Outlined.Event
    is UpcomingCare.Vaccine -> Icons.Outlined.Vaccines
}

@Composable
private fun UpcomingCare.title(): String = when (this) {
    is UpcomingCare.Dose -> medication.title
    is UpcomingCare.Order -> stringResource(R.string.calendar_refill_title, medication.name)
    is UpcomingCare.Test -> checkup.title()
    is UpcomingCare.ExamStage -> examStepTitle(LocalContext.current, exam, step)
    is UpcomingCare.Visit -> stringResource(appointment.kind.nameRes())
    is UpcomingCare.Vaccine -> stringResource(vaccination.type.nameRes())
}

/** Treatment: its rhythm, what is left in the box and the answers of the last 30 days. */
@Composable
internal fun TreatmentRow(medication: Medication, logs: List<DoseLog>, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        IconTile(Icons.Outlined.Medication)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(medication.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = scheduleStatus(medication.schedule),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                ReminderBell(medication.schedule.enabled)
            }
            StockGauge(medication)
            AdherenceStrip(medication, logs)
        }
    }
}

/** Intakes left and the day they run out, over a bar that is full with a month ahead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockGauge(medication: Medication) {
    val status = stockStatus(medication) ?: return
    val colors = MaterialTheme.colorScheme
    val current = now()
    val empty = medication.stockDoses == 0
    val runsOut = medication.stockOutAt(current)?.date
    val daysLeft = if (empty) 0 else runsOut?.let { current.date.daysUntil(it) }
    val color = if (daysLeft != null && daysLeft <= REFILL_LEAD_DAYS) colors.error else colors.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(status, style = MaterialTheme.typography.bodyMedium)
            if (runsOut != null && !empty) {
                Text(
                    text = stringResource(R.string.stock_runs_out, DateFormats.dayMonthInline(runsOut)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (daysLeft != null) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.outlineVariant)) {
                Box(
                    Modifier
                        .fillMaxWidth((daysLeft / STOCK_SCALE_DAYS.toFloat()).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(color, CircleShape),
                )
            }
        }
    }
}

/**
 * One segment per dose of the last [ADHERENCE_DAYS] days: taken, missed or without an answer.
 * Nothing while no dose has been answered: an empty strip would suggest missed doses.
 */
@Composable
private fun AdherenceStrip(medication: Medication, logs: List<DoseLog>) {
    val current = now()
    val answers = doseAnswers(medication, logs, current.date.minus(ADHERENCE_DAYS - 1, DateTimeUnit.DAY), current)
    if (answers.all { it == null }) return
    val colors = MaterialTheme.colorScheme
    val taken = answers.count { it == DoseStatus.TAKEN }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = pluralStringResource(
                R.plurals.treatment_adherence,
                answers.size,
                taken,
                answers.size,
                (taken * 100.0 / answers.size).roundToInt(),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            answers.forEach { answer ->
                val color = when (answer) {
                    DoseStatus.TAKEN -> colors.primary
                    DoseStatus.MISSED -> colors.error
                    null -> colors.outlineVariant
                }
                Box(
                    (if (answers.size < WIDE_STRIP_DOSES) Modifier.width(24.dp) else Modifier.weight(1f))
                        .height(8.dp)
                        .background(color, RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}

/** Latest value placed on the laboratory's values: tinted band, dot in [color]. The text beside it says the same. */
@Composable
internal fun RangeBar(position: RangePosition, color: Color, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val track = colors.outlineVariant
    val band = colors.primary.copy(alpha = 0.45f)
    val ring = colors.surface
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val thickness = 6.dp.toPx()
        val radius = CornerRadius(thickness / 2)
        val top = (size.height - thickness) / 2
        drawRoundRect(track, Offset(0f, top), Size(size.width, thickness), radius)
        drawRoundRect(
            color = band,
            topLeft = Offset(position.low * size.width, top),
            size = Size((position.high - position.low) * size.width, thickness),
            cornerRadius = radius,
        )
        val dot = 5.dp.toPx()
        val edge = dot + 2.dp.toPx()
        val center = Offset(edge + position.value * (size.width - 2 * edge), size.height / 2)
        drawCircle(ring, edge, center)
        drawCircle(color, dot, center)
    }
}
