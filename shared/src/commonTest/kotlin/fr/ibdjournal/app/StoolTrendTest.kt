package fr.ibdjournal.app

import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.TrendStep
import fr.ibdjournal.app.domain.shareOf
import fr.ibdjournal.app.domain.stoolSpans
import fr.ibdjournal.app.domain.trendStep
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoolTrendTest {
    // Monday
    private val today = LocalDate(2026, 12, 28)

    @Test
    fun barsCoverADayAWeekOrAMonthDependingOnThePeriod() {
        assertEquals(TrendStep.DAY, trendStep(30))
        assertEquals(TrendStep.WEEK, trendStep(90))
        assertEquals(TrendStep.WEEK, trendStep(182))
        assertEquals(TrendStep.MONTH, trendStep(183))
    }

    @Test
    fun weeksRunFromMondayToSundayAndKeepEmptyOnes() {
        val spans = stoolSpans(
            listOf(
                Stool(date = LocalDate(2026, 12, 13), bristolType = 4), // Sunday
                Stool(date = LocalDate(2026, 12, 27), bristolType = 4), // Sunday
                Stool(date = today, bristolType = 4),
                Stool(date = LocalDate(2026, 12, 29), bristolType = 4), // Later than today
            ),
            TrendStep.WEEK,
            from = LocalDate(2026, 12, 10),
            to = today,
        )
        assertEquals(listOf(7, 14, 21, 28), spans.map { it.first.day })
        assertEquals(LocalDate(2027, 1, 3), spans.last().last)
        assertEquals(listOf(1, 0, 1, 1), spans.map { it.count })
        assertNull(spans[1].perDay)
    }

    @Test
    fun monthsFollowTheCalendarAcrossTheYear() {
        val spans = stoolSpans(emptyList(), TrendStep.MONTH, LocalDate(2025, 12, 31), LocalDate(2026, 2, 1))
        assertEquals(listOf(31, 31, 28), spans.map { it.last.day })
        assertEquals(listOf(2025, 2026, 2026), spans.map { it.first.year })
    }

    @Test
    fun averageIgnoresDaysWithoutEntryButCountsDaysWithoutStool() {
        val span = stoolSpans(
            listOf(
                Stool(date = LocalDate(2026, 12, 21), bristolType = 6, bloodLevel = 1),
                Stool(date = LocalDate(2026, 12, 21), bristolType = 4, bloodLevel = 2),
                Stool(date = LocalDate(2026, 12, 22), bristolType = 2),
                Stool(date = LocalDate(2026, 12, 23), bristolType = 0), // No stool that day
                Stool(date = LocalDate(2026, 12, 24), bristolType = 0, falseUrge = true),
            ),
            TrendStep.WEEK,
            from = LocalDate(2026, 12, 21),
            to = LocalDate(2026, 12, 27),
        ).single()
        assertEquals(3, span.count)
        assertEquals(4, span.loggedDays)
        assertEquals(0.75, span.perDay)
        assertEquals(0.25, span.perDay(5..7))
        assertEquals(4.0, span.averageBristol)
        assertEquals(1, span.bloodDays)
    }

    @Test
    fun flareShadesOnlyItsOwnDays() {
        val first = LocalDate(2026, 12, 21)
        val last = LocalDate(2026, 12, 27)
        val flare = Flare(start = LocalDate(2026, 12, 24), end = LocalDate(2026, 12, 25))
        assertEquals(3 / 7f..5 / 7f, flare.shareOf(first, last, today))
        assertEquals(3 / 7f..1f, flare.copy(end = null).shareOf(first, last, today))
        assertNull(flare.shareOf(LocalDate(2026, 12, 28), LocalDate(2027, 1, 3), today))
        // Ongoing: stops today.
        assertEquals(0f..1 / 7f, flare.copy(end = null).shareOf(today, LocalDate(2027, 1, 3), today))
    }
}
