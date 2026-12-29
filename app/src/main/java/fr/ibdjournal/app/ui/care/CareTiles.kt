package fr.ibdjournal.app.ui.care

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.DoctorQuestion
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.SteroidCourse
import fr.ibdjournal.app.data.model.Vaccination
import fr.ibdjournal.app.domain.anesthesiaMissing
import fr.ibdjournal.app.domain.dayNumberOn
import fr.ibdjournal.app.domain.doseOn
import fr.ibdjournal.app.domain.end
import fr.ibdjournal.app.domain.isActiveOn
import fr.ibdjournal.app.domain.ongoingOn
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.IconTile
import fr.ibdjournal.app.ui.card
import fr.ibdjournal.app.ui.longestWordWidth
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

private val TILE_GAP = 12.dp
private val TILE_PADDING = 14.dp

/** Part of the Care tab with a page of its own; [tileTitle] is the short name on its tile. */
enum class CareTopic(@StringRes val title: Int, val icon: ImageVector, @StringRes val tileTitle: Int = title) {
    APPOINTMENTS(R.string.appointmentui_title, Icons.Outlined.Event),
    QUESTIONS(R.string.question_title, Icons.Outlined.QuestionAnswer, R.string.care_tile_questions),
    CHECKUPS(R.string.checkups_title, Icons.Outlined.Science, R.string.care_tile_checkups),
    EXAMS(R.string.exams_title, Icons.Outlined.MedicalServices),
    FLARES(R.string.flare_title, Icons.Outlined.Whatshot),
    STEROIDS(R.string.steroid_title, Icons.Outlined.Medication),
    VACCINES(R.string.vaccine_title, Icons.Outlined.Vaccines),

    /** Opened from its card at the top of the tab, not from a tile. */
    WEIGHT(R.string.weight_title, Icons.Outlined.MonitorWeight),
}

/** What a tile says of its topic; [alert]: something to do, not a state that lasts, such as a flare. */
internal class TileStatus(val text: String, val alert: Boolean = false)

@Composable
private fun nothingNoted() = TileStatus(stringResource(R.string.day_card_none))

@Composable
private fun planned(date: LocalDate?) =
    TileStatus(date?.let(DateFormats::weekdayDayMonth) ?: stringResource(R.string.care_tile_nothing_planned))

@Composable
internal fun appointmentsStatus(appointments: List<Appointment>, now: LocalDateTime): TileStatus =
    planned(appointments.filter { it.at >= now }.minOfOrNull { it.at }?.date)

@Composable
internal fun questionsStatus(questions: List<DoctorQuestion>): TileStatus {
    val open = questions.count { !it.done }
    return if (open == 0) nothingNoted() else TileStatus(pluralStringResource(R.plurals.care_tile_to_ask, open, open))
}

@Composable
internal fun checkupsStatus(checkups: List<Checkup>, now: LocalDateTime): TileStatus =
    planned(checkups.mapNotNull { it.schedule.nextOccurrence(now) }.minOrNull()?.date)

@Composable
internal fun examsStatus(exams: List<Exam>, now: LocalDateTime): TileStatus {
    val upcoming = exams.filter { it.at >= now }
    return if (upcoming.any { it.anesthesiaMissing() }) {
        TileStatus(stringResource(R.string.exam_anesthesia_missing), alert = true)
    } else {
        planned(upcoming.minOfOrNull { it.at }?.date)
    }
}

@Composable
internal fun flaresStatus(flares: List<Flare>, today: LocalDate): TileStatus {
    val ongoing = flares.ongoingOn(today)
    if (ongoing != null) {
        return TileStatus(stringResource(R.string.flaremark_day, ongoing.dayNumberOn(today) ?: 1))
    }
    val end = flares.mapNotNull { it.end }.maxOrNull() ?: return nothingNoted()
    return TileStatus(stringResource(R.string.care_tile_until, DateFormats.dayMonthYear(end)))
}

@Composable
internal fun steroidsStatus(courses: List<SteroidCourse>, today: LocalDate): TileStatus {
    val dose = courses.filter { it.isActiveOn(today) }.maxByOrNull { it.start }?.doseOn(today)
    if (dose != null) return TileStatus(stringResource(R.string.steroid_today_dose, formatMg(dose)))
    val next = courses.filter { it.start > today }.minOfOrNull { it.start }
    if (next != null) return TileStatus(stringResource(R.string.care_tile_from, DateFormats.dayMonthYear(next)))
    val end = courses.maxOfOrNull { it.end } ?: return nothingNoted()
    return TileStatus(stringResource(R.string.care_tile_until, DateFormats.dayMonthYear(end)))
}

/** The nearest due date, overdue ones included; without any, the latest dose. */
@Composable
internal fun vaccinesStatus(vaccinations: List<Vaccination>, today: LocalDate): TileStatus {
    val latest = vaccinations.groupBy { it.type }.values.map { doses -> doses.maxBy { it.date } }
    if (latest.isEmpty()) return nothingNoted()
    val due = latest.mapNotNull { it.nextDue }.minOrNull()
        ?: return TileStatus(stringResource(R.string.vaccine_last, DateFormats.dayMonthYear(latest.maxOf { it.date })))
    val overdue = due < today
    return TileStatus(
        text = stringResource(
            if (overdue) R.string.vaccine_overdue else R.string.vaccine_next,
            DateFormats.dayMonthYear(due),
        ),
        alert = overdue,
    )
}

/** The topics of the tab two by two, then the travel pack; one per row when a word would be cut. */
@Composable
internal fun CareTiles(
    statuses: List<Pair<CareTopic, TileStatus>>,
    onOpen: (CareTopic) -> Unit,
    onOpenTravel: () -> Unit,
) {
    val tiles = statuses.map { (topic, status) ->
        TileContent(stringResource(topic.tileTitle), topic.icon, status) { onOpen(topic) }
    } + TileContent(
        title = stringResource(R.string.travel_title),
        icon = Icons.Outlined.Flight,
        status = TileStatus(stringResource(R.string.travel_row_title)),
        onClick = onOpenTravel,
    )
    val longestWord = longestWordWidth(
        tiles.map { it.title },
        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
    )
    BoxWithConstraints {
        val columns = if (longestWord <= (maxWidth - TILE_GAP) / 2 - TILE_PADDING * 2) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            tiles.chunked(columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                ) {
                    row.forEach { tile ->
                        Tile(tile, iconBeside = columns == 1, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

private class TileContent(
    val title: String,
    val icon: ImageVector,
    val status: TileStatus,
    val onClick: () -> Unit,
)

@Composable
private fun Tile(tile: TileContent, iconBeside: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val alert = tile.status.alert
    val icon = @Composable { IconTile(tile.icon, if (alert) colors.error else colors.primary) }
    val texts = @Composable {
        Text(text = tile.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text = tile.status.text,
            style = MaterialTheme.typography.bodySmall,
            color = if (alert) colors.onErrorContainer else colors.onSurfaceVariant,
        )
    }
    Surface(
        onClick = tile.onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (alert) colors.errorContainer.copy(alpha = 0.4f) else colors.card,
        contentColor = if (alert) colors.onErrorContainer else colors.onSurface,
    ) {
        if (iconBeside) {
            Row(
                modifier = Modifier.padding(TILE_PADDING),
                horizontalArrangement = Arrangement.spacedBy(TILE_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icon()
                Column { texts() }
            }
        } else {
            Column(Modifier.padding(TILE_PADDING)) {
                icon()
                Spacer(Modifier.height(10.dp))
                texts()
            }
        }
    }
}
