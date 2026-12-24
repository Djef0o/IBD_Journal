package fr.ibdjournal.app

import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RepeatUnit
import fr.ibdjournal.app.domain.RefillAlert
import fr.ibdjournal.app.domain.refillAlertAt
import fr.ibdjournal.app.domain.refillAlertGiven
import fr.ibdjournal.app.domain.refillEvent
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

    /** At 08:00 since November 1, every day unless said otherwise. */
    private fun treatment(stock: Int?, every: Int = 1, unit: RepeatUnit = RepeatUnit.DAY) = Medication(
        id = 1,
        name = "Mesalazine",
        schedule = ReminderSchedule(startDate = LocalDate(2026, 11, 1), repeatEvery = every, repeatUnit = unit),
        refillAlert = true,
        stockDoses = stock,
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
    fun aStockEnteredLateAlertsAtTheNextDoseHour() {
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
    fun anAlertStillToComeOrOfAnOlderVersionIsUnderstood() {
        val now = at("2026-11-20T10:00")
        // Written in the calendar for tomorrow: not given yet, it can still move.
        assertFalse(treatment(7).refillAlertGiven(RefillAlert(7, at("2026-11-21T08:00")), now))
        // Versions 1.19 and 1.20 kept no time: the alert had been shown.
        assertTrue(treatment(7).refillAlertGiven(RefillAlert(7, null), now))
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

    /**
     * Lives [days] days from November 1 the way the app does: the alert rings at the dose hour, the
     * dose is confirmed 5 minutes later, a box is bought once none or two are left, and the app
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
            val hour = date.atTime(8, 0)
            if (planned == hour) {
                alerts += medication.stockDoses!!
                if (!inCalendar) last = RefillAlert(medication.stockDoses!!, hour)
                planned = null
            }
            if (medication.schedule.nextOccurrence(date.atTime(7, 59)) == hour) {
                medication = medication.copy(stockDoses = medication.stockDoses!! - 1)
                plan(date.atTime(8, 5))
            }
            if (medication.stockDoses!! <= (if (box > 2) 2 else 0)) {
                medication = medication.copy(stockDoses = medication.stockDoses!! + box)
                plan(date.atTime(18, 0))
            }
            plan(date.atTime(21, 0))
        }
        return alerts
    }
}
