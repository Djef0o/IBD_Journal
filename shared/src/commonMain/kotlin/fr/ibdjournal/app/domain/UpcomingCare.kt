package fr.ibdjournal.app.domain

import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.Vaccination
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

/** Something to do or attend, still to come. */
sealed interface UpcomingCare {
    val at: LocalDateTime

    /** Only the day matters: [at] carries no meaningful time. */
    val allDay: Boolean get() = false

    data class Dose(val medication: Medication, override val at: LocalDateTime) : UpcomingCare

    data class Order(val medication: Medication, override val at: LocalDateTime) : UpcomingCare {
        override val allDay get() = true
    }

    data class Test(val checkup: Checkup, override val at: LocalDateTime) : UpcomingCare

    data class ExamStage(val exam: Exam, val step: ExamStep, override val at: LocalDateTime) : UpcomingCare {
        override val allDay get() = step == ExamStep.DIET
    }

    data class Visit(val appointment: Appointment, override val at: LocalDateTime) : UpcomingCare

    data class Vaccine(val vaccination: Vaccination, override val at: LocalDateTime) : UpcomingCare {
        override val allDay get() = true
    }
}

/**
 * Everything planned from [now], nearest first, whether or not it has a reminder. A repeated
 * treatment or test only gives its next occurrence, a vaccine the due date of its latest dose.
 */
fun upcomingCare(
    now: LocalDateTime,
    medications: List<Medication>,
    refillAlerts: Map<Long, RefillAlert>,
    checkups: List<Checkup>,
    exams: List<Exam>,
    appointments: List<Appointment>,
    vaccinations: List<Vaccination>,
): List<UpcomingCare> = buildList {
    medications.forEach { medication ->
        medication.schedule.nextOccurrence(now)?.let { add(UpcomingCare.Dose(medication, it)) }
        medication.refillAlertAt(refillAlerts[medication.id], now)?.let { add(UpcomingCare.Order(medication, it)) }
    }
    checkups.forEach { checkup ->
        checkup.schedule.nextOccurrence(now)?.let { add(UpcomingCare.Test(checkup, it)) }
    }
    exams.forEach { exam ->
        exam.steps().forEach { add(UpcomingCare.ExamStage(exam, it.step, it.at)) }
    }
    appointments.forEach { add(UpcomingCare.Visit(it, it.at)) }
    vaccinations.groupBy { it.type }.values.forEach { doses ->
        val latest = doses.maxBy { it.date }
        latest.nextDue?.let { add(UpcomingCare.Vaccine(latest, it.atTime(0, 0))) }
    }
}
    .filter { if (it.allDay) it.at.date >= now.date else it.at >= now }
    .sortedBy { it.at }
