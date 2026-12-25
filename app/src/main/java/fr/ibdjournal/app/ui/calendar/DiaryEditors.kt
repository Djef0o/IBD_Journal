package fr.ibdjournal.app.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.ui.rememberSaveFeedback
import fr.ibdjournal.app.ui.scanner.ScannerScreen

/**
 * Edit sheets (meal, stool) and scanner shared by the home and the day screens.
 * Separate composable: typing in the editor only recomposes this scope,
 * not the screen that hosts it.
 */
@Composable
fun DiaryEditors(viewModel: CalendarViewModel) {
    val mealEditor by viewModel.mealEditor.collectAsStateWithLifecycle()
    val recentMeals by viewModel.recentMeals.collectAsStateWithLifecycle()
    val stoolEditor by viewModel.stoolEditor.collectAsStateWithLifecycle()
    val showScanner by viewModel.showScanner.collectAsStateWithLifecycle()
    val saveFeedback = rememberSaveFeedback()

    mealEditor?.let { editor ->
        MealEditorSheet(
            state = editor,
            recentMeals = recentMeals,
            onRecentMeal = {
                saveFeedback()
                viewModel.saveRecentMeal(it)
            },
            onDismiss = viewModel::closeMealEditor,
            onSave = {
                saveFeedback()
                viewModel.saveMeal()
            },
            onDelete = viewModel::deleteMeal,
            onScan = viewModel::openScanner,
            onDescriptionChanged = viewModel::onEditorDescriptionChanged,
            onPhotoPicked = viewModel::onEditorPhotoPicked,
            onPhotoRemoved = viewModel::onEditorPhotoRemoved,
            onProductChanged = viewModel::onEditorProductChanged,
            onTypeChanged = viewModel::onEditorTypeChanged,
            onRestart = viewModel::restartMeal,
        )
    }

    stoolEditor?.let { editor ->
        StoolSheet(
            state = editor,
            onFormChanged = viewModel::onStoolFormChanged,
            onRestart = viewModel::restartStool,
            onDismiss = viewModel::closeStoolSheet,
            onDelete = viewModel::deleteStool,
            onSave = {
                saveFeedback()
                viewModel.saveStool()
            },
        )
    }

    if (showScanner) {
        ScannerScreen(
            onClose = viewModel::closeScanner,
            onProductScanned = viewModel::onScannedProduct,
        )
    }
}
