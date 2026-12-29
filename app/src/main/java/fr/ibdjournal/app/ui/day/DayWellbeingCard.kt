package fr.ibdjournal.app.ui.day

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.WELLBEING_MAX
import fr.ibdjournal.app.data.model.WELLBEING_MIN
import fr.ibdjournal.app.data.model.WellbeingDay
import fr.ibdjournal.app.ui.SoftCard
import fr.ibdjournal.app.ui.inset
import fr.ibdjournal.app.ui.rememberSaveFeedback
import kotlinx.datetime.LocalDate

/**
 * Sleep, stress and mood of [date], one tap each on 1 to 5 scales (tap the chosen value again to
 * clear it), and the menstrual period when the profile allows it. Saved as soon as it changes.
 */
@Composable
fun DayWellbeingCard(date: LocalDate, viewModel: WellbeingViewModel = hiltViewModel()) {
    val flow = remember(date, viewModel) { viewModel.on(date) }
    val day by flow.collectAsStateWithLifecycle(initialValue = WellbeingDay(date))
    val periodAvailable by viewModel.periodAvailable.collectAsStateWithLifecycle()

    SoftCard(padding = 16.dp) {
        Text(
            text = stringResource(R.string.wellbeing_card_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.wellbeing_card_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ScaleRow(R.string.wellbeing_sleep, R.string.wellbeing_sleep_scale, day.sleep) { value ->
            viewModel.update(date) { it.copy(sleep = value) }
        }
        ScaleRow(R.string.wellbeing_stress, R.string.wellbeing_stress_scale, day.stress) { value ->
            viewModel.update(date) { it.copy(stress = value) }
        }
        ScaleRow(R.string.wellbeing_mood, R.string.wellbeing_mood_scale, day.mood) { value ->
            viewModel.update(date) { it.copy(mood = value) }
        }
        if (periodAvailable || day.period) {
            val period = !day.period
            FilterChip(
                selected = day.period,
                onClick = { viewModel.update(date) { it.copy(period = period) } },
                label = { Text(stringResource(R.string.wellbeing_period)) },
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** One 1 to 5 scale: label and what the ends mean, then the five values across the card. */
@Composable
private fun ScaleRow(labelRes: Int, scaleRes: Int, value: Int?, onChange: (Int?) -> Unit) {
    val label = stringResource(labelRes)
    val saveFeedback = rememberSaveFeedback()
    Spacer(Modifier.height(12.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 8.dp))
        Text(
            text = stringResource(scaleRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Row(
        modifier = Modifier.padding(top = 6.dp).fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (level in WELLBEING_MIN..WELLBEING_MAX) {
            val selected = value == level
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.inset
                    )
                    .selectable(selected = selected, role = Role.RadioButton) {
                        if (!selected) saveFeedback()
                        onChange(if (selected) null else level)
                    }
                    .semantics { contentDescription = "$label $level" },
            ) {
                Text(
                    text = level.toString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
