package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.Stool
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus

/**
 * Period analyzed by the Trends screen. [days] null = the whole
 * history, with no comparison period. Labels: platform side.
 */
enum class AnalysisPeriod(val days: Int?) {
    LAST_30(30),
    LAST_90(90),
    ALL(null),
}

/** Bristol 6–7: liquid stools, criterion of clinical scores (Mayo, Harvey-Bradshaw). */
private const val LIQUID_MIN_TYPE = 6

/** "Strong" threshold for the 0–5 pain and fatigue scales. */
private const val STRONG_LEVEL = 3

/**
 * Symptoms counted in affected days rather than as an average: three days of blood out of thirty
 * stay visible, where a per-stool average diluted them down to ~0.
 */
enum class Symptom(val isPresent: (Stool) -> Boolean) {
    BLOOD({ it.bloodLevel > 0 }),
    MUCUS({ it.mucusLevel > 0 }),
    STRONG_PAIN({ it.painLevel >= STRONG_LEVEL }),
    STRONG_FATIGUE({ it.fatigueLevel >= STRONG_LEVEL }),
    URGENCY({ it.urgency }),
    NOCTURNAL({ it.nocturnal }),
    FALSE_URGE({ it.falseUrge }),
}

/** [previousDays] is null without a comparison period or if nothing was logged in it. */
data class SymptomDays(val symptom: Symptom, val days: Int, val previousDays: Int?)

/** Key figures of a period. Averages are null when there is nothing to average. */
data class PeriodFigures(
    /** Real stools: excluding no-stool days (type 0) and false urges. */
    val stools: Int = 0,
    val averageBristol: Double? = null,
    /** Liquid stools per day with a stool entry. */
    val liquidPerDay: Double? = null,
    val meals: Int = 0,
    /** Days with at least one stool entry or meal. */
    val daysTracked: Int = 0,
)

private fun figures(stools: List<Stool>, meals: List<Meal>): PeriodFigures {
    val real = stools.filter { it.isRealStool }
    val stoolDays = stools.mapTo(mutableSetOf()) { it.date }
    return PeriodFigures(
        stools = real.size,
        averageBristol = if (real.isEmpty()) null else real.map { it.bristolType }.average(),
        liquidPerDay = if (stoolDays.isEmpty()) {
            null
        } else {
            stools.count { it.bristolType >= LIQUID_MIN_TYPE }.toDouble() / stoolDays.size
        },
        meals = meals.size,
        daysTracked = meals.mapTo(stoolDays.toMutableSet()) { it.date }.size,
    )
}

data class AnalysisSummary(
    val period: AnalysisPeriod = AnalysisPeriod.LAST_30,
    /** Number of days covered by the period (denominator of the symptom bars). */
    val periodDays: Int = 30,
    /** Stools of the period. */
    val stools: List<Stool> = emptyList(),
    /** Meals of the period. */
    val meals: List<Meal> = emptyList(),
    /** All recorded stools (chart of the report, which can go back further than the period). */
    val stoolHistory: List<Stool> = emptyList(),
    val symptomDays: List<SymptomDays> = emptyList(),
    val figures: PeriodFigures = PeriodFigures(),
    /** Same figures just before; null without a comparison period or if no stool was logged in it. */
    val previousFigures: PeriodFigures? = null,
)

/** First day of [period] ending at [today], or null for "the whole history". */
fun AnalysisPeriod.startFrom(today: LocalDate): LocalDate? =
    days?.let { today.minus(DatePeriod(days = it - 1)) }

/** [meals] must go back to the comparison period for [AnalysisSummary.previousFigures] to count them. */
fun analyze(
    history: List<Stool>,
    meals: List<Meal>,
    today: LocalDate,
    period: AnalysisPeriod,
): AnalysisSummary {
    val start = period.startFrom(today)
        ?: history.minOfOrNull { it.date }?.coerceAtMost(today)
        ?: today
    val periodDays = start.daysUntil(today) + 1
    val current = history.filter { it.date in start..today }
    val currentMeals = meals.filter { it.date in start..today }
    // Comparison period: same length, right before.
    val previousStart = period.days?.let { start.minus(DatePeriod(days = it)) } ?: start
    val previous = history.filter { it.date >= previousStart && it.date < start }

    fun daysWith(stools: List<Stool>, symptom: Symptom) =
        stools.filter(symptom.isPresent).map { it.date }.distinct().size

    return AnalysisSummary(
        period = period,
        periodDays = periodDays,
        stools = current,
        meals = currentMeals,
        stoolHistory = history,
        symptomDays = Symptom.entries.map { symptom ->
            SymptomDays(
                symptom = symptom,
                days = daysWith(current, symptom),
                previousDays = if (previous.isEmpty()) null else daysWith(previous, symptom),
            )
        },
        figures = figures(current, currentMeals),
        previousFigures = if (previous.isEmpty()) {
            null
        } else {
            figures(previous, meals.filter { it.date >= previousStart && it.date < start })
        },
    )
}
