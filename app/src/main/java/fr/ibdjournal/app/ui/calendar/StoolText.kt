package fr.ibdjournal.app.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Stool

/** "Stool · Type 4", or "False urge". */
@Composable
fun stoolTitle(stool: Stool): String =
    if (stool.falseUrge) stringResource(R.string.false_urge) else stringResource(R.string.stool_title, stool.bristolType)

/** What a Bristol type looks like: "Smooth and soft", "Watery"… */
@StringRes
internal fun bristolDescription(type: Int): Int = when (type) {
    0 -> R.string.bristol_desc_0
    1 -> R.string.bristol_desc_1
    2 -> R.string.bristol_desc_2
    3 -> R.string.bristol_desc_3
    4 -> R.string.bristol_desc_4
    5 -> R.string.bristol_desc_5
    6 -> R.string.bristol_desc_6
    else -> R.string.bristol_desc_7
}

/**
 * Most notable sign of a stool (blood, mucus, pain), otherwise the comment.
 * Urgency and night waking are appended as a suffix: they matter just as much for follow-up.
 * Without any of these, what the stool looks like: a liquid stool is never "nothing to report".
 */
@Composable
fun stoolSummary(stool: Stool): String {
    val main = when {
        stool.bloodLevel > 0 -> stringResource(R.string.stool_flag_blood)
        stool.mucusLevel > 0 -> stringResource(R.string.stool_flag_mucus)
        stool.painLevel > 0 -> stringResource(R.string.stool_flag_pain, stool.painLevel)
        stool.comment.isNotBlank() -> stool.comment
        else -> null
    }
    val urgency = if (stool.urgency) stringResource(R.string.stool_urgency) else null
    val nocturnal = if (stool.nocturnal) stringResource(R.string.stool_nocturnal) else null
    val parts = listOfNotNull(main, urgency, nocturnal)
    return if (parts.isEmpty()) stringResource(bristolDescription(stool.bristolType)) else parts.joinToString(" · ")
}
