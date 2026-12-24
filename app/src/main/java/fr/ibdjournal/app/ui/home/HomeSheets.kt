package fr.ibdjournal.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.calendar.bristolDescription
import fr.ibdjournal.app.ui.security.AppModalBottomSheet

/**
 * Quick stool entry: tapping one of the 8 Bristol types or a false urge saves it at once; the
 * notice that follows offers to undo or add details.
 * "More details" opens the full sheet (time, blood, mucus, pain, comment).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickStoolSheet(
    onDismiss: () -> Unit,
    onDetails: () -> Unit,
    onSave: (type: Int, falseUrge: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subtitle = stringResource(R.string.nav_home) + " · " + DateFormats.time(System.currentTimeMillis())

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.quick_stool_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.quick_stool_question),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))

            QuickTypeGrid(onSelect = { onSave(it, false) })

            // False urge: no stool, but a toilet visit to note (flares).
            Spacer(Modifier.height(8.dp))
            QuickFalseUrgeTile(onClick = { onSave(0, true) })

            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onDetails,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.quick_stool_details),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The 8 types, four per row; two when the longest word of a description would be cut. */
@Composable
private fun QuickTypeGrid(onSelect: (Int) -> Unit) {
    val descriptions = (0..7).map { stringResource(bristolDescription(it)) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val longestWord = remember(descriptions, measurer, style, density) {
        val pixels = descriptions.flatMap { it.split(' ') }.maxOf { measurer.measure(it, style).size.width }
        with(density) { pixels.toDp() }
    }
    BoxWithConstraints {
        val tileWidth = (maxWidth - TILE_GAP * 3) / 4
        val columns = if (longestWord + TILE_PADDING * 2 <= tileWidth) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            (0..7).chunked(columns).forEach { types ->
                // Same height for the whole row, whether the descriptions wrap or not.
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
                ) {
                    types.forEach { type ->
                        QuickTypeTile(
                            type = type,
                            description = descriptions[type],
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { onSelect(type) },
                        )
                    }
                }
            }
        }
    }
}

private val TILE_GAP = 8.dp
private val TILE_PADDING = 4.dp

@Composable
private fun QuickFalseUrgeTile(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = stringResource(R.string.false_urge),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        )
    }
}

@Composable
private fun QuickTypeTile(
    type: Int,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = TILE_PADDING, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BristolIcon(type = type, modifier = Modifier.size(32.dp))
            Text(
                text = stringResource(R.string.analysis_type, type),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
