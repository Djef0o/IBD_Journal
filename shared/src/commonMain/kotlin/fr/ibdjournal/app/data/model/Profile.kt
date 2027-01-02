package fr.ibdjournal.app.data.model

import fr.ibdjournal.app.domain.occurrenceIndex
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.until
import kotlinx.serialization.Serializable

/**
 * User identity (Settings → Profile). [sex]: identity mention on the PDF report;
 * null = not provided. The app draws no interpretation from it.
 */
@Serializable
data class Profile(
    val firstName: String = "",
    val lastName: String = "",
    val birthDate: LocalDate? = null,
    val sex: Sex? = null,
    val diagnosis: Diagnosis? = null,
)

@Serializable
enum class Sex { FEMALE, MALE }

@Serializable
enum class RepeatUnit { ONCE, DAY, WEEK, MONTH }

/**
 * Reminder scheduling: first occurrence on [startDate] at [hour]:[minute], then
 * every [repeatEvery] units of [repeatUnit] ([RepeatUnit.ONCE]: only once).
 * [enabled] only controls the notification; the date stays useful without a reminder.
 */
@Serializable
data class ReminderSchedule(
    val enabled: Boolean = true,
    val startDate: LocalDate,
    val hour: Int = 8,
    val minute: Int = 0,
    val repeatEvery: Int = 1,
    val repeatUnit: RepeatUnit = RepeatUnit.DAY,
) {
    /**
     * First occurrence strictly after [after], or null if the series is over.
     * Months are counted from [startDate] (not from occurrence to occurrence): a reminder
     * on the 31st falls on April 30 then returns to May 31, without drifting.
     * [skipping]: number of occurrences to pass over first.
     */
    fun nextOccurrence(after: LocalDateTime, skipping: Int = 0): LocalDateTime? {
        val first = startDate.atTime(hour, minute)
        val unit: DateTimeUnit.DateBased = when (repeatUnit) {
            RepeatUnit.ONCE -> return first.takeIf { it > after && skipping == 0 }
            RepeatUnit.DAY -> DateTimeUnit.DAY
            RepeatUnit.WEEK -> DateTimeUnit.WEEK
            RepeatUnit.MONTH -> DateTimeUnit.MONTH
        }
        val step = repeatEvery.coerceAtLeast(1).toLong()
        fun occurrence(index: Long) = startDate.plus(index * step, unit).atTime(hour, minute)
        // Starting point just before `after`, then advance by one step at most twice.
        var index = if (first > after) 0L else startDate.until(after.date, unit) / step
        while (occurrence(index) <= after) index++
        return occurrence(index + skipping)
    }
}

/** Lead time of the "remember to reorder" alert, in days, unless the user chooses otherwise. */
const val DEFAULT_REFILL_LEAD_DAYS = 7

/** Hour of that alert unless the user chooses otherwise: pharmacies are open, unlike at many dose hours. */
const val DEFAULT_REFILL_HOUR = 10

private const val DAYS_PER_WEEK = 7

/** Intakes left at which the low-stock notification fires, unless the user chooses otherwise. */
const val DEFAULT_LOW_STOCK_DOSES = 7

/** Reference of the reorder alert, derived from the dose frequency. */
enum class RefillBasis {
    /** Doses more than a week apart (injections…): before the first dose of each box. */
    BEFORE_DOSE,

    /** Frequent doses (daily…): before the entered stock end date. */
    STOCK_END,
}

/**
 * Tracked treatment, from the standard list or freely entered. [refillAlert] enables
 * the reorder alert, [refillLeadDays] days ahead at [refillHour]:[refillMinute]; [stockEndDate] is only used in [RefillBasis.STOCK_END] mode. [stockDoses]:
 * intakes left, counted down as doses are confirmed taken (null: not counted); the low-stock
 * notification fires when it reaches [lowStockDoses]. [newBoxDate]: day of a dose that starts a box
 * of [dosesPerBox]; when null or no longer a dose day, the first dose does.
 */
@Serializable
data class Medication(
    val id: Long = 0,
    val name: String,
    val dosage: String = "",
    val schedule: ReminderSchedule,
    val refillAlert: Boolean = false,
    val stockDoses: Int? = null,
    val lowStockDoses: Int = DEFAULT_LOW_STOCK_DOSES,
    val stockEndDate: LocalDate? = null,
    val dosesPerBox: Int = 1,
    val newBoxDate: LocalDate? = null,
    val refillLeadDays: Int = DEFAULT_REFILL_LEAD_DAYS,
    val refillHour: Int = DEFAULT_REFILL_HOUR,
    val refillMinute: Int = 0,
) {
    /** Intakes a week or more apart: [DEFAULT_LOW_STOCK_DOSES], a week of daily ones, would last for months. */
    val hasSpacedDoses: Boolean get() = daysPerDose?.let { it >= DAYS_PER_WEEK } == true

    /**
     * True when the counted stock has reached [lowStockDoses] or less; false when not counted. For
     * spaced-out intakes left at the default: on the last one, unless the reorder alert covers it.
     */
    val isLowStock: Boolean
        get() {
            val left = stockDoses ?: return false
            return when {
                !hasSpacedDoses || lowStockDoses != DEFAULT_LOW_STOCK_DOSES -> left <= lowStockDoses
                refillAlert -> false
                else -> left <= 1
            }
        }

    /** Days between two intakes, from the posology; null for a one-off treatment. */
    val daysPerDose: Int?
        get() = when (schedule.repeatUnit) {
            RepeatUnit.ONCE -> null
            RepeatUnit.DAY -> schedule.repeatEvery
            RepeatUnit.WEEK -> schedule.repeatEvery * DAYS_PER_WEEK
            RepeatUnit.MONTH -> schedule.repeatEvery * 28
        }

    /** True when the end of the stock can be worked out: intakes left are counted, and they recur. */
    val hasCountedStock: Boolean get() = stockDoses != null && schedule.repeatUnit != RepeatUnit.ONCE

    /** First intake after [from] that the counted stock does not cover; null when not counted. */
    fun stockOutAt(from: LocalDateTime): LocalDateTime? =
        stockDoses?.takeIf { hasCountedStock }?.let { schedule.nextOccurrence(from, skipping = it) }

    /** First intake after [after] that starts a new box; null if the series is over. */
    fun nextBoxDose(after: LocalDateTime): LocalDateTime? {
        val perBox = dosesPerBox.coerceAtLeast(1)
        val start = newBoxDate?.let(schedule::occurrenceIndex) ?: 0
        return (0 until perBox).firstNotNullOfOrNull { skipping ->
            schedule.nextOccurrence(after, skipping)?.takeIf { dose ->
                schedule.occurrenceIndex(dose.date)?.let { (it - start) % perBox == 0 } == true
            }
        }
    }

    /** Before a dose when intakes are more than a week apart, else on the stock end. */
    val refillBasis: RefillBasis
        get() = daysPerDose
            ?.let { if (it > DAYS_PER_WEEK) RefillBasis.BEFORE_DOSE else RefillBasis.STOCK_END }
            ?: RefillBasis.BEFORE_DOSE

    /**
     * Next reorder alert strictly after [after], at [refillHour]:[refillMinute], or null.
     * Counted stock wins: the alert lands [refillLeadDays] days before the first intake it does
     * not cover. Without a counted stock: before a dose that starts a box, or before the entered
     * stock end date.
     */
    fun nextRefillAlert(after: LocalDateTime): LocalDateTime? {
        if (!refillAlert) return null
        val lead = DatePeriod(days = refillLeadDays)
        val needed = stockOutAt(after)?.date
            ?: when (refillBasis) {
                // As if the doses were at the alert time: the first one whose alert is still to come.
                RefillBasis.BEFORE_DOSE -> copy(schedule = schedule.copy(hour = refillHour, minute = refillMinute))
                    .nextBoxDose(after.date.plus(lead).atTime(after.time))?.date
                RefillBasis.STOCK_END -> stockEndDate
            }
        return needed?.minus(lead)?.atTime(refillHour, refillMinute)?.takeIf { it > after }
    }
}

@Serializable
enum class CheckupType { BLOOD_TEST, STOOL_TEST }

/** Scheduled medical checkup: blood test or stool test (calprotectin…). */
@Serializable
data class Checkup(
    val id: Long = 0,
    val type: CheckupType,
    val note: String = "",
    val schedule: ReminderSchedule,
)
