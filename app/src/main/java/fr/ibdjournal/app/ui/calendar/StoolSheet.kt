package fr.ibdjournal.app.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.toEpochMillis
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.care.DatePickerDialogFor
import fr.ibdjournal.app.ui.care.TimePickerDialogFor
import fr.ibdjournal.app.ui.security.AppModalBottomSheet
import fr.ibdjournal.app.ui.theme.IBDJournalTheme
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

private val BloodColor = Color(0xFFE05B5B)
private val MucusColor = Color(0xFFE0A83C)
private val PainColor = Color(0xFFA78BFA)
private val FatigueColor = Color(0xFF6FBF8B)

/**
 * Detailed stool entry sheet: day and time, Bristol, symptoms, comment.
 * Quick entry (2 taps) remains available from the home screen; this sheet
 * is the full mode, reachable via "More details".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoolSheet(
    state: StoolEditorState,
    onFormChanged: (StoolForm) -> Unit,
    onRestart: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: (Stool) -> Unit,
    onSave: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        StoolSheetContent(
            state = state,
            onFormChanged = onFormChanged,
            onRestart = onRestart,
            onDelete = onDelete,
            onSave = onSave,
        )
    }
}

@Composable
fun StoolSheetContent(
    state: StoolEditorState,
    onFormChanged: (StoolForm) -> Unit,
    onRestart: () -> Unit,
    onDelete: (Stool) -> Unit,
    onSave: () -> Unit,
) {
    val editingStool = state.stool
    val form = state.form
    val falseUrge = form.falseUrge

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 10.dp),
        ) {
            if (state.restored) DraftRestoredRow(onRestart = onRestart)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        when {
                            falseUrge && editingStool != null -> R.string.edit_false_urge
                            falseUrge -> R.string.new_false_urge
                            editingStool != null -> R.string.edit_stool
                            else -> R.string.new_stool
                        }
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(13.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    BristolIcon(type = if (falseUrge) 0 else form.bristolType, modifier = Modifier.size(32.dp))
                }
            }
            MomentRow(at = form.at, onChange = { onFormChanged(form.copy(at = it)) })

            // Stool or false urge: a false urge has no Bristol type.
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(false, true).forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = falseUrge == choice,
                        onClick = { onFormChanged(form.copy(falseUrge = choice)) },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) {
                        Text(stringResource(if (choice) R.string.false_urge else R.string.stool_kind_stool))
                    }
                }
            }

            if (falseUrge) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.false_urge_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.stool_type_question),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))

                BristolGrid(
                    selected = form.bristolType,
                    onSelect = { onFormChanged(form.copy(bristolType = it)) },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.analysis_type, form.bristolType) +
                        " · " + stringResource(bristolDescription(form.bristolType)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stool_symptoms),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.level_hint_common),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LevelRow(
                title = stringResource(R.string.blood_presence),
                value = form.bloodLevel,
                accent = BloodColor,
                onChange = { onFormChanged(form.copy(bloodLevel = it)) },
            )
            LevelRow(
                title = stringResource(R.string.mucus_presence),
                value = form.mucusLevel,
                accent = MucusColor,
                onChange = { onFormChanged(form.copy(mucusLevel = it)) },
            )
            LevelRow(
                title = stringResource(R.string.pain),
                value = form.painLevel,
                accent = PainColor,
                onChange = { onFormChanged(form.copy(painLevel = it)) },
            )
            LevelRow(
                title = stringResource(R.string.fatigue),
                value = form.fatigueLevel,
                accent = FatigueColor,
                onChange = { onFormChanged(form.copy(fatigueLevel = it)) },
            )

            // Urgency and night waking: activity markers tracked by the clinical scores.
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = form.urgency,
                    onClick = { onFormChanged(form.copy(urgency = !form.urgency)) },
                    label = { Text(stringResource(R.string.stool_urgency)) },
                    shape = RoundedCornerShape(12.dp),
                )
                FilterChip(
                    selected = form.nocturnal,
                    onClick = { onFormChanged(form.copy(nocturnal = !form.nocturnal)) },
                    label = { Text(stringResource(R.string.stool_nocturnal)) },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = form.comment,
                onValueChange = { onFormChanged(form.copy(comment = it)) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text(
                        text = stringResource(R.string.stool_comment_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                shape = RoundedCornerShape(16.dp),
                minLines = 1,
                maxLines = 3,
            )
        }

        // Fixed footer: always visible, no scrolling.
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.save),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (editingStool != null) {
                    TextButton(
                        onClick = { onDelete(editingStool) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BristolGrid(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (column in 0 until 4) {
                    val type = row * 4 + column
                    val isSelected = selected == type
                    Surface(
                        onClick = { onSelect(type) },
                        modifier = Modifier
                            .weight(1f)
                            .height(72.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BristolIcon(type = type, modifier = Modifier.size(30.dp))
                            Text(
                                text = "$type",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LevelRow(
    title: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (value == 0) {
                    stringResource(R.string.level_none)
                } else {
                    stringResource(R.string.level_out_of_five, value)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (value == 0) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    accent
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (level in 0..5) {
                val isSelected = value == level
                val tint = if (level == 0) MaterialTheme.colorScheme.onSurfaceVariant else accent
                Surface(
                    onClick = { onChange(level) },
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) {
                        if (level == 0) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            accent.copy(alpha = 0.18f)
                        }
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    border = if (isSelected) {
                        BorderStroke(
                            1.dp,
                            if (level == 0) MaterialTheme.colorScheme.outline else accent,
                        )
                    } else {
                        null
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = level.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun bristolDescription(type: Int): Int = when (type) {
    0 -> R.string.bristol_desc_0
    1 -> R.string.bristol_desc_1
    2 -> R.string.bristol_desc_2
    3 -> R.string.bristol_desc_3
    4 -> R.string.bristol_desc_4
    5 -> R.string.bristol_desc_5
    6 -> R.string.bristol_desc_6
    else -> R.string.bristol_desc_7
}

/** Day and time of the stool, each opening its picker. A stool is never in the future. */
@Composable
private fun MomentRow(at: LocalDateTime, onChange: (LocalDateTime) -> Unit) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val edit = stringResource(R.string.edit)

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = { pickDate = true },
            label = { Text(DateFormats.weekdayDayMonth(at.date)) },
            leadingIcon = {
                Icon(Icons.Outlined.CalendarToday, contentDescription = edit, Modifier.size(AssistChipDefaults.IconSize))
            },
        )
        AssistChip(
            onClick = { pickTime = true },
            label = { Text(DateFormats.time(at.toEpochMillis())) },
            leadingIcon = {
                Icon(Icons.Outlined.Schedule, contentDescription = edit, Modifier.size(AssistChipDefaults.IconSize))
            },
        )
    }

    if (pickDate) {
        DatePickerDialogFor(
            initial = at.date,
            maxDate = today(),
            onDismiss = { pickDate = false },
            onPick = { onChange(LocalDateTime(it, at.time).coerceAtMost(now())) },
        )
    }
    if (pickTime) {
        TimePickerDialogFor(
            hour = at.hour,
            minute = at.minute,
            onDismiss = { pickTime = false },
            onPick = { hour, minute ->
                onChange(LocalDateTime(at.date, LocalTime(hour, minute)).coerceAtMost(now()))
            },
        )
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun StoolSheetPreview() {
    IBDJournalTheme(fr.ibdjournal.app.data.Appearance(fr.ibdjournal.app.data.ThemeMode.DARK)) {
        Box(Modifier.height(760.dp)) {
            Surface {
                StoolSheetContent(
                    state = StoolEditorState(stool = null, day = today(), initial = StoolForm.new(today())),
                    onFormChanged = {},
                    onRestart = {},
                    onDelete = {},
                    onSave = {},
                )
            }
        }
    }
}
