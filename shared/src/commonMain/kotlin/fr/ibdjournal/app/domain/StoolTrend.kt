package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Stool
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Beyond this many days, one bar per day no longer shows the whole period at a glance. */
private const val MAX_DAILY = 31

/** Half a year of weeks; beyond, the bars become too narrow to tap. */
private const val MAX_WEEKLY = 26 * 7

/** What one bar of the Trends chart covers. */
enum class TrendStep {
    DAY,

    /** From Monday, like the History calendar. */
    WEEK,
    MONTH;

    internal fun startOf(date: LocalDate): LocalDate = when (this) {
        DAY -> date
        WEEK -> date.minus(date.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
        MONTH -> LocalDate(date.year, date.month, 1)
    }

    internal fun next(start: LocalDate): LocalDate = when (this) {
        DAY -> start.plus(1, DateTimeUnit.DAY)
        WEEK -> start.plus(1, DateTimeUnit.WEEK)
        MONTH -> start.plus(1, DateTimeUnit.MONTH)
    }
}

fun trendStep(periodDays: Int): TrendStep = when {
    periodDays <= MAX_DAILY -> TrendStep.DAY
    periodDays <= MAX_WEEKLY -> TrendStep.WEEK
    else -> TrendStep.MONTH
}

/**
 * Stools of a whole week or month, [first] to [last]. Counted per day with a stool entry: a week
 * half filled in must not look like a better one.
 */
class StoolSpan(val first: LocalDate, val last: LocalDate, stools: List<Stool>) {
    private val real = stools.filter { it.isRealStool }

    /** Real stools: excluding no-stool days (type 0) and false urges. */
    val count: Int = real.size

    /** Days with at least one stool entry, "no stool" included. */
    val loggedDays: Int = stools.distinctBy { it.date }.size
    val bloodDays: Int = stools.filter { it.bloodLevel > 0 }.distinctBy { it.date }.size
    val averageBristol: Double? = if (real.isEmpty()) null else real.map { it.bristolType }.average()

    /** Stools per logged day; null when nothing was logged. */
    val perDay: Double? = if (loggedDays == 0) null else count.toDouble() / loggedDays

    /** Part of [perDay] with a Bristol type in [types]. */
    fun perDay(types: IntRange): Double =
        if (loggedDays == 0) 0.0 else real.count { it.bristolType in types }.toDouble() / loggedDays
}

/** The weeks or months that [from]..[to] touches, whole and in order, empty ones included. */
fun stoolSpans(history: List<Stool>, step: TrendStep, from: LocalDate, to: LocalDate): List<StoolSpan> {
    val byStart = history.filter { it.date <= to }.groupBy { step.startOf(it.date) }
    return generateSequence(step.startOf(from)) { step.next(it) }
        .takeWhile { it <= to }
        .map { StoolSpan(it, step.next(it).minus(1, DateTimeUnit.DAY), byStart[it].orEmpty()) }
        .toList()
}

/** Part of [first]..[last] spent in this flare, as fractions of its length; null when apart. */
fun Flare.shareOf(first: LocalDate, last: LocalDate, today: LocalDate): ClosedFloatingPointRange<Float>? {
    val from = maxOf(start, first)
    val to = minOf(end ?: today, last)
    if (from > to) return null
    val days = first.daysUntil(last) + 1f
    return first.daysUntil(from) / days..(first.daysUntil(to) + 1) / days
}
