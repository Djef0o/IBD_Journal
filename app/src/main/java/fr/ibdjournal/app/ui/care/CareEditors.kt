package fr.ibdjournal.app.ui.care

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.Vaccination
import fr.ibdjournal.app.data.model.Weight
import fr.ibdjournal.app.domain.now

/** Item opened from the Care tab or from its own page; a null item is a new one. */
internal sealed interface CareEdit {
    data class Treatment(val item: Medication?) : CareEdit
    data class Test(val item: Checkup?) : CareEdit
    data class Examination(val item: Exam?) : CareEdit
    data class Visit(val item: Appointment?) : CareEdit
    data class Vaccine(val item: Vaccination?) : CareEdit
    data class WeighIn(val item: Weight?) : CareEdit
}

/** Editor sheet of [edit], if any. Saving an item with a reminder asks for the notification permission. */
@Composable
internal fun CareEditorSheet(edit: CareEdit?, onClose: () -> Unit, viewModel: CareViewModel) {
    val permission = rememberNotificationPermission()
    val askIf = { notifies: Boolean -> if (notifies && permission.missing) permission.request() }
    when (edit) {
        null -> Unit
        is CareEdit.Treatment -> {
            val refillAlerts = viewModel.refillAlerts.collectAsStateWithLifecycle().value
            MedicationEditorSheet(
                initial = edit.item,
                onDismiss = onClose,
                onSave = { viewModel.saveMedication(it); askIf(it.schedule.enabled || it.refillAlert) },
                onDelete = viewModel::deleteMedication,
                lastRefillAlert = edit.item?.let { refillAlerts?.get(it.id) },
            )
        }
        is CareEdit.Test -> CheckupEditorSheet(
            initial = edit.item,
            onDismiss = onClose,
            onSave = { viewModel.saveCheckup(it); askIf(it.schedule.enabled) },
            onDelete = viewModel::deleteCheckup,
        )
        is CareEdit.Examination -> ExamEditorSheet(
            initial = edit.item,
            onDismiss = onClose,
            onSave = { viewModel.saveExam(it); askIf(it.remindersEnabled) },
            onDelete = viewModel::deleteExam,
        )
        is CareEdit.Visit -> AppointmentEditorSheet(
            initial = edit.item,
            onDismiss = onClose,
            onSave = { viewModel.saveAppointment(it); askIf(it.remindersEnabled && it.at >= now()) },
            onDelete = viewModel::deleteAppointment,
        )
        is CareEdit.Vaccine -> VaccinationEditorSheet(
            initial = edit.item,
            onDismiss = onClose,
            onSave = { viewModel.saveVaccination(it); askIf(it.reminderEnabled) },
            onDelete = viewModel::deleteVaccination,
        )
        is CareEdit.WeighIn -> WeightEditorSheet(
            initial = edit.item,
            weights = viewModel.weights.collectAsStateWithLifecycle().value.orEmpty(),
            onDismiss = onClose,
            onSave = viewModel::saveWeight,
            onDelete = viewModel::deleteWeight,
        )
    }
}

/** Notification permission, which only exists from Android 13. */
internal class NotificationPermission(val missing: Boolean, val request: () -> Unit)

@Composable
internal fun rememberNotificationPermission(): NotificationPermission {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasNotificationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    return NotificationPermission(missing = !granted) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
