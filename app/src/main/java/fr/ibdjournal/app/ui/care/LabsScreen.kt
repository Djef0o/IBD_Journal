package fr.ibdjournal.app.ui.care

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.LabTest
import fr.ibdjournal.app.labimport.LabReportReader
import fr.ibdjournal.app.ui.SCREEN_MARGIN
import fr.ibdjournal.app.ui.ScreenHeader

/**
 * Care sub-screen: all lab results (by test or by panel), manual entry
 * and report import.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsScreen(onBack: () -> Unit, viewModel: CareViewModel = hiltViewModel()) {
    val labResults = viewModel.labResults.collectAsStateWithLifecycle().value
    if (labResults == null) {
        ScreenHeader(title = stringResource(R.string.lab_results_title), onBack = onBack)
        return
    }
    val labImport by viewModel.labImport.collectAsStateWithLifecycle()
    var editLab by remember { mutableStateOf<LabEditing?>(null) }
    var labDetail by remember { mutableStateOf<LabTest?>(null) }
    val labHistories = remember(labResults) { labHistories(labResults) }
    val reportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
        viewModel::importLabReports,
    )

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.lab_results_title), onBack = onBack) {
            IconButton(onClick = { editLab = newLabEditing(labHistories) }) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.lab_result_add),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = SCREEN_MARGIN, end = SCREEN_MARGIN, bottom = 28.dp),
        ) {
            if (labHistories.isEmpty()) {
                Text(
                    text = stringResource(R.string.lab_results_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            } else {
                LabResultsViews(
                    histories = labHistories,
                    onOpenTest = { labDetail = it },
                    onEditResult = { editLab = LabEditing(it, it.test) },
                )
            }
            // Reading PDF reports, on the device, then review.
            OutlinedButton(
                onClick = { reportPicker.launch(arrayOf(LabReportReader.PDF_MIME)) },
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.lab_import_reports_button))
            }
        }
    }

    LabSheets(
        results = labResults,
        histories = labHistories,
        detail = labDetail,
        onDetail = { labDetail = it },
        editing = editLab,
        onEditing = { editLab = it },
        onSave = viewModel::saveLabResult,
        onDelete = viewModel::deleteLabResult,
    )
    when (val state = labImport) {
        LabImportState.Idle -> Unit
        is LabImportState.Reading -> LabImportProgressDialog(done = state.done, total = state.total)
        is LabImportState.Review -> LabImportReviewSheet(
            documents = state.documents,
            existing = labResults,
            onDismiss = viewModel::closeLabImport,
            onSave = viewModel::saveImportedResults,
        )
    }
}
