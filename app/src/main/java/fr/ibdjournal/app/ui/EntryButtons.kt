package fr.ibdjournal.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R

private val GAP = 12.dp
private val PADDING = 14.dp
private val ICON = 22.dp
private val ICON_GAP = 8.dp

/** "+ Meal" and "+ Stool" side by side; the "+" goes above the title when it would cut a word beside it. */
@Composable
internal fun EntryButtons(onAddMeal: () -> Unit, onAddStool: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val meal = stringResource(R.string.home_action_meal)
    val stool = stringResource(R.string.home_action_stool)
    val titleWidth = longestWordWidth(
        listOf(meal, stool),
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
    )
    BoxWithConstraints {
        val iconBeside = titleWidth <= (maxWidth - GAP) / 2 - PADDING * 2 - ICON - ICON_GAP
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            EntryButton(meal, iconBeside, colors.tertiaryContainer, colors.onTertiaryContainer, onAddMeal, Modifier.weight(1f))
            EntryButton(stool, iconBeside, colors.primaryContainer, colors.onPrimaryContainer, onAddStool, Modifier.weight(1f))
        }
    }
}

@Composable
private fun EntryButton(
    title: String,
    iconBeside: Boolean,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label: @Composable () -> Unit = {
        Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.add), modifier = Modifier.size(ICON))
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = container,
        contentColor = content,
    ) {
        if (iconBeside) {
            Row(
                modifier = Modifier.padding(horizontal = PADDING, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(ICON_GAP, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) { label() }
        } else {
            Column(
                modifier = Modifier.padding(PADDING),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { label() }
        }
    }
}
