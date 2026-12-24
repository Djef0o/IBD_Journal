package fr.ibdjournal.app.ui.calendar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.ui.labelRes
import kotlinx.coroutines.delay

private const val NOTICE_MILLIS = 6_000L

/**
 * Message at the bottom of the screen after an entry, a deletion or a closed sheet, with undo or
 * resume. Not a SnackbarHost: a one-tap entry offers two actions, undo and add details.
 */
@Composable
fun DiaryNoticeBar(viewModel: CalendarViewModel) {
    val notice = viewModel.notice.collectAsStateWithLifecycle().value ?: return

    // Stays longer when the accessibility settings ask for more time to act.
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(notice) {
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(
                NOTICE_MILLIS, containsIcons = false, containsText = true, containsControls = true,
            ) ?: NOTICE_MILLIS
        )
        viewModel.dismissNotice(notice)
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Snackbar(
            modifier = Modifier
                .padding(12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            action = {
                Row {
                    NoticeButton(
                        text = stringResource(
                            when (notice) {
                                is DiaryNotice.StoolDraftKept, is DiaryNotice.MealDraftKept -> R.string.draft_resume
                                else -> R.string.undo
                            }
                        ),
                        onClick = { viewModel.onNoticeAction(notice) },
                    )
                    val addDetails: (() -> Unit)? = when (notice) {
                        is DiaryNotice.StoolSaved -> ({ viewModel.editStool(notice.stool) })
                        is DiaryNotice.MealSaved -> ({ viewModel.editMeal(notice.meal) })
                        else -> null
                    }
                    if (addDetails != null) {
                        NoticeButton(text = stringResource(R.string.notice_details), onClick = addDetails)
                    }
                }
            },
        ) {
            Text(noticeText(notice))
        }
    }
}

@Composable
private fun NoticeButton(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionContentColor),
    ) { Text(text) }
}

@Composable
private fun noticeText(notice: DiaryNotice): String = when (notice) {
    is DiaryNotice.StoolSaved ->
        if (notice.stool.falseUrge) stringResource(R.string.notice_false_urge_saved)
        else stringResource(R.string.notice_stool_saved, notice.stool.bristolType)
    is DiaryNotice.StoolDeleted ->
        stringResource(if (notice.stool.falseUrge) R.string.notice_false_urge_deleted else R.string.notice_stool_deleted)
    is DiaryNotice.MealSaved -> stringResource(R.string.notice_meal_saved, stringResource(notice.meal.type.labelRes))
    is DiaryNotice.MealDeleted -> stringResource(R.string.notice_meal_deleted)
    is DiaryNotice.StoolDraftKept, is DiaryNotice.MealDraftKept -> stringResource(R.string.notice_draft_kept)
}

/** Top of a sheet reopened from a draft: says so, and allows starting over. */
@Composable
internal fun DraftRestoredRow(onRestart: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.draft_restored),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRestart) { Text(stringResource(R.string.draft_restart)) }
    }
}
