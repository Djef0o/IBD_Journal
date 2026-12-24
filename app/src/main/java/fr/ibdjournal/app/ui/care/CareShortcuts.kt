package fr.ibdjournal.app.ui.care

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.Weight
import fr.ibdjournal.app.domain.status
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.longestWordWidth

private val CARD_GAP = 12.dp
private val CARD_PADDING = 16.dp
private val ADD_BUTTON_WIDTH = 48.dp

/**
 * Weight and lab results at the top of the Care tab: a tap on a card shows the values, its
 * "+" adds one. [weights] chronological.
 */
@Composable
internal fun CareShortcuts(
    weights: List<Weight>,
    labResults: List<LabResult>,
    onOpenWeight: () -> Unit,
    onAddWeight: () -> Unit,
    onOpenLabs: () -> Unit,
    onAddLabResult: () -> Unit,
) {
    val weightTitle = stringResource(R.string.weight_title)
    val labsTitle = stringResource(R.string.care_shortcut_labs)
    val longestTitle = longestWordWidth(listOf(weightTitle, labsTitle), MaterialTheme.typography.labelLarge)

    val weight: @Composable (Modifier) -> Unit = { modifier ->
        val latest = weights.lastOrNull()
        ShortcutCard(
            title = weightTitle,
            value = latest?.display() ?: "—",
            detail = latest?.let { DateFormats.dayMonthYear(it.date) } ?: stringResource(R.string.weight_add),
            addLabel = stringResource(R.string.weight_add),
            onOpen = onOpenWeight,
            onAdd = onAddWeight,
            modifier = modifier,
        )
    }
    val labs: @Composable (Modifier) -> Unit = { modifier ->
        val latest = remember(labResults) { labResults.maxOfOrNull { it.date } }
        val histories = remember(labResults) { labHistories(labResults) }
        val outside = histories.values.count { it.first().status() != null }
        ShortcutCard(
            title = labsTitle,
            value = latest?.let { DateFormats.dayMonthYear(it) } ?: "—",
            detail = when {
                latest == null -> stringResource(R.string.lab_result_add)
                outside > 0 -> pluralStringResource(R.plurals.lab_summary_outside, outside, outside)
                else -> pluralStringResource(R.plurals.lab_summary_tests, histories.size, histories.size)
            },
            detailColor = if (outside > 0) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            addLabel = stringResource(R.string.lab_result_add),
            onOpen = onOpenLabs,
            onAdd = onAddLabResult,
            modifier = modifier,
        )
    }

    BoxWithConstraints {
        val titleWidth = (maxWidth - CARD_GAP) / 2 - CARD_PADDING - ADD_BUTTON_WIDTH
        if (longestTitle <= titleWidth) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(CARD_GAP),
            ) {
                weight(Modifier.weight(1f).fillMaxHeight())
                labs(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                weight(Modifier.fillMaxWidth())
                labs(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ShortcutCard(
    title: String,
    value: String,
    detail: String,
    addLabel: String,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    detailColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Card(
        onClick = onOpen,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(start = CARD_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = addLabel, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Column(Modifier.padding(start = CARD_PADDING, end = CARD_PADDING, bottom = CARD_PADDING)) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = detailColor)
        }
    }
}
