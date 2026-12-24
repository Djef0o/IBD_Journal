package fr.ibdjournal.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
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

/** Bordered surface card shared by the home and history screens. */
@Composable
internal fun BorderedCard(shape: Dp = 22.dp, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(shape),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(padding), content = content)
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
