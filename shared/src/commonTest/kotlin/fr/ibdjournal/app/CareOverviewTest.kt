package fr.ibdjournal.app

import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.AppointmentKind
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.CheckupType
import fr.ibdjournal.app.data.model.DoseLog
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.ExamType
import fr.ibdjournal.app.data.model.LabResult
import fr.ibdjournal.app.data.model.LabTest
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.Vaccination
import fr.ibdjournal.app.data.model.VaccineType
import fr.ibdjournal.app.domain.ExamStep
import fr.ibdjournal.app.domain.RangePosition
import fr.ibdjournal.app.domain.UpcomingCare
import fr.ibdjournal.app.domain.doseAnswers
import fr.ibdjournal.app.domain.rangePosition
import fr.ibdjournal.app.domain.toEpochMillis
import fr.ibdjournal.app.domain.upcomingCare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

class CareOverviewTest {

    private val now = LocalDateTime.parse("2026-11-20T10:00")
    private fun day(text: String) = LocalDate.parse(text)
    private fun at(text: String) = LocalDateTime.parse(text)

    /** Every day at 08:00 since November 1. */
    private val daily = Medication(id = 1, name = "Mesalazine", schedule = ReminderSchedule(startDate = day("2026-11-01")))

    private fun upcoming(
        medications: List<Medication> = emptyList(),
        checkups: List<Checkup> = emptyList(),
        exams: List<Exam> = emptyList(),
        appointments: List<Appointment> = emptyList(),
        vaccinations: List<Vaccination> = emptyList(),
    ) = upcomingCare(now, medications, emptyMap(), checkups, exams, appointments, vaccinations)

    @Test
    fun nearestFirstWithOneDosePerTreatment() {
        val items = upcoming(
            medications = listOf(daily.copy(refillAlert = true, stockDoses = 20)),
            checkups = listOf(Checkup(1, CheckupType.BLOOD_TEST, "", ReminderSchedule(startDate = day("2026-11-25")))),
            appointments = listOf(
                Appointment(1, AppointmentKind.GASTROENTEROLOGIST, at("2026-11-20T14:00")),
                Appointment(2, AppointmentKind.DIETITIAN, at("2026-11-20T09:00")),
            ),
        )
        assertEquals(
            listOf("2026-11-20T14:00", "2026-11-21T08:00", "2026-11-25T08:00", "2026-12-04T08:00"),
            items.map { it.at.toString() },
        )
        assertEquals(listOf("Visit", "Dose", "Test", "Order"), items.map { it::class.simpleName })
    }

    @Test
    fun aDietStartedThisMorningStaysUntilTomorrow() {
        val exam = Exam(
            id = 1, type = ExamType.COLONOSCOPY, at = at("2026-11-23T09:30"), dietDays = 3,
            prepFirstAt = at("2026-11-22T19:00"),
        )
        val steps = upcoming(exams = listOf(exam)).map { (it as UpcomingCare.ExamStage).step }
        assertEquals(listOf(ExamStep.DIET, ExamStep.PREP_FIRST, ExamStep.EXAM), steps)
    }

    @Test
    fun onlyTheLatestDoseOfAVaccineSaysWhenTheNextIsDue() {
        val items = upcoming(
            vaccinations = listOf(
                Vaccination(1, VaccineType.INFLUENZA, day("2025-10-15"), nextDue = day("2026-12-15")),
                Vaccination(2, VaccineType.INFLUENZA, day("2026-10-15"), nextDue = day("2027-10-15")),
                Vaccination(3, VaccineType.ZOSTER, day("2026-06-01"), nextDue = day("2026-11-01")),
            ),
        )
        assertEquals(listOf(day("2027-10-15")), items.map { it.at.date })
    }

    @Test
    fun answersFollowTheScheduledDoses() {
        val logs = listOf(
            DoseLog(1, 1, at("2026-11-18T08:00").toEpochMillis(), DoseStatus.TAKEN),
            DoseLog(2, 1, at("2026-11-20T08:00").toEpochMillis(), DoseStatus.MISSED),
            DoseLog(3, 2, at("2026-11-19T08:00").toEpochMillis(), DoseStatus.TAKEN),
        )
        assertEquals(
            listOf(DoseStatus.TAKEN, null, DoseStatus.MISSED),
            doseAnswers(daily, logs, day("2026-11-18"), now),
        )
    }

    private fun result(value: Double, low: Double?, high: Double?) =
        LabResult(1, LabTest.CRP, value, day("2026-11-01"), referenceLow = low, referenceHigh = high)

    @Test
    fun aResultIsPlacedAroundTheLaboratoryValues() {
        assertEquals(RangePosition(0f, 0.5f, 0.25f), result(2.5, null, 5.0).rangePosition())
        assertEquals(RangePosition(0.5f, 1f, 0.25f), result(15.0, 30.0, null).rangePosition())
        val between = result(15.0, 13.0, 17.0).rangePosition()!!
        assertEquals(0.5f, between.value, 0.001f)
        assertEquals(1f / 3, between.low, 0.001f)
        assertEquals(2f / 3, between.high, 0.001f)
    }

    @Test
    fun aResultFarOutsideStaysOnTheScale() {
        assertEquals(1f, result(1800.0, null, 50.0).rangePosition()!!.value)
        assertEquals(0f, result(1.0, 13.0, 17.0).rangePosition()!!.value)
        assertNull(result(5.0, null, null).rangePosition())
        assertNull(result(5.0, 7.0, 7.0).rangePosition())
        assertNull(result(5.0, null, 0.0).rangePosition())
    }
}
