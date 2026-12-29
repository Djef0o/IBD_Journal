package fr.ibdjournal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Diagnosis
import fr.ibdjournal.app.data.model.Sex
import fr.ibdjournal.app.ui.care.FieldRow
import fr.ibdjournal.app.ui.emergency.DiagnosisSelector
import fr.ibdjournal.app.ui.settings.SexSelector
import kotlinx.datetime.LocalDate

/** Side margin of the screens' content. */
internal val SCREEN_MARGIN = 20.dp

/**
 * Title of a screen, the same everywhere: optional small line above, back button on the
 * sub-screens, [actions] on the right.
 */
@Composable
internal fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    overline: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (onBack == null) SCREEN_MARGIN else 4.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            if (overline != null) {
                Text(
                    text = overline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
        }
        actions()
    }
}

/** Heading of a group of cards or rows, with an optional "+" ([addLabel] read by screen readers). */
@Composable
internal fun SectionHeading(title: String, addLabel: String? = null, onAdd: () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (addLabel != null) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = addLabel, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** A heading and its rows in one card; [emptyText] replaces the card when there is nothing to list. */
@Composable
internal fun Section(
    title: String,
    modifier: Modifier = Modifier,
    addLabel: String? = null,
    onAdd: () -> Unit = {},
    emptyText: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        SectionHeading(title, addLabel, onAdd)
        SectionCard(emptyText, content)
    }
}

/** Rows in one card; [emptyText] replaces the card when there is nothing to list. */
@Composable
internal fun SectionCard(emptyText: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (emptyText != null) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    } else {
        SoftCard(padding = 0.dp, content = content)
    }
}

/** Thin line between two rows of a card. */
@Composable
internal fun RowDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Rows of a card separated by a [RowDivider]. */
@Composable
internal fun <T> DividedRows(items: List<T>, row: @Composable (T) -> Unit) {
    items.forEachIndexed { index, item ->
        if (index > 0) RowDivider()
        row(item)
    }
}

/** Icon of a row on a tinted square. */
@Composable
internal fun IconTile(icon: ImageVector, color: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier = Modifier.size(40.dp).background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
    }
}

/** Fill of the cards, without a border. */
internal val ColorScheme.card: Color get() = surfaceVariant.copy(alpha = 0.4f)

/** Fill of what has to stand out on a card: empty part of a bar, box to tap. */
internal val ColorScheme.inset: Color get() = outlineVariant.copy(alpha = 0.38f)

/** Card shared by all the screens. */
@Composable
internal fun SoftCard(shape: Dp = 22.dp, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(shape),
        color = MaterialTheme.colorScheme.card,
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** Main figure of a screen: [value] in large, what it counts beside it, then a line of [details]. */
@Composable
internal fun BigFigure(
    value: String,
    label: String,
    details: String?,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    detailsColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = value, style = style, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (details != null) {
                Text(text = details, style = MaterialTheme.typography.bodyMedium, color = detailsColor)
            }
        }
    }
}

/** Uppercase muted heading of a card. */
@Composable
internal fun CardTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Icon, title and text of a full-screen step; [centered] on the security screens. */
@Composable
internal fun IconHeader(
    icon: ImageVector,
    title: String,
    text: String,
    centered: Boolean = false,
    showIcon: Boolean = true,
) {
    if (showIcon) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
    }
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = align)
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align)
}

/** First name, last name, birth date, sex and diagnosis: onboarding and profile dialog. */
@Composable
internal fun ProfileFields(
    firstName: String,
    lastName: String,
    birthDate: LocalDate?,
    notSetText: String,
    onFirstName: (String) -> Unit,
    onLastName: (String) -> Unit,
    onPickDate: () -> Unit,
    sex: Sex?,
    onSex: (Sex) -> Unit,
    diagnosis: Diagnosis?,
    onDiagnosis: (Diagnosis) -> Unit,
) {
    OutlinedTextField(
        value = firstName,
        onValueChange = onFirstName,
        label = { Text(stringResource(R.string.profile_first_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = lastName,
        onValueChange = onLastName,
        label = { Text(stringResource(R.string.profile_last_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )
    FieldRow(
        label = stringResource(R.string.profile_birth_date),
        value = birthDate?.let(DateFormats::dayMonthYear) ?: notSetText,
    ) {
        TextButton(onClick = onPickDate) { Text(stringResource(R.string.modify)) }
    }
    SexSelector(sex = sex, onChange = onSex)
    DiagnosisSelector(diagnosis = diagnosis, onChange = onDiagnosis)
}
