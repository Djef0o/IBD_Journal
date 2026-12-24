package fr.ibdjournal.app.calendar

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.AppPrefs
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.domain.ExamStep
import fr.ibdjournal.app.domain.calendarKind
import fr.ibdjournal.app.domain.events
import fr.ibdjournal.app.notification.examStepTitle
import fr.ibdjournal.app.domain.CalendarEventKind
import fr.ibdjournal.app.domain.CalendarEventSpec
import fr.ibdjournal.app.domain.doseEvent
import fr.ibdjournal.app.domain.event
import fr.ibdjournal.app.domain.refillEvent
import fr.ibdjournal.app.inAppLanguage
import fr.ibdjournal.app.ui.labelRes
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDateTime

/**
 * Mirrors treatments and check-ups into the phone's calendar: one event per reminder
 * (dose, refill, check-up), updated or deleted along with the item. The IDs of the
 * created events are kept so as to never touch the calendar's other events.
 */
@Singleton
class CalendarSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AppPrefs,
    private val calendar: PhoneCalendar,
) {

    /** Two rescheduling passes can overlap at process start: without it, both could create the same event. */
    private val mutex = Mutex()

    /** Effective calendar mode: enabled and permitted (otherwise the app falls back to its notifications). */
    suspend fun isActive(): Boolean = prefs.calendarSync.first().enabled && calendar.hasPermission()

    suspend fun syncDose(medication: Medication) {
        put(CalendarEventKind.DOSE, medication.id, medication.doseEvent()?.let { doseEvent(medication, it) })
    }

    /** [countedAlertAt]: time of the alert when the stock is counted. */
    suspend fun syncRefill(medication: Medication, countedAlertAt: LocalDateTime?) {
        val event = medication.refillEvent(countedAlertAt)
        put(CalendarEventKind.REFILL, medication.id, event?.let { refillEvent(medication, it) })
    }

    suspend fun sync(checkup: Checkup) {
        put(CalendarEventKind.CHECKUP, checkup.id, checkup.event()?.let { checkupEvent(checkup, it) })
    }

    suspend fun removeMedication(id: Long) {
        put(CalendarEventKind.DOSE, id, null)
        put(CalendarEventKind.REFILL, id, null)
    }

    suspend fun removeCheckup(id: Long) = put(CalendarEventKind.CHECKUP, id, null)

    suspend fun sync(exam: Exam) {
        exam.events().forEach { (step, spec) ->
            put(step.calendarKind, exam.id, spec?.let { examEvent(exam, step, it) })
        }
    }

    suspend fun removeExam(id: Long) {
        ExamStep.entries.forEach { put(it.calendarKind, id, null) }
    }

    /** Deletes all events created by the app (deactivation, calendar change). */
    suspend fun removeAll() = mutex.withLock {
        prefs.calendarEventIds.first().forEach { (key, eventId) ->
            calendar.delete(eventId)
            prefs.setCalendarEventId(key, null)
        }
    }

    private suspend fun put(kind: CalendarEventKind, itemId: Long, event: CalendarEvent?) = mutex.withLock {
        val key = CalendarEventSpec.keyOf(kind, itemId)
        val existing = prefs.calendarEventIds.first()[key]
        if (event == null) {
            if (existing != null) {
                calendar.delete(existing)
                prefs.setCalendarEventId(key, null)
            }
            return@withLock
        }
        val calendarId = targetCalendarId() ?: return@withLock
        val eventId = calendar.upsert(calendarId, existing, event) ?: return@withLock
        if (eventId != existing) prefs.setCalendarEventId(key, eventId)
    }

    /** The chosen calendar if it still exists, otherwise the primary calendar, otherwise the first writable one. */
    private suspend fun targetCalendarId(): Long? {
        val calendars = calendar.writableCalendars()
        val chosen = prefs.calendarSync.first().calendarId
        return calendars.firstOrNull { it.id == chosen }?.id
            ?: (calendars.firstOrNull { it.primary } ?: calendars.firstOrNull())?.id
    }

    private fun doseEvent(medication: Medication, spec: CalendarEventSpec) = calendarEvent(spec) {
        if (medication.dosage.isBlank()) {
            getString(R.string.medication_reminder_text, medication.name)
        } else {
            getString(R.string.medication_reminder_text_dosage, medication.name, medication.dosage)
        }
    }

    private fun refillEvent(medication: Medication, spec: CalendarEventSpec) = calendarEvent(spec) {
        getString(R.string.calendar_refill_title, medication.name)
    }

    private fun checkupEvent(checkup: Checkup, spec: CalendarEventSpec) = calendarEvent(spec) {
        listOf(getString(checkup.type.labelRes), checkup.note).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** "Colonoscopy · Parc Clinic"; steps: "1st preparation dose (colonoscopy)". */
    private fun examEvent(exam: Exam, step: ExamStep, spec: CalendarEventSpec) = calendarEvent(spec) {
        examStepTitle(this, exam, step)
    }

    /** Event written in the app's language, like the notifications. */
    private inline fun calendarEvent(spec: CalendarEventSpec, title: Context.() -> String): CalendarEvent {
        val texts = context.inAppLanguage()
        return CalendarEvent(spec, texts.title(), texts.getString(R.string.calendar_event_description))
    }
}
