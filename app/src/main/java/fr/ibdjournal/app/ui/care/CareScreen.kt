package fr.ibdjournal.app.ui.care

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.domain.RefillAlert
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.DoseLog
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.ExamType
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.LabTest
import fr.ibdjournal.app.data.model.LabQualifier
import fr.ibdjournal.app.data.model.CheckupType
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RepeatUnit
import fr.ibdjournal.app.data.model.Weight
import fr.ibdjournal.app.ui.settings.settingsRowColors
import fr.ibdjournal.app.ui.theme.IBDJournalTheme
import fr.ibdjournal.app.domain.ExamStep
import fr.ibdjournal.app.domain.anesthesiaMissing
import fr.ibdjournal.app.domain.steps
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.labelRes
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.DividedRows
import fr.ibdjournal.app.ui.IconTile
import fr.ibdjournal.app.ui.SCREEN_MARGIN
import fr.ibdjournal.app.ui.ScreenHeader
import fr.ibdjournal.app.ui.Section
import fr.ibdjournal.app.domain.UpcomingCare
import fr.ibdjournal.app.domain.upcomingCare
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.atTime
import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.AppointmentKind
import fr.ibdjournal.app.data.model.DoctorQuestion
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.SteroidCourse
import fr.ibdjournal.app.data.model.SteroidStep
import fr.ibdjournal.app.data.model.Vaccination
import fr.ibdjournal.app.data.model.VaccineType

@Composable
fun CareScreen(onOpenLabs: () -> Unit, onOpenTravel: () -> Unit, viewModel: CareViewModel = hiltViewModel()) {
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

    CareContent(
        medications = medications,
        refillAlerts = refillAlerts,
        checkups = checkups,
        labResults = labResults,
        doseLogs = doseLogs,
        onSaveMedication = viewModel::saveMedication,
        onDeleteMedication = viewModel::deleteMedication,
        onSaveCheckup = viewModel::saveCheckup,
        onDeleteCheckup = viewModel::deleteCheckup,
        onSaveLabResult = viewModel::saveLabResult,
        onDeleteLabResult = viewModel::deleteLabResult,
        exams = exams,
        onSaveExam = viewModel::saveExam,
        onDeleteExam = viewModel::deleteExam,
        onOpenLabs = onOpenLabs,
        onOpenTravel = onOpenTravel,
        weights = weights,
        onSaveWeight = viewModel::saveWeight,
        onDeleteWeight = viewModel::deleteWeight,
        flares = flares,
        onSaveFlare = viewModel::saveFlare,
        onDeleteFlare = viewModel::deleteFlare,
        vaccinations = vaccinations,
        onSaveVaccination = viewModel::saveVaccination,
        onDeleteVaccination = viewModel::deleteVaccination,
        steroidCourses = steroidCourses,
        onSaveSteroidCourse = viewModel::saveSteroidCourse,
        onDeleteSteroidCourse = viewModel::deleteSteroidCourse,
        doctorQuestions = doctorQuestions,
        onSaveDoctorQuestion = viewModel::saveDoctorQuestion,
        onDeleteDoctorQuestion = viewModel::deleteDoctorQuestion,
        appointments = appointments,
        onSaveAppointment = viewModel::saveAppointment,
        onDeleteAppointment = viewModel::deleteAppointment,
    )
}

/** Item being edited: null = closed; `item == null` = creation. */
internal data class Editing<T>(val item: T?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CareContent(
    medications: List<Medication>,
    checkups: List<Checkup>,
    labResults: List<LabResult>,
    doseLogs: List<DoseLog>,
    onSaveMedication: (Medication) -> Unit,
    onDeleteMedication: (Medication) -> Unit,
    onSaveCheckup: (Checkup) -> Unit,
    onDeleteCheckup: (Checkup) -> Unit,
    refillAlerts: Map<Long, RefillAlert> = emptyMap(),
    onSaveLabResult: (LabResult) -> Unit = {},
    onDeleteLabResult: (LabResult) -> Unit = {},
    onOpenLabs: () -> Unit = {},
    onOpenTravel: () -> Unit = {},
    exams: List<Exam> = emptyList(),
    onSaveExam: (Exam) -> Unit = {},
    onDeleteExam: (Exam) -> Unit = {},
    weights: List<Weight> = emptyList(),
    onSaveWeight: (Weight) -> Unit = {},
    onDeleteWeight: (Weight) -> Unit = {},
    flares: List<Flare> = emptyList(),
    onSaveFlare: (Flare) -> Unit = {},
    onDeleteFlare: (Flare) -> Unit = {},
    vaccinations: List<Vaccination> = emptyList(),
    onSaveVaccination: (Vaccination) -> Unit = {},
    onDeleteVaccination: (Vaccination) -> Unit = {},
    steroidCourses: List<SteroidCourse> = emptyList(),
    onSaveSteroidCourse: (SteroidCourse) -> Unit = {},
    onDeleteSteroidCourse: (SteroidCourse) -> Unit = {},
    doctorQuestions: List<DoctorQuestion> = emptyList(),
    onSaveDoctorQuestion: (DoctorQuestion) -> Unit = {},
    onDeleteDoctorQuestion: (DoctorQuestion) -> Unit = {},
    appointments: List<Appointment> = emptyList(),
    onSaveAppointment: (Appointment) -> Unit = {},
    onDeleteAppointment: (Appointment) -> Unit = {},
) {
    val context = LocalContext.current
    var editMedication by remember { mutableStateOf<Editing<Medication>?>(null) }
    var editCheckup by remember { mutableStateOf<Editing<Checkup>?>(null) }
    var editExam by remember { mutableStateOf<Editing<Exam>?>(null) }
    var editWeight by remember { mutableStateOf<Editing<Weight>?>(null) }
    var weightHistory by remember { mutableStateOf(false) }
    var editAppointment by remember { mutableStateOf<Editing<Appointment>?>(null) }
    var editVaccination by remember { mutableStateOf<Editing<Vaccination>?>(null) }
    var editLab by remember { mutableStateOf<LabEditing?>(null) }
    var labDetail by remember { mutableStateOf<LabTest?>(null) }
    val labHistories = remember(labResults) { labHistories(labResults) }
    val scope = rememberCoroutineScope()
    // The weight section further down the page, for its shortcut.
    val weightSection = remember { BringIntoViewRequester() }

    var notificationsGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> notificationsGranted = granted }
    // Asks for permission when the user enables a reminder.
    val requestPermissionIfNeeded = { notifies: Boolean ->
        if (notifies && !notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val current = now()
    // Upcoming: nearest first; past ones after, from most recent to oldest.
    val upcomingExams = exams.filter { it.at >= current }.sortedBy { it.at }
    val pastExams = exams.filter { it.at < current }.sortedByDescending { it.at }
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
            if (anyReminder && !notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(onGrant = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) })
            }
            CareShortcuts(
                weights = weights,
                labResults = labResults,
                onOpenWeight = {
                    // Nothing to look at yet: straight to the first weighing.
                    if (weights.isEmpty()) editWeight = Editing(null)
                    else scope.launch { weightSection.bringIntoView() }
                },
                onAddWeight = { editWeight = Editing(null) },
                onOpenLabs = onOpenLabs,
                onAddLabResult = { editLab = newLabEditing(labHistories) },
            )

            if (upcoming.isNotEmpty()) {
                Section(title = stringResource(R.string.upcoming_title)) {
                    UpcomingTimeline(items = upcoming, today = current.date) { item ->
                        when (item) {
                            is UpcomingCare.Dose -> editMedication = Editing(item.medication)
                            is UpcomingCare.Order -> editMedication = Editing(item.medication)
                            is UpcomingCare.Test -> editCheckup = Editing(item.checkup)
                            is UpcomingCare.ExamStage -> editExam = Editing(item.exam)
                            is UpcomingCare.Visit -> editAppointment = Editing(item.appointment)
                            is UpcomingCare.Vaccine -> editVaccination = Editing(item.vaccination)
                        }
                    }
                }
            }

            Section(
                title = stringResource(R.string.treatments_title),
                addLabel = stringResource(R.string.treatment_add),
                onAdd = { editMedication = Editing(null) },
                emptyText = if (medications.isEmpty()) stringResource(R.string.treatments_empty) else null,
            ) {
                DividedRows(medications) { medication ->
                    TreatmentRow(medication, doseLogs, onClick = { editMedication = Editing(medication) })
                }
            }

            LabRangesSection(
                histories = labHistories,
                onOpenTest = { labDetail = it },
                onOpenAll = onOpenLabs,
                onAdd = { editLab = newLabEditing(labHistories) },
            )

            Section(
                title = stringResource(R.string.weight_title),
                modifier = Modifier.bringIntoViewRequester(weightSection),
                addLabel = stringResource(R.string.weight_add),
                onAdd = { editWeight = Editing(null) },
                emptyText = if (weights.isEmpty()) stringResource(R.string.weights_empty) else null,
            ) {
                WeightSummary(weights = weights, onOpenHistory = { weightHistory = true })
            }

            Section(
                title = stringResource(R.string.checkups_title),
                addLabel = stringResource(R.string.checkup_add),
                onAdd = { editCheckup = Editing(null) },
                emptyText = if (checkups.isEmpty()) stringResource(R.string.checkups_empty) else null,
            ) {
                DividedRows(checkups) { checkup ->
                    CheckupRow(checkup, onClick = { editCheckup = Editing(checkup) })
                }
            }

            Section(
                title = stringResource(R.string.exams_title),
                addLabel = stringResource(R.string.exam_add),
                onAdd = { editExam = Editing(null) },
                emptyText = if (exams.isEmpty()) stringResource(R.string.exams_empty) else null,
            ) {
                DividedRows(upcomingExams + pastExams) { exam ->
                    ExamRow(exam = exam, upcoming = exam.at >= current, onClick = { editExam = Editing(exam) })
                }
            }

            AppointmentsSection(appointments = appointments, onEdit = { editAppointment = it })
            QuestionsSection(
                questions = doctorQuestions,
                onSave = onSaveDoctorQuestion,
                onDelete = onDeleteDoctorQuestion,
            )

            FlaresSection(flares = flares, onSave = onSaveFlare, onDelete = onDeleteFlare)
            SteroidSection(courses = steroidCourses, onSave = onSaveSteroidCourse, onDelete = onDeleteSteroidCourse)
            VaccinationsSection(vaccinations = vaccinations, onEdit = { editVaccination = it })

            Section(title = stringResource(R.string.travel_title)) {
                ListItem(
                    headlineContent = {
                        Text(stringResource(R.string.travel_row_title), fontWeight = FontWeight.SemiBold)
                    },
                    supportingContent = { Text(stringResource(R.string.travel_row_desc)) },
                    leadingContent = { IconTile(Icons.Outlined.Flight) },
                    modifier = Modifier.clickable(onClick = onOpenTravel),
                    colors = settingsRowColors(),
                )
            }
        }
    }

    editMedication?.let { editing ->
        MedicationEditorSheet(
            initial = editing.item,
            onDismiss = { editMedication = null },
            onSave = { onSaveMedication(it); requestPermissionIfNeeded(it.schedule.enabled || it.refillAlert) },
            onDelete = onDeleteMedication,
            lastRefillAlert = editing.item?.let { refillAlerts[it.id] },
        )
    }
    editCheckup?.let { editing ->
        CheckupEditorSheet(
            initial = editing.item,
            onDismiss = { editCheckup = null },
            onSave = { onSaveCheckup(it); requestPermissionIfNeeded(it.schedule.enabled) },
            onDelete = onDeleteCheckup,
        )
    }
    editExam?.let { editing ->
        ExamEditorSheet(
            initial = editing.item,
            onDismiss = { editExam = null },
            onSave = { onSaveExam(it); requestPermissionIfNeeded(it.remindersEnabled) },
            onDelete = onDeleteExam,
        )
    }
    // The history hides during entry to avoid stacking two sheets, then comes back.
    if (weightHistory && weights.isNotEmpty() && editWeight == null) {
        WeightHistorySheet(
            weights = weights,
            onDismiss = { weightHistory = false },
            onAdd = { editWeight = Editing(null) },
            onEdit = { editWeight = Editing(it) },
        )
    }
    editWeight?.let { editing ->
        WeightEditorSheet(
            initial = editing.item,
            weights = weights,
            onDismiss = { editWeight = null },
            onSave = onSaveWeight,
            onDelete = onDeleteWeight,
        )
    }
    editAppointment?.let { editing ->
        AppointmentEditorSheet(
            initial = editing.item,
            onDismiss = { editAppointment = null },
            onSave = { onSaveAppointment(it); requestPermissionIfNeeded(it.remindersEnabled && it.at >= current) },
            onDelete = onDeleteAppointment,
        )
    }
    editVaccination?.let { editing ->
        VaccinationEditorSheet(
            initial = editing.item,
            onDismiss = { editVaccination = null },
            onSave = { onSaveVaccination(it); requestPermissionIfNeeded(it.reminderEnabled) },
            onDelete = onDeleteVaccination,
        )
    }
    LabSheets(
        results = labResults,
        histories = labHistories,
        detail = labDetail,
        onDetail = { labDetail = it },
        editing = editLab,
        onEditing = { editLab = it },
        onSave = onSaveLabResult,
        onDelete = onDeleteLabResult,
    )
}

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

private fun hasNotificationPermission(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

@Preview(showBackground = true)
@Composable
private fun CarePreview() {
    val today = today()
    IBDJournalTheme {
        CareContent(
            medications = listOf(
                Medication(1, "Mesalazine", "2 g", ReminderSchedule(startDate = today)),
                Medication(
                    2, "Adalimumab", "40 mg",
                    ReminderSchedule(startDate = today, repeatEvery = 2, repeatUnit = RepeatUnit.WEEK),
                ),
            ),
            checkups = listOf(
                Checkup(1, CheckupType.STOOL_TEST, "Calprotectine", ReminderSchedule(startDate = today.plus(10, DateTimeUnit.DAY), repeatUnit = RepeatUnit.ONCE)),
            ),
            exams = listOf(
                Exam(1, ExamType.COLONOSCOPY, today.plus(18, DateTimeUnit.DAY).atTime(9, 30)),
            ),
            doctorQuestions = listOf(
                DoctorQuestion(1, "Can I stay on this treatment during pregnancy?"),
                DoctorQuestion(2, "Blood test results", done = true),
            ),
            appointments = listOf(
                Appointment(1, AppointmentKind.GASTROENTEROLOGIST, today.plus(9, DateTimeUnit.DAY).atTime(14, 15), place = "Dr Martin"),
                Appointment(2, AppointmentKind.DIETITIAN, today.minus(30, DateTimeUnit.DAY).atTime(10, 0)),
            ),
            labResults = listOf(
                LabResult(1, LabTest.CRP, 18.0, today.minus(40, DateTimeUnit.DAY)),
                LabResult(2, LabTest.CRP, 6.5, today.minus(5, DateTimeUnit.DAY), referenceHigh = 5.0),
                LabResult(3, LabTest.CALPROTECTIN, 250.0, today.minus(12, DateTimeUnit.DAY)),
                LabResult(4, LabTest.CALPROTECTIN, 30.0, today.minus(5, DateTimeUnit.DAY), qualifier = LabQualifier.BELOW),
                LabResult(5, LabTest.HEMOGLOBIN, 11.2, today.minus(40, DateTimeUnit.DAY)),
                LabResult(6, LabTest.HEMOGLOBIN, 12.4, today.minus(5, DateTimeUnit.DAY)),
                LabResult(7, LabTest.FERRITIN, 9.0, today.minus(5, DateTimeUnit.DAY)),
            ),
            doseLogs = emptyList(),
            onSaveMedication = {},
            onDeleteMedication = {},
            onSaveCheckup = {},
            onDeleteCheckup = {},
            weights = listOf(
                Weight(1, today.minus(60, DateTimeUnit.DAY), 68.4),
                Weight(2, today.minus(30, DateTimeUnit.DAY), 66.9),
                Weight(3, today.minus(2, DateTimeUnit.DAY), 67.5),
            ),
            flares = listOf(
                Flare(1, today.minus(90, DateTimeUnit.DAY), today.minus(75, DateTimeUnit.DAY), "Prednisone 40 mg", hospitalized = true),
                Flare(2, today.minus(4, DateTimeUnit.DAY), note = "Fatigue, urgency"),
            ),
            vaccinations = listOf(
                Vaccination(1, VaccineType.INFLUENZA, today.minus(400, DateTimeUnit.DAY), today.minus(30, DateTimeUnit.DAY)),
                Vaccination(2, VaccineType.PNEUMOCOCCAL, today.minus(60, DateTimeUnit.DAY), today.plus(300, DateTimeUnit.DAY)),
            ),
            steroidCourses = listOf(
                SteroidCourse(
                    1, "Prednisone", today.minus(10, DateTimeUnit.DAY),
                    listOf(SteroidStep(40.0, 7), SteroidStep(30.0, 7), SteroidStep(20.0, 7)),
                ),
            ),
        )
    }
}
