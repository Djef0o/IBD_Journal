package fr.ibdjournal.app.ui.care

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.domain.ExamStep
import fr.ibdjournal.app.domain.anesthesiaMissing
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.steps
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.DividedRows
import fr.ibdjournal.app.ui.IconTile
import fr.ibdjournal.app.ui.SCREEN_MARGIN
import fr.ibdjournal.app.ui.ScreenHeader
import fr.ibdjournal.app.ui.SectionCard
import fr.ibdjournal.app.ui.labelRes
import fr.ibdjournal.app.ui.settings.settingsRowColors
import kotlinx.coroutines.flow.StateFlow

/** Everything recorded about one [topic] of the Care tab. */
@Composable
fun CareTopicScreen(topic: CareTopic, onBack: () -> Unit, viewModel: CareViewModel = hiltViewModel()) {
    var edit by remember { mutableStateOf<CareEdit?>(null) }

    @Composable
    fun <T> whenRead(flow: StateFlow<T?>, page: @Composable (T) -> Unit) {
        val value = flow.collectAsStateWithLifecycle().value
        if (value == null) ScreenHeader(title = stringResource(topic.title), onBack = onBack) else page(value)
    }

    when (topic) {
        CareTopic.APPOINTMENTS -> whenRead(viewModel.appointments) { appointments ->
            AppointmentsPage(appointments, onEdit = { edit = CareEdit.Visit(it) }, onBack = onBack)
        }
        CareTopic.QUESTIONS -> whenRead(viewModel.doctorQuestions) { questions ->
            QuestionsPage(questions, viewModel::saveDoctorQuestion, viewModel::deleteDoctorQuestion, onBack)
        }
        CareTopic.CHECKUPS -> whenRead(viewModel.checkups) { checkups ->
            CheckupsPage(checkups, onEdit = { edit = CareEdit.Test(it) }, onBack = onBack)
        }
        CareTopic.EXAMS -> whenRead(viewModel.exams) { exams ->
            ExamsPage(exams, onEdit = { edit = CareEdit.Examination(it) }, onBack = onBack)
        }
        CareTopic.FLARES -> whenRead(viewModel.flares) { flares ->
            FlaresPage(flares, viewModel::saveFlare, viewModel::deleteFlare, onBack)
        }
        CareTopic.STEROIDS -> whenRead(viewModel.steroidCourses) { courses ->
            SteroidsPage(courses, viewModel::saveSteroidCourse, viewModel::deleteSteroidCourse, onBack)
        }
        CareTopic.VACCINES -> whenRead(viewModel.vaccinations) { vaccinations ->
            VaccinationsPage(vaccinations, onEdit = { edit = CareEdit.Vaccine(it) }, onBack = onBack)
        }
        CareTopic.WEIGHT -> whenRead(viewModel.weights) { weights ->
            WeightPage(weights, onEdit = { edit = CareEdit.WeighIn(it) }, onBack = onBack)
        }
    }
    CareEditorSheet(edit = edit, onClose = { edit = null }, viewModel = viewModel)
}

/** Title with a back button and a "+" ([addLabel] read by screen readers), above the scrolling [content]. */
@Composable
internal fun CarePage(
    title: String,
    addLabel: String,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = title, onBack = onBack) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = addLabel, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = SCREEN_MARGIN, end = SCREEN_MARGIN, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** A [CarePage] made of one card of rows; [emptyText] replaces it when there is nothing to list. */
@Composable
internal fun CareListPage(
    title: String,
    addLabel: String,
    onAdd: () -> Unit,
    onBack: () -> Unit,
    emptyText: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    CarePage(title = title, addLabel = addLabel, onAdd = onAdd, onBack = onBack) { SectionCard(emptyText, content) }
}

@Composable
private fun CheckupsPage(checkups: List<Checkup>, onEdit: (Checkup?) -> Unit, onBack: () -> Unit) {
    CareListPage(
        title = stringResource(R.string.checkups_title),
        addLabel = stringResource(R.string.checkup_add),
        onAdd = { onEdit(null) },
        onBack = onBack,
        emptyText = if (checkups.isEmpty()) stringResource(R.string.checkups_empty) else null,
    ) {
        DividedRows(checkups) { checkup -> CheckupRow(checkup, onClick = { onEdit(checkup) }) }
    }
}

/** Upcoming exams, nearest first, then the past ones, most recent first. */
@Composable
private fun ExamsPage(exams: List<Exam>, onEdit: (Exam?) -> Unit, onBack: () -> Unit) {
    val current = now()
    val (upcoming, past) = exams.partition { it.at >= current }
    CareListPage(
        title = stringResource(R.string.exams_title),
        addLabel = stringResource(R.string.exam_add),
        onAdd = { onEdit(null) },
        onBack = onBack,
        emptyText = if (exams.isEmpty()) stringResource(R.string.exams_empty) else null,
    ) {
        DividedRows(upcoming.sortedBy { it.at } + past.sortedByDescending { it.at }) { exam ->
            ExamRow(exam = exam, upcoming = exam.at >= current, onClick = { onEdit(exam) })
        }
    }
}

@Composable
private fun CheckupRow(checkup: Checkup, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(checkup.title(), fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(scheduleStatus(checkup.schedule)) },
        leadingContent = { IconTile(checkup.type.icon) },
        trailingContent = { ReminderBell(checkup.schedule.enabled) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = settingsRowColors(),
    )
}

/**
 * Exam: date, next preparation step and, before the exam, the anesthesia
 * appointment to book. A past exam is greyed out.
 */
@Composable
private fun ExamRow(exam: Exam, upcoming: Boolean, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val current = now()
    val next = if (upcoming) exam.steps().firstOrNull { it.at >= current && it.step != ExamStep.EXAM } else null
    val nextLine = next?.let {
        stringResource(
            R.string.exam_next_step,
            stringResource(it.step.labelRes),
            // The diet starts on a given day: the reminder time adds nothing.
            if (it.step == ExamStep.DIET) DateFormats.weekdayDayMonth(it.at.date) else dateTimeLabel(it.at),
        )
    }
    val warning = when {
        !upcoming -> null
        exam.anesthesiaMissing() -> stringResource(R.string.exam_anesthesia_missing)
        else -> null
    }
    val lines = listOfNotNull(exam.note.ifBlank { null }, nextLine)
    ListItem(
        headlineContent = {
            Text(
                text = "${stringResource(exam.type.labelRes)} · ${dateTimeLabel(exam.at)}",
                fontWeight = FontWeight.SemiBold,
                color = if (upcoming) Color.Unspecified else muted,
            )
        },
        supportingContent = if (lines.isEmpty() && warning == null) null else {
            {
                Column {
                    if (lines.isNotEmpty()) Text(lines.joinToString("\n"), color = muted)
                    warning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        leadingContent = {
            IconTile(Icons.Outlined.MedicalServices, if (upcoming) MaterialTheme.colorScheme.primary else muted)
        },
        trailingContent = if (!upcoming) null else {
            { ReminderBell(exam.remindersEnabled) }
        },
        modifier = Modifier.clickable(onClick = onClick),
        colors = settingsRowColors(),
    )
}
