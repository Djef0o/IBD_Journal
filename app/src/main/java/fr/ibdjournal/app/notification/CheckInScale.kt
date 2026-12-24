package fr.ibdjournal.app.notification

import androidx.annotation.StringRes
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.DailyCheckIn

/**
 * 0 to 5 scales of the evening notification, in display order: section views,
 * reading and writing the answer in [DailyCheckIn].
 */
enum class CheckInScale(
    val headerId: Int,
    val titleId: Int,
    /** Hint beside the question, and the one below it for large fonts (expanded view only). */
    val hintId: Int,
    val hintBelowId: Int,
    val rowId: Int,
    val itemIds: IntArray,
    @StringRes val question: Int,
    /** Title of the collapsed view, where the question does not fit. */
    @StringRes val shortTitle: Int,
    @StringRes val hint: Int,
    @StringRes val recordedFormat: Int,
) {
    PAIN(
        R.id.pain_header,
        R.id.pain_title,
        R.id.pain_hint,
        R.id.pain_hint_below,
        R.id.row_pain,
        intArrayOf(R.id.pain_0, R.id.pain_1, R.id.pain_2, R.id.pain_3, R.id.pain_4, R.id.pain_5),
        R.string.checkin_pain_question,
        R.string.pain,
        R.string.level_hint_pain,
        R.string.pain_recorded_format,
    ),
    FATIGUE(
        R.id.fatigue_header,
        R.id.fatigue_title,
        R.id.fatigue_hint,
        R.id.fatigue_hint_below,
        R.id.row_fatigue,
        intArrayOf(R.id.fatigue_0, R.id.fatigue_1, R.id.fatigue_2, R.id.fatigue_3, R.id.fatigue_4, R.id.fatigue_5),
        R.string.checkin_fatigue_question,
        R.string.fatigue,
        R.string.level_hint_fatigue,
        R.string.fatigue_recorded_format,
    );

    fun answer(checkIn: DailyCheckIn): Int? = when (this) {
        PAIN -> checkIn.painLevel
        FATIGUE -> checkIn.fatigueLevel
    }

    fun answered(checkIn: DailyCheckIn, level: Int): DailyCheckIn = when (this) {
        PAIN -> checkIn.copy(painLevel = level)
        FATIGUE -> checkIn.copy(fatigueLevel = level)
    }
}
