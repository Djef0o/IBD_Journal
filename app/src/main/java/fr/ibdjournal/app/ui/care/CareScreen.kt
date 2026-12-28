package fr.ibdjournal.app.ui.care

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.domain.UpcomingCare
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.upcomingCare
import fr.ibdjournal.app.ui.DividedRows
import fr.ibdjournal.app.ui.SCREEN_MARGIN
import fr.ibdjournal.app.ui.ScreenHeader
import fr.ibdjournal.app.ui.Section
import fr.ibdjournal.app.ui.SectionHeading

/**
 * Weight and lab results, what comes next and the treatments; everything else is a tile with its
 * current state, opening a page of its own.
 */
@Composable
fun CareScreen(
    onOpenLabs: () -> Unit,
    onOpenTravel: () -> Unit,
    onOpenTopic: (CareTopic) -> Unit,
    viewModel: CareViewModel = hiltViewModel(),
) {
    val medications = viewModel.medications.collectAsStateWithLifecycle().value
    val refillAlerts = viewModel.refillAlerts.collectAsStateWithLifecycle().value
    val checkups = viewModel.checkups.collectAsStateWithLifecycle().value
    val labResults = viewModel.labResults.collectAsStateWithLifecycle().value
    val exams = viewModel.exams.collectAsStateWithLifecycle().value
    val doseLogs = viewModel.doseLogs.collectAsStateWithLifecycle().value
    val weights = viewModel.weights.collectAsStateWithLifecycle().value
    val flares = viewModel.flares.collectAsStateWithLifecycle().value
    val vaccinations = viewModel.vaccinations.collectAsStateWithLifecycle().value
    val steroidCourses = viewModel.steroidCourses.collectAsStateWithLifecycle().value
    val doctorQuestions = viewModel.doctorQuestions.collectAsStateWithLifecycle().value
    val appointments = viewModel.appointments.collectAsStateWithLifecycle().value

    if (
        medications == null || refillAlerts == null || checkups == null || labResults == null ||
        exams == null || doseLogs == null || weights == null || flares == null || vaccinations == null ||
        steroidCourses == null || doctorQuestions == null || appointments == null
    ) {
        ScreenHeader(title = stringResource(R.string.care_title))
        return
    }

    var edit by remember { mutableStateOf<CareEdit?>(null) }
    var editLab by remember { mutableStateOf<LabEditing?>(null) }
    val labHistories = remember(labResults) { labHistories(labResults) }
    val permission = rememberNotificationPermission()
    val current = now()
    val today = current.date
    val upcomingExams = exams.filter { it.at >= current }
    val anyReminder = medications.any { it.schedule.enabled || it.refillAlert } ||
        checkups.any { it.schedule.enabled } ||
        upcomingExams.any { it.remindersEnabled } ||
        appointments.any { it.remindersEnabled && it.at >= current }
    val upcoming = upcomingCare(
        now = current,
        medications = medications,
        refillAlerts = refillAlerts,
        checkups = checkups,
        exams = upcomingExams,
        appointments = appointments,
        vaccinations = vaccinations,
    ).take(UPCOMING_SHOWN)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.care_title))

        Column(
            modifier = Modifier.padding(horizontal = SCREEN_MARGIN),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (anyReminder && permission.missing) PermissionCard(onGrant = permission.request)
            CareShortcuts(
                weights = weights,
                labResults = labResults,
                onOpenWeight = {
                    // Nothing to look at yet: straight to the first weighing.
                    if (weights.isEmpty()) edit = CareEdit.WeighIn(null) else onOpenTopic(CareTopic.WEIGHT)
                },
                onAddWeight = { edit = CareEdit.WeighIn(null) },
                onOpenLabs = onOpenLabs,
                onAddLabResult = { editLab = newLabEditing(labHistories) },
            )

            if (upcoming.isNotEmpty()) {
                Section(title = stringResource(R.string.upcoming_title)) {
                    UpcomingTimeline(items = upcoming, today = today) { item ->
                        edit = when (item) {
                            is UpcomingCare.Dose -> CareEdit.Treatment(item.medication)
                            is UpcomingCare.Order -> CareEdit.Treatment(item.medication)
                            is UpcomingCare.Test -> CareEdit.Test(item.checkup)
                            is UpcomingCare.ExamStage -> CareEdit.Examination(item.exam)
                            is UpcomingCare.Visit -> CareEdit.Visit(item.appointment)
                            is UpcomingCare.Vaccine -> CareEdit.Vaccine(item.vaccination)
                        }
                    }
                }
            }

            Section(
                title = stringResource(R.string.treatments_title),
                addLabel = stringResource(R.string.treatment_add),
                onAdd = { edit = CareEdit.Treatment(null) },
                emptyText = if (medications.isEmpty()) stringResource(R.string.treatments_empty) else null,
            ) {
                DividedRows(medications) { medication ->
                    TreatmentRow(medication, doseLogs, onClick = { edit = CareEdit.Treatment(medication) })
                }
            }

            Column {
                SectionHeading(stringResource(R.string.care_tiles_title))
                CareTiles(
                    statuses = listOf(
                        CareTopic.APPOINTMENTS to appointmentsStatus(appointments, current),
                        CareTopic.QUESTIONS to questionsStatus(doctorQuestions),
                        CareTopic.CHECKUPS to checkupsStatus(checkups, current),
                        CareTopic.EXAMS to examsStatus(exams, current),
                        CareTopic.FLARES to flaresStatus(flares, today),
                        CareTopic.STEROIDS to steroidsStatus(steroidCourses, today),
                        CareTopic.VACCINES to vaccinesStatus(vaccinations, today),
                    ),
                    onOpen = onOpenTopic,
                    onOpenTravel = onOpenTravel,
                )
            }
        }
    }

    CareEditorSheet(edit = edit, onClose = { edit = null }, viewModel = viewModel)
    editLab?.let { editing ->
        LabResultEditorSheet(
            editing = editing,
            results = labResults,
            onDismiss = { editLab = null },
            onSave = viewModel::saveLabResult,
            onDelete = viewModel::deleteLabResult,
        )
    }
}

/** Item being edited: null = closed; `item == null` = creation. */
internal data class Editing<T>(val item: T?)

@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.notification_permission_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onGrant) { Text(stringResource(R.string.notification_permission_grant)) }
        }
    }
}

/** Whether an item has a reminder. */
@Composable
internal fun ReminderBell(enabled: Boolean) {
    Icon(
        if (enabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
        contentDescription = stringResource(if (enabled) R.string.reminder_enabled else R.string.reminder_off),
        tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    )
}
