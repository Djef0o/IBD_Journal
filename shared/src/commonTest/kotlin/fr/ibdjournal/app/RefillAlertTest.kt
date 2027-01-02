package fr.ibdjournal.app

import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RepeatUnit
import fr.ibdjournal.app.domain.RefillAlert
import fr.ibdjournal.app.domain.refillAlertAt
import fr.ibdjournal.app.domain.refillAlertGiven
import fr.ibdjournal.app.domain.refillEvent
import fr.ibdjournal.app.domain.stockOutAtAlert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

class RefillAlertTest {

    /** At 08:00 since November 1, every day unless said otherwise; the alert at the dose hour too. */
    private fun treatment(stock: Int?, every: Int = 1, unit: RepeatUnit = RepeatUnit.DAY) = Medication(
        id = 1,
        name = "Mesalazine",
        schedule = ReminderSchedule(startDate = LocalDate(2026, 11, 1), repeatEvery = every, repeatUnit = unit),
        refillAlert = true,
        stockDoses = stock,
        refillHour = 8,
    )

    private fun at(text: String) = LocalDateTime.parse(text)

    @Test
    fun takingTodaysDoseLeavesTheAlertInPlace() {
        // Morning of the 20th, 8 left: the last one is for the 27th, so the alert is on the 21st.
        assertEquals(at("2026-11-21T08:00"), treatment(8).nextRefillAlert(at("2026-11-20T07:00")))
        assertEquals(at("2026-11-21T08:00"), treatment(7).nextRefillAlert(at("2026-11-20T08:05")))
    }

    @Test
    fun spacedDosesDoNotPushTheAlertBackEveryDay() {
        // Every 2 weeks from November 1, one left for the 15th: missing on the 29th.
        val injection = treatment(1, every = 2, unit = RepeatUnit.WEEK)
        assertEquals(at("2026-11-22T08:00"), injection.nextRefillAlert(at("2026-11-02T10:00")))
        assertEquals(at("2026-11-22T08:00"), injection.nextRefillAlert(at("2026-11-14T10:00")))
    }

    @Test
    fun aStockEnteredLateAlertsAtTheNextAlertHour() {
        assertEquals(at("2026-11-21T08:00"), treatment(3).refillAlertAt(null, at("2026-11-20T10:00")))
        assertEquals(at("2026-11-20T08:00"), treatment(3).refillAlertAt(null, at("2026-11-20T06:00")))
        assertNull(treatment(3).copy(refillAlert = false).refillAlertAt(null, at("2026-11-20T10:00")))
    }

    @Test
    fun onlyAStockThatRisesMakesRoomForAnotherAlert() {
        val given = RefillAlert(stock = 4, at = at("2026-11-20T08:00"))
        val now = at("2026-11-23T10:00")
        assertTrue(treatment(4).refillAlertGiven(given, now))
        assertNull(treatment(3).refillAlertAt(given, now))
        assertFalse(treatment(5).refillAlertGiven(given, now))
        assertEquals(at("2026-11-24T08:00"), treatment(5).refillAlertAt(given, now))
    }

    @Test
    fun anAlertStillToComeCanMove() {
        // Written in the calendar for tomorrow: not given yet.
        assertFalse(treatment(7).refillAlertGiven(RefillAlert(7, at("2026-11-21T08:00")), at("2026-11-20T10:00")))
    }

    @Test
    fun theCalendarEventOfACountedStockFollowsTheAlert() {
        assertEquals(at("2026-11-21T08:00"), treatment(3).refillEvent(at("2026-11-21T08:00"))!!.start)
        assertNull(treatment(3).refillEvent(null))
    }

    @Test
    fun eachBoxGetsOneAlertWithSevenDosesLeft() {
        assertEquals(listOf(7, 7, 7), alerts(treatment(30), box = 30, inCalendar = false))
        assertEquals(listOf(7, 7, 7), alerts(treatment(30), box = 30, inCalendar = true))
    }

    @Test
    fun weeklyDosesBoughtOneByOneGetOneAlertEach() {
        val weekly = treatment(1, every = 1, unit = RepeatUnit.WEEK)
        val expected = List(12) { 1 }
        assertEquals(expected, alerts(weekly, box = 1, inCalendar = false, days = 84))
        assertEquals(expected, alerts(weekly, box = 1, inCalendar = true, days = 84))
    }

    @Test
    fun theAlertHourDoesNotChangeTheNumberOfAlerts() {
        for (inCalendar in listOf(false, true)) {
            // At 10:00 the dose of the day is taken, at 06:00 it is not.
            assertEquals(listOf(6, 6, 6), alerts(treatment(30).copy(refillHour = 10), box = 30, inCalendar))
            assertEquals(listOf(7, 7, 7), alerts(treatment(30).copy(refillHour = 6), box = 30, inCalendar))
            val weekly = treatment(1, every = 1, unit = RepeatUnit.WEEK).copy(refillHour = 10)
            assertEquals(List(12) { 0 }, alerts(weekly, box = 1, inCalendar, days = 84))
        }
    }

    @Test
    fun theAlertNamesTheSameMissingDoseWhetherTodaysIsTakenOrNot() {
        // Alert on the 21st at 10:00 for the 28th: 7 left before today's dose, 6 after.
        val alert = at("2026-11-21T10:00")
        assertEquals(at("2026-11-28T08:00"), treatment(7).stockOutAtAlert(alert))
        assertEquals(at("2026-11-28T08:00"), treatment(6).stockOutAtAlert(alert))
        // Entered late: counted from now.
        assertEquals(at("2026-11-24T08:00"), treatment(2).stockOutAtAlert(alert))
        assertNull(treatment(null).stockOutAtAlert(alert))
    }

    @Test
    fun ordersAreRemindedAtTenUnlessChosenOtherwise() {
        // Injection in the evening: the order does not have to wait for it.
        val evening = twoPerBox.copy(schedule = twoPerBox.schedule.copy(hour = 19), refillHour = 10)
        assertEquals(
            listOf(at("2026-12-29T10:00"), at("2027-01-26T10:00")),
            evening.nextAlerts("2026-12-10T10:00", 2),
        )
        // The day of the alert, before and after its time.
        assertEquals(listOf(at("2026-12-29T10:00")), evening.nextAlerts("2026-12-29T09:59", 1))
        assertEquals(listOf(at("2027-01-26T10:00")), evening.nextAlerts("2026-12-29T10:00", 1))
        assertEquals(at("2026-12-01T10:00"), evening.refillEvent()!!.start)
        assertEquals(at("2026-12-01T17:30"), evening.copy(refillHour = 17, refillMinute = 30).refillEvent()!!.start)
        assertEquals(10, Medication(name = "", schedule = evening.schedule).refillHour)
    }

    /** Every 2 weeks from December 8: also on December 22, January 5 and 19, February 2 and 16. */
    private val twoPerBox = Medication(
        id = 1,
        name = "Vedolizumab",
        schedule = ReminderSchedule(startDate = LocalDate(2026, 12, 8), repeatEvery = 2, repeatUnit = RepeatUnit.WEEK),
        refillAlert = true,
        dosesPerBox = 2,
        refillHour = 8,
    )

    private fun Medication.nextAlerts(from: String, count: Int): List<LocalDateTime> =
        generateSequence(nextRefillAlert(at(from)), ::nextRefillAlert).take(count).toList()

    @Test
    fun aBoxOfTwoInjectionsIsOrderedEveryFourWeeks() {
        assertEquals(
            listOf(at("2026-12-29T08:00"), at("2027-01-26T08:00"), at("2027-02-23T08:00")),
            twoPerBox.nextAlerts("2026-12-10T10:00", 3),
        )
        // One dose per box: before each dose, as before.
        assertEquals(
            listOf(at("2026-12-15T08:00"), at("2026-12-29T08:00"), at("2027-01-12T08:00")),
            twoPerBox.copy(dosesPerBox = 1).nextAlerts("2026-12-10T10:00", 3),
        )
    }

    @Test
    fun theDoseThatStartsABoxShiftsTheOrders() {
        val expected = listOf(at("2027-01-12T08:00"), at("2027-02-09T08:00"))
        assertEquals(expected, twoPerBox.copy(newBoxDate = LocalDate(2027, 1, 19)).nextAlerts("2027-01-02T10:00", 2))
        // A box started in the past gives the same rhythm.
        assertEquals(expected, twoPerBox.copy(newBoxDate = LocalDate(2026, 12, 22)).nextAlerts("2027-01-02T10:00", 2))
        // No dose that day any more, after a change of schedule: back to the first dose.
        assertEquals(
            listOf(at("2027-01-26T08:00")),
            twoPerBox.copy(newBoxDate = LocalDate(2027, 1, 20)).nextAlerts("2027-01-02T10:00", 1),
        )
    }

    @Test
    fun boxesOfMonthlyDosesFollowTheEndOfTheMonth() {
        // January 31, February 28, March 31, April 30: the second box starts on April 30.
        val monthly = twoPerBox.copy(
            schedule = ReminderSchedule(startDate = LocalDate(2026, 1, 31), repeatUnit = RepeatUnit.MONTH),
            newBoxDate = LocalDate(2026, 2, 28),
        )
        assertEquals(listOf(at("2026-04-23T08:00")), monthly.nextAlerts("2026-03-01T10:00", 1))
    }

    @Test
    fun theUserChoosesHowManyDaysAheadToOrder() {
        // Boxes started on January 5 and February 2.
        assertEquals(
            listOf(at("2026-12-26T08:00"), at("2027-01-23T08:00")),
            twoPerBox.copy(refillLeadDays = 10).nextAlerts("2026-12-10T10:00", 2),
        )
        // Longer than the time between two doses.
        assertEquals(
            listOf(at("2026-12-16T08:00"), at("2027-01-13T08:00")),
            twoPerBox.copy(refillLeadDays = 20).nextAlerts("2026-12-10T10:00", 2),
        )
        // Counted stock: one left, for December 22, so January 5 is the first one missing.
        assertEquals(
            listOf(at("2027-01-02T08:00")),
            twoPerBox.copy(refillLeadDays = 3, stockDoses = 1).nextAlerts("2026-12-10T10:00", 1),
        )
        // Daily treatment with an entered stock end.
        val daily = treatment(null).copy(stockEndDate = LocalDate(2026, 12, 1), refillLeadDays = 15)
        assertEquals(listOf(at("2026-11-16T08:00")), daily.nextAlerts("2026-11-02T10:00", 1))
        assertEquals(at("2026-11-16T08:00"), daily.refillEvent()!!.start)
        assertEquals(at("2026-11-28T08:00"), twoPerBox.copy(refillLeadDays = 10).refillEvent()!!.start)
    }

    @Test
    fun theDefaultLowStockOfSpacedDosesIsNotSevenInjections() {
        val counted = twoPerBox.copy(stockDoses = 4)
        assertFalse(counted.isLowStock)
        // The reorder alert already covers the last one.
        assertFalse(counted.copy(stockDoses = 1).isLowStock)
        assertFalse(counted.copy(refillAlert = false, stockDoses = 2).isLowStock)
        assertTrue(counted.copy(refillAlert = false, stockDoses = 1).isLowStock)
        // A threshold the user chose still applies, and daily treatments keep the default.
        assertTrue(counted.copy(lowStockDoses = 4).isLowStock)
        assertTrue(treatment(7).isLowStock)
        assertFalse(treatment(8).isLowStock)
    }

    @Test
    fun theCalendarSeriesFollowsTheBoxes() {
        val event = twoPerBox.refillEvent()!!
        assertEquals(at("2026-12-01T08:00"), event.start)
        assertEquals(4, event.repeatEvery)
        assertEquals(RepeatUnit.WEEK, event.repeatUnit)
        assertEquals(at("2027-01-12T08:00"), twoPerBox.copy(newBoxDate = LocalDate(2027, 1, 19)).refillEvent()!!.start)
    }

    /**
     * Lives [days] days from November 1 the way the app does: the alert rings at its hour, the dose
     * is confirmed at 08:05, a box is bought once none or two are left, and the app
     * plans again after each change as well as every evening. Returns the intakes left at each alert.
     */
    private fun alerts(start: Medication, box: Int, inCalendar: Boolean, days: Int = 85): List<Int> {
        var medication = start
        var last: RefillAlert? = null
        var planned: LocalDateTime? = null
        val alerts = mutableListOf<Int>()

        // Same steps as TreatmentReminderScheduler.schedule.
        fun plan(now: LocalDateTime) {
            val left = medication.stockDoses!!
            val given = medication.refillAlertGiven(last, now)
            planned = medication.refillAlertAt(last, now)
            last = when {
                given -> last!!.copy(stock = left)
                inCalendar -> planned?.let { RefillAlert(left, it) }
                else -> null
            }
        }

        plan(start.schedule.startDate.atTime(6, 0))
        for (day in 0 until days) {
            val date = start.schedule.startDate.plus(day, DateTimeUnit.DAY)
            val alertHour = date.atTime(start.refillHour, 0)
            fun ring() {
                if (planned != alertHour) return
                alerts += medication.stockDoses!!
                if (!inCalendar) last = RefillAlert(medication.stockDoses!!, alertHour)
                planned = null
            }
            if (start.refillHour <= 8) ring()
            if (medication.schedule.nextOccurrence(date.atTime(7, 59)) == date.atTime(8, 0)) {
                medication = medication.copy(stockDoses = medication.stockDoses!! - 1)
                plan(date.atTime(8, 5))
            }
            if (start.refillHour > 8) ring()
            if (medication.stockDoses!! <= (if (box > 2) 2 else 0)) {
                medication = medication.copy(stockDoses = medication.stockDoses!! + box)
                plan(date.atTime(18, 0))
            }
            plan(date.atTime(21, 0))
        }
        return alerts
    }
}
